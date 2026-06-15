package com.lazytyper.ime

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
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
import com.lazytyper.ime.engine.EngineFactory
import com.lazytyper.ime.ui.KeyboardScreen
import com.lazytyper.ime.ui.theme.LazyTyperTheme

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
                    )
                }
            }
        }
    }

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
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
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private companion object {
        const val MAX_LINE_SCAN = 1000
    }
}
