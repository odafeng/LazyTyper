package com.lazytyper.ime

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.ExtractedTextRequest
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lazytyper.ime.config.AppConfig
import com.lazytyper.ime.engine.EngineFactory
import com.lazytyper.ime.ui.KeyboardScreen
import com.lazytyper.ime.ui.theme.LazyTyperTheme
import com.lazytyper.ime.voice.AutoPolishDecision
import com.lazytyper.ime.voice.HttpTextRefiner
import com.lazytyper.ime.voice.RefineError
import com.lazytyper.ime.voice.SpeechInput
import com.lazytyper.ime.voice.VoiceUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The LazyTyper keyboard. An [InputMethodService] is not an Activity, so to host
 * Jetpack Compose we provide the three ViewTree owners (lifecycle / viewmodel /
 * saved-state) ourselves and attach them to the ComposeView. See
 * docs/adr/0001-compose-in-ime.md.
 */
class LazyTyperService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    private val engine by lazy { EngineFactory.create(this) }
    private val appConfig by lazy { AppConfig(this) }

    // IME-scoped scope for the network refine action; cancelled in onDestroy.
    private val imeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Compose-observable voice session state, updated by SpeechInput's main-thread callbacks.
    private val voiceState =
        VoiceUiState(
            listening = mutableStateOf(false),
            partial = mutableStateOf(""),
            status = mutableStateOf("點擊麥克風開始說話"),
        )

    // On-device SpeechRecognizer controller. Created lazily because it needs a Context and
    // is only used in VOICE mode; recogniser callbacks run on the main thread.
    private val speechInput by lazy {
        SpeechInput(
            context = this,
            onPartial = { voiceState.partial.value = it },
            onFinal = ::onFinalTranscript,
            onState = { listening, status ->
                voiceState.listening.value = listening
                voiceState.status.value = status
                if (!listening) voiceState.partial.value = ""
            },
        )
    }

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onCreateInputView(): View {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        // Compose resolves its window recomposer from the IME window's ROOT view, not
        // from the ComposeView we return here. So the ViewTree owners must be attached
        // to the window decor view — otherwise AbstractComposeView crashes with
        // "ViewTreeLifecycleOwner not found" on attach (observed on Android 15).
        window.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }

        return ComposeView(this).apply {
            setContent {
                LazyTyperTheme {
                    KeyboardScreen(
                        engine = engine,
                        onCommit = ::commit,
                        onBackspace = ::deleteBeforeCursor,
                        onDeleteLine = ::deleteCurrentLine,
                        onEnter = ::sendEnter,
                        onRefine = ::refineCurrentField,
                        voiceState = voiceState,
                        onStartListening = { speechInput.start() },
                        onStopListening = { speechInput.stop() },
                    )
                }
            }
        }
    }

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    /**
     * A FINAL on-device transcript. By default (auto-polish OFF) the raw text is committed
     * directly — zero cloud cost. When the user has turned auto-polish ON *and* a backend
     * is configured, the transcript is sent through the AI refiner first and the polished
     * result is committed instead (removes fillers etc.). On any refine failure we fall
     * back to committing the raw transcript so dictation never silently drops text.
     */
    private fun onFinalTranscript(raw: String) {
        if (raw.isEmpty()) return
        if (!AutoPolishDecision.shouldPolish(appConfig.autoPolish, appConfig.isConfigured)) {
            commit(raw)
            return
        }
        val refiner = HttpTextRefiner(appConfig.backendUrl, appConfig.appToken)
        imeScope.launch {
            val text =
                try {
                    refiner.refine(raw)
                } catch (e: RefineError) {
                    toast(e.message ?: "AI 整理失敗，已輸入原始文字")
                    raw
                }
            commit(text)
        }
    }

    /**
     * "AI 潤飾": read the whole current field, send it to the user's backend, and replace
     * the field with the refined result. [onDone] always fires (success or failure) so the
     * panel can clear its "整理中…" state. Degrades gracefully — a missing config or a
     * network error just surfaces a Toast and leaves the text untouched.
     */
    private fun refineCurrentField(onDone: () -> Unit) {
        if (!appConfig.isConfigured) {
            toast("請先在設定填入 AI 後端網址與 token")
            onDone()
            return
        }
        val ic = currentInputConnection
        val current = ic?.let { readFieldText(it) }.orEmpty()
        if (current.isEmpty()) {
            toast("沒有可潤飾的文字")
            onDone()
            return
        }

        val refiner = HttpTextRefiner(appConfig.backendUrl, appConfig.appToken)
        imeScope.launch {
            try {
                val refined = refiner.refine(current)
                replaceFieldText(refined)
            } catch (e: RefineError) {
                toast(e.message ?: "AI 潤飾失敗")
            } finally {
                onDone()
            }
        }
    }

    // Read the entire field, preferring getExtractedText; fall back to before+after cursor.
    private fun readFieldText(ic: android.view.inputmethod.InputConnection): String {
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted?.text != null) return extracted.text.toString()
        val before = ic.getTextBeforeCursor(MAX_FIELD_SCAN, 0) ?: ""
        val after = ic.getTextAfterCursor(MAX_FIELD_SCAN, 0) ?: ""
        return before.toString() + after.toString()
    }

    // Replace the whole field: clear surrounding text around the cursor, then commit anew.
    private fun replaceFieldText(text: String) {
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        ic.finishComposingText()
        val before = ic.getTextBeforeCursor(MAX_FIELD_SCAN, 0)?.length ?: 0
        val after = ic.getTextAfterCursor(MAX_FIELD_SCAN, 0)?.length ?: 0
        ic.deleteSurroundingText(before, after)
        ic.commitText(text, 1)
        ic.endBatchEdit()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun deleteBeforeCursor() {
        currentInputConnection?.deleteSurroundingText(1, 0)
    }

    // Long-press backspace: delete from the cursor back to the start of the current line.
    private fun deleteCurrentLine() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(MAX_LINE_SCAN, 0) ?: return
        val lastNewline = before.lastIndexOf('\n')
        val count = if (lastNewline >= 0) before.length - lastNewline - 1 else before.length
        ic.deleteSurroundingText(if (count > 0) count else 1, 0)
    }

    // Send a real Enter key so the target field decides newline vs. submit action.
    private fun sendEnter() {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    override fun onFinishInput() {
        super.onFinishInput()
        engine.reset()
        // Stop dictation when the user leaves the field; releases the mic + recogniser.
        speechInput.stop()
    }

    override fun onDestroy() {
        speechInput.release()
        imeScope.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private companion object {
        const val MAX_LINE_SCAN = 1000
        const val MAX_FIELD_SCAN = 100_000
    }
}
