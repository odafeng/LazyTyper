package com.lazytyper.ime

import android.content.ClipboardManager
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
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
import com.lazytyper.ime.engine.ClipboardHistory
import com.lazytyper.ime.engine.EngineFactory
import com.lazytyper.ime.engine.ImeEngine
import com.lazytyper.ime.engine.SimplifiedToTraditional
import com.lazytyper.ime.ui.KeyboardScreen
import com.lazytyper.ime.ui.theme.AccentTheme
import com.lazytyper.ime.ui.theme.LazyTyperTheme
import com.lazytyper.ime.voice.HttpTextRefiner
import com.lazytyper.ime.voice.RefineError
import com.lazytyper.ime.voice.VoiceCommand
import com.lazytyper.ime.voice.VoiceRefineSwap
import com.lazytyper.ime.voice.VoiceUiState
import com.lazytyper.ime.voice.WhisperVoiceInput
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

    // Built lazily and rebuilt when the user's custom words change (see [onStartInputView]); a custom
    // getter keeps the many `engine.xxx` call sites unchanged while allowing the reference to be swapped.
    private var engineRef: ImeEngine? = null
    private var appliedCustomWords: String? = null
    private var appliedAccent: String? = null
    private val engine: ImeEngine
        get() =
            engineRef ?: EngineFactory.create(this).also {
                engineRef = it
                appliedCustomWords = appConfig.customWords
            }
    private val appConfig by lazy { AppConfig(this) }
    private val clipboardHistory by lazy { ClipboardHistory(this) }

    // One shared OkHttp client so the TCP+TLS connection to the backend is kept alive (pooled)
    // across utterances — every voice commit reuses it instead of paying a fresh handshake to the
    // US-hosted backend each time, which is the bulk of the post-stop latency.
    private val httpClient by lazy { HttpTextRefiner.defaultClient() }

    // On-device 簡→繁, so the instantly-committed raw transcript is already Traditional (no 简→繁 flip
    // while the cloud refinement is in flight). Falls back to identity if the asset is missing.
    private val s2t by lazy {
        runCatching {
            assets.open("s2t.txt").bufferedReader().use { SimplifiedToTraditional.fromAsset(it.readText()) }
        }.getOrDefault(SimplifiedToTraditional.IDENTITY)
    }

    // Compose-observable recent clipboard entries, refreshed when the keyboard gains focus.
    private val clipboardState = mutableStateOf<List<String>>(emptyList())

    // Full clipboard + voice-dictation history shown in the 剪貼簿/語音紀錄 overlay (always available,
    // unlike the gated chips above). Refreshed on focus and after each voice result.
    private val historyState = mutableStateOf<List<String>>(emptyList())

    // IME-scoped scope for the network refine action; cancelled in onDestroy.
    private val imeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Compose-observable voice session state, updated by WhisperVoiceInput's main-thread callbacks.
    private val voiceState =
        VoiceUiState(
            listening = mutableStateOf(false),
            partial = mutableStateOf(""),
            status = mutableStateOf("點擊麥克風開始說話"),
        )

    // Cloud-Whisper dictation (record → Groq Whisper → our refine pipeline). Whisper is genuinely
    // multilingual, so 中英混講 transcribes far better than a language-locked streaming model. The raw
    // transcript still flows through [refineAndCommit] so the user's style profile, context and spoken
    // editing commands all apply exactly as before. Shares [httpClient] so the audio upload reuses
    // the warm TLS connection instead of opening its own pool.
    private val whisperInput by lazy {
        WhisperVoiceInput(
            context = this,
            scope = imeScope,
            config = appConfig,
            sharedClient = httpClient,
            onState = { listening, status ->
                voiceState.listening.value = listening
                voiceState.status.value = status
            },
            onFinal = ::refineAndCommit,
        )
    }

    // The text before the cursor captured when dictation starts, so the refiner sees the context
    // that preceded this utterance (not the live transcript we are about to compose into the field).
    private var voiceContextBefore = ""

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

        appliedAccent = appConfig.accentName
        return ComposeView(this).apply {
            setContent {
                LazyTyperTheme(accent = AccentTheme.fromName(appConfig.accentName)) {
                    KeyboardScreen(
                        engine = engine,
                        onCommit = ::commit,
                        onBackspace = ::deleteBeforeCursor,
                        onDeleteLine = ::deleteCurrentLine,
                        onEnter = ::sendEnter,
                        onSwitchKeyboard = ::showKeyboardPicker,
                        onOpenSettings = ::openSettings,
                        voiceState = voiceState,
                        onStartListening = ::startListening,
                        onStopListening = { whisperInput.stop() },
                        clipboard = clipboardState.value,
                        onPasteClip = ::commit,
                        history = historyState.value,
                        onClearHistory = ::clearHistory,
                    )
                }
            }
        }
    }

    override fun onStartInputView(
        info: EditorInfo?,
        restarting: Boolean,
    ) {
        super.onStartInputView(info, restarting)
        // The IME may read the clipboard while it holds focus; snapshot it for the candidate bar.
        captureClipboard()
        // If the user edited their custom words in Settings while this process stayed alive, rebuild
        // the engine (the dictionary is immutable) and re-inflate the view so the change takes effect.
        val wordsChanged = engineRef != null && appConfig.customWords != appliedCustomWords
        if (wordsChanged) {
            engineRef = EngineFactory.create(this)
            appliedCustomWords = appConfig.customWords
        }
        // A custom-words rebuild or an accent change in Settings both need a re-inflate to take hold.
        if (wordsChanged || appConfig.accentName != appliedAccent) {
            setInputView(onCreateInputView())
        }
        // Pick up any learning written by a history import while the keyboard process stayed alive.
        engine.reloadLearning()
    }

    private fun captureClipboard() {
        val manager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        val clip =
            manager?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(this)
                ?.toString()
        if (!clip.isNullOrBlank()) clipboardHistory.add(clip)
        historyState.value = clipboardHistory.items()
        // Only offer the chips right after the user copied something (clip is recent) AND the field is
        // empty — so they show when useful (paste what you just copied) instead of nagging on every
        // focus. After the freshness window they stop appearing on their own.
        val justCopied =
            manager?.primaryClipDescription?.timestamp
                ?.let { System.currentTimeMillis() - it <= CLIP_RECENT_MS } ?: false
        clipboardState.value = if (isFieldEmpty() && justCopied) clipboardHistory.items() else emptyList()
    }

    private fun isFieldEmpty(): Boolean {
        val ic = currentInputConnection ?: return false
        return ic.getTextBeforeCursor(1, 0).isNullOrEmpty() && ic.getTextAfterCursor(1, 0).isNullOrEmpty()
    }

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
        // Once anything reaches the field, drop the clipboard chips for this session so they don't
        // linger or pop back when the compose buffer next empties.
        if (clipboardState.value.isNotEmpty()) clipboardState.value = emptyList()
    }

    /** Start dictation: snapshot context, pre-warm both backend functions, begin recording. */
    private fun startListening() {
        // Snapshot the field's existing text before dictation, so the refiner sees the prior context.
        voiceContextBefore = currentInputConnection?.getTextBeforeCursor(CONTEXT_CHARS, 0)?.toString().orEmpty()
        // Wake BOTH serverless functions now (and establish the pooled TLS connection) so they're
        // hot by the time the user stops talking: /api/voice takes the upload, /api/refine the polish.
        if (appConfig.isConfigured) {
            HttpTextRefiner(appConfig.backendUrl, appConfig.appToken, httpClient).warm()
            whisperInput.warm()
        }
        whisperInput.start()
    }

    /**
     * A finished raw voice transcript from Whisper. Typeless-style, the (on-device Traditional)
     * raw text is committed IMMEDIATELY so the user never waits on Claude to see their words;
     * the cloud cleanup then replaces it in place once ready. The swap only happens while the
     * cursor still sits right after the committed text (see [VoiceRefineSwap]) — any edit the
     * user made in the meantime wins over the polish. On refine failure the raw text simply stays.
     */
    private fun refineAndCommit(raw: String) {
        if (raw.isEmpty()) return
        // A spoken editing command ("刪掉最後一句", "換行", "句號") edits the field instead of being
        // typed; only whole-utterance matches qualify, so ordinary dictation is unaffected.
        VoiceCommand.parse(raw)?.let {
            runVoiceCommand(it)
            return
        }
        val converted = s2t.convert(raw)
        if (!appConfig.isConfigured) {
            commitVoice(converted)
            return
        }
        commit(converted)
        voiceState.status.value = STATUS_REFINING
        val cloud = HttpTextRefiner(appConfig.backendUrl, appConfig.appToken, httpClient)
        imeScope.launch {
            val refined =
                try {
                    cloud.refine(raw, voiceContextBefore, appConfig.voiceStyle)
                } catch (e: RefineError) {
                    Log.w(TAG, "AI refine failed, keeping raw transcript", e)
                    converted
                }
            val ic = currentInputConnection
            val swap =
                ic != null &&
                    VoiceRefineSwap.shouldSwap(
                        textBeforeCursor = ic.getTextBeforeCursor(converted.length, 0),
                        committed = converted,
                        refined = refined,
                    )
            if (swap && ic != null) {
                // One batch edit so the target app sees a single atomic replace, not a flicker.
                ic.beginBatchEdit()
                ic.deleteSurroundingText(converted.length, 0)
                ic.commitText(refined, 1)
                ic.endBatchEdit()
            }
            recordVoiceResult(if (swap) refined else converted)
            voiceState.status.value = STATUS_READY
        }
    }

    /** Commit a finished voice result and run the shared bookkeeping. */
    private fun commitVoice(text: String) {
        commit(text)
        recordVoiceResult(text)
    }

    /** Feed a finished voice result to the on-device learner (so dictation teaches the pinyin
     *  engine the user's own words/pairings) and the history overlay (so any past dictation can
     *  be re-pasted later). */
    private fun recordVoiceResult(text: String) {
        engine.learnText(text)
        clipboardHistory.add(text)
        historyState.value = clipboardHistory.items()
    }

    /** Wipe the clipboard / voice-dictation history (the overlay's 清除 action). */
    private fun clearHistory() {
        clipboardHistory.clear()
        historyState.value = emptyList()
    }

    // Execute a spoken editing command on the current field.
    private fun runVoiceCommand(cmd: VoiceCommand) {
        val ic = currentInputConnection ?: return
        when (cmd) {
            VoiceCommand.DeleteChar -> ic.deleteSurroundingText(1, 0)
            VoiceCommand.Newline -> ic.commitText("\n", 1)
            VoiceCommand.ClearAll -> {
                val before = ic.getTextBeforeCursor(MAX_LINE_SCAN, 0)?.length ?: 0
                val after = ic.getTextAfterCursor(MAX_LINE_SCAN, 0)?.length ?: 0
                ic.deleteSurroundingText(before, after)
            }
            VoiceCommand.DeleteLastSentence -> {
                val before = ic.getTextBeforeCursor(MAX_LINE_SCAN, 0)?.toString().orEmpty()
                val count = VoiceCommand.lastSentenceDeleteCount(before)
                if (count > 0) ic.deleteSurroundingText(count, 0)
            }
            is VoiceCommand.InsertText -> ic.commitText(cmd.text, 1)
        }
    }

    private fun deleteBeforeCursor() {
        val ic = currentInputConnection ?: return
        // With a selection (e.g. select-all), delete the SELECTION; deleteSurroundingText would
        // ignore it and only nibble the char before the selection start. Otherwise delete one back.
        if (deleteSelectionIfAny(ic)) return
        ic.deleteSurroundingText(1, 0)
    }

    // Long-press backspace: delete the selection if any, else from the cursor back to the line start.
    private fun deleteCurrentLine() {
        val ic = currentInputConnection ?: return
        if (deleteSelectionIfAny(ic)) return
        val before = ic.getTextBeforeCursor(MAX_LINE_SCAN, 0) ?: return
        val lastNewline = before.lastIndexOf('\n')
        val count = if (lastNewline >= 0) before.length - lastNewline - 1 else before.length
        ic.deleteSurroundingText(if (count > 0) count else 1, 0)
    }

    /** If text is selected, replace it with nothing (deletes the selection) and return true. */
    private fun deleteSelectionIfAny(ic: android.view.inputmethod.InputConnection): Boolean {
        val selected = ic.getSelectedText(0)
        if (selected.isNullOrEmpty()) return false
        ic.commitText("", 1)
        return true
    }

    // Open the system "choose input method" dialog so the user can switch to another keyboard.
    private fun showKeyboardPicker() {
        (getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager)?.showInputMethodPicker()
    }

    // Open LazyTyper's own settings screen from the keyboard (a Service must request a new task).
    private fun openSettings() {
        val intent =
            Intent(this, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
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
        // Stop dictation when the user leaves the field; releases the mic.
        whisperInput.stop()
    }

    override fun onDestroy() {
        whisperInput.release()
        imeScope.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "LazyTyperService"
        const val MAX_LINE_SCAN = 1000
        const val CONTEXT_CHARS = 200 // text-before-cursor sent to the cloud refiner for tone matching
        const val CLIP_RECENT_MS = 60_000L // only show clipboard chips within this long after copying
        const val STATUS_REFINING = "AI 整理中…" // shown after stop while waiting for the cloud cleanup
        const val STATUS_READY = "點擊麥克風開始說話" // idle prompt once the cleaned text is committed
    }
}
