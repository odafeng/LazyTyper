package com.lazytyper.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import com.lazytyper.ime.emoji.EmojiKeywords
import com.lazytyper.ime.engine.ImeEngine
import com.lazytyper.ime.handwriting.HandwritingRecognizer
import com.lazytyper.ime.keymap.BopomofoPinyin
import com.lazytyper.ime.punctuation.PunctuationWidth
import com.lazytyper.ime.voice.VoiceUiState

/**
 * Root keyboard composable, Typeless-style. A top segmented [ModeBar] switches the active
 * [InputMode] (VOICE / EN / PINYIN). The body shows that mode's panel, whose function row
 * carries the [EmojiKey] / [SymbolKey] pair that latches open an [Overlay] (emoji / punctuation).
 * While an overlay is open it replaces the body and offers a "返回鍵盤"
 * affordance back to the current mode. Default mode = VOICE.
 *
 * The engine is mutable and external to Compose, so [tick] (in [PinyinPanel]) is bumped
 * after every mutation to force a recomposition that re-reads engine state.
 */
@Composable
fun KeyboardScreen(
    engine: ImeEngine,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onSwitchKeyboard: () -> Unit,
    onOpenSettings: () -> Unit,
    onCollapse: () -> Unit,
    recognizer: HandwritingRecognizer,
    voiceState: VoiceUiState,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    modifier: Modifier = Modifier,
    clipboard: List<String> = emptyList(),
    onPasteClip: (String) -> Unit = {},
    history: List<String> = emptyList(),
    onClearHistory: () -> Unit = {},
) {
    var mode by remember { mutableStateOf(InputMode.VOICE) }
    // The last-used Chinese sub-mode, so the shared Chinese segment resumes it from EN/VOICE.
    var chineseMode by remember { mutableStateOf(InputMode.PINYIN) }
    var overlay by remember { mutableStateOf(Overlay.NONE) }

    // Opaque top-to-bottom gradient (both stops solid) gives the panel quiet depth without letting
    // the app behind bleed through — a translucent panel reads as visually busy.
    val panelBackground =
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
    Box(modifier = modifier.fillMaxWidth().background(panelBackground)) {
        Column {
            ModeBar(
                current = mode,
                chineseMode = chineseMode,
                onSelect = {
                    mode = it
                    if (it.isChinese) chineseMode = it
                },
                onSwitchKeyboard = onSwitchKeyboard,
                onOpenSettings = onOpenSettings,
                onOpenClipboard = { overlay = Overlay.CLIPBOARD },
                onCollapse = onCollapse,
                onOpenHandwriting = { overlay = Overlay.HANDWRITING },
            )
            when (overlay) {
                Overlay.NONE ->
                    ModeBody(
                        mode = mode,
                        engine = engine,
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                        onEmoji = { overlay = Overlay.EMOJI },
                        onPunctuationPanel = { overlay = Overlay.PUNCTUATION },
                        voiceState = voiceState,
                        onStartListening = onStartListening,
                        onStopListening = onStopListening,
                        clipboard = clipboard,
                        onPasteClip = onPasteClip,
                    )
                Overlay.EMOJI -> {
                    OverlayHeader(title = "Emoji")
                    EmojiPanel(
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
                Overlay.PUNCTUATION -> {
                    OverlayHeader(title = "標點符號")
                    PunctuationPanel(
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                        onClose = { overlay = Overlay.NONE },
                        // EN mode defaults to 半形 (ASCII) punctuation; Chinese modes stay 全形.
                        defaultWidth =
                            if (mode == InputMode.EN) PunctuationWidth.HALF else PunctuationWidth.FULL,
                    )
                }
                Overlay.CLIPBOARD -> {
                    OverlayHeader(title = "剪貼簿 / 語音紀錄")
                    ClipboardPanel(
                        items = history,
                        onPaste = onCommit,
                        onClear = onClearHistory,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
                Overlay.HANDWRITING -> {
                    OverlayHeader(title = "手寫")
                    HandwritingPanel(
                        recognizer = recognizer,
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeBody(
    mode: InputMode,
    engine: ImeEngine,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    voiceState: VoiceUiState,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    clipboard: List<String>,
    onPasteClip: (String) -> Unit,
) {
    when (mode) {
        InputMode.VOICE ->
            VoicePanel(
                onCommit = onCommit,
                onBackspace = onBackspace,
                onDeleteLine = onDeleteLine,
                onEnter = onEnter,
                onEmoji = onEmoji,
                onPunctuationPanel = onPunctuationPanel,
                voiceState = voiceState,
                onStartListening = onStartListening,
                onStopListening = onStopListening,
            )
        InputMode.EN ->
            EnglishKeyboard(
                englishCandidates = engine::englishCandidates,
                onCommit = onCommit,
                onBackspace = onBackspace,
                onDeleteLine = onDeleteLine,
                onEnter = onEnter,
                onEmoji = onEmoji,
                onPunctuationPanel = onPunctuationPanel,
                clipboard = clipboard,
                onPasteClip = onPasteClip,
            )
        InputMode.PINYIN ->
            PinyinPanel(
                engine = engine,
                onCommit = onCommit,
                onBackspace = onBackspace,
                onDeleteLine = onDeleteLine,
                onEnter = onEnter,
                onEmoji = onEmoji,
                onPunctuationPanel = onPunctuationPanel,
                clipboard = clipboard,
                onPasteClip = onPasteClip,
            )
        InputMode.ZHUYIN ->
            ZhuyinPanel(
                engine = engine,
                onCommit = onCommit,
                onBackspace = onBackspace,
                onDeleteLine = onDeleteLine,
                onEnter = onEnter,
                onEmoji = onEmoji,
                onPunctuationPanel = onPunctuationPanel,
                clipboard = clipboard,
                onPasteClip = onPasteClip,
            )
    }
}

@Composable
private fun PinyinPanel(
    engine: ImeEngine,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    clipboard: List<String>,
    onPasteClip: (String) -> Unit,
) {
    var tick by remember { mutableIntStateOf(0) }
    var shift by remember { mutableStateOf(ShiftState.OFF) }

    // Reading [tick] here registers a snapshot dependency, so bumping it after an
    // engine mutation forces this composable to re-read engine.composing/candidates.
    @Suppress("UNUSED_VARIABLE")
    val recomposeKey = tick

    Column {
        // Context emoji: when the leading candidate is a word with a known emoji (開心 -> 😄), append
        // "<word><emoji>" chips after the real candidates so they surface as the user types. These
        // are UI-only, so [onSelect] commits the word (via the engine, which learns it) then the emoji.
        val base = engine.candidates
        val top = base.firstOrNull().orEmpty()
        val emojis = if (top.isNotEmpty()) EmojiKeywords.emojisFor(top) else emptyList()
        val enhanced = if (emojis.isEmpty()) base else base + emojis.map { top + it }
        CandidateBar(
            composing = engine.composing,
            candidates = enhanced,
            onSelect = { index ->
                if (index < base.size) {
                    val text = engine.selectCandidate(index)
                    if (text.isNotEmpty()) onCommit(text)
                } else {
                    val word = engine.selectCandidate(0)
                    if (word.isNotEmpty()) onCommit(word)
                    onCommit(emojis[index - base.size])
                }
                tick++
            },
            clipboard = clipboard,
            onPasteClip = onPasteClip,
        )
        PinyinKeyboard(
            onKey = { ascii ->
                if (ascii in 'A'..'Z') {
                    // Uppercase = inline English: commit any pending pinyin, then the letter.
                    if (engine.composing.isNotEmpty()) {
                        val text = engine.selectCandidate(0)
                        if (text.isNotEmpty()) onCommit(text)
                    }
                    onCommit(ascii.toString())
                    if (shift == ShiftState.ONCE) shift = ShiftState.OFF
                } else {
                    engine.pushKey(ascii)
                }
                tick++
            },
            onDigit = { digit ->
                // Commit any in-progress pinyin first, then the digit itself.
                if (engine.composing.isNotEmpty()) {
                    val text = engine.selectCandidate(0)
                    if (text.isNotEmpty()) onCommit(text)
                }
                onCommit(digit.toString())
                tick++
            },
            onPunctuation = { mark ->
                // Commit any in-progress pinyin first, then the punctuation mark.
                if (engine.composing.isNotEmpty()) {
                    val text = engine.selectCandidate(0)
                    if (text.isNotEmpty()) onCommit(text)
                }
                onCommit(mark)
                tick++
            },
            onSpace = {
                // 空格 = 斷字 (syllable boundary), never commit: insert a hard split so xi'an → 西安.
                // Committing is by tapping a candidate or Enter. An empty buffer inserts a literal space.
                if (engine.composing.isEmpty()) {
                    onCommit(" ")
                } else {
                    engine.pushSeparator()
                }
                tick++
            },
            onBackspace = {
                if (engine.composing.isEmpty()) {
                    onBackspace()
                } else {
                    engine.backspace()
                }
                tick++
            },
            onBackspaceLong = {
                // Clear an in-progress pinyin buffer, otherwise delete the whole line.
                if (engine.composing.isEmpty()) {
                    onDeleteLine()
                } else {
                    engine.reset()
                }
                tick++
            },
            onEnter = {
                // With pending latin (typed English, no Hanzi chosen), Enter outputs
                // the raw latin directly; otherwise it inserts a real newline.
                if (engine.composing.isNotEmpty()) {
                    onCommit(engine.composing)
                    engine.reset()
                } else {
                    onEnter()
                }
                tick++
            },
            shiftState = shift,
            onShiftTap = { shift = if (shift == ShiftState.OFF) ShiftState.ONCE else ShiftState.OFF },
            onShiftLong = { shift = if (shift == ShiftState.LOCKED) ShiftState.OFF else ShiftState.LOCKED },
            onEmoji = onEmoji,
            onPunctuationPanel = onPunctuationPanel,
        )
    }
}

/**
 * 注音 panel mirroring [PinyinPanel] but reusing the SAME pinyin [engine]. It keeps a
 * Bopomofo buffer; on every symbol tap it converts the WHOLE buffer to toneless pinyin
 * ([BopomofoPinyin.bufferToPinyin]), resets the engine and re-feeds each pinyin char so
 * the engine produces candidates exactly as for typed pinyin. The Bopomofo string (not
 * the pinyin) is shown as the composing text. Space/select commits via the engine and
 * clears the buffer; backspace drops the last Bopomofo symbol and re-syncs the engine.
 * Buffers are tiny so reset+refeed per tap is cheap.
 */
@Composable
private fun ZhuyinPanel(
    engine: ImeEngine,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    clipboard: List<String>,
    onPasteClip: (String) -> Unit,
) {
    var tick by remember { mutableIntStateOf(0) }
    var bopomofo by remember { mutableStateOf("") }

    @Suppress("UNUSED_VARIABLE")
    val recomposeKey = tick

    // Re-feed the engine from the current Bopomofo buffer (reset, then push each pinyin char).
    fun syncEngine() {
        engine.reset()
        BopomofoPinyin.bufferToPinyin(bopomofo).forEach { engine.pushKey(it) }
    }

    Column {
        // Same context-emoji enrichment as the pinyin bar (開心 -> 開心😄), since 注音 reuses the engine.
        val base = engine.candidates
        val top = base.firstOrNull().orEmpty()
        val emojis = if (top.isNotEmpty()) EmojiKeywords.emojisFor(top) else emptyList()
        val enhanced = if (emojis.isEmpty()) base else base + emojis.map { top + it }
        CandidateBar(
            composing = bopomofo,
            candidates = enhanced,
            onSelect = { index ->
                if (index < base.size) {
                    val text = engine.selectCandidate(index)
                    if (text.isNotEmpty()) {
                        onCommit(text)
                        bopomofo = ""
                    }
                } else {
                    val word = engine.selectCandidate(0)
                    if (word.isNotEmpty()) onCommit(word)
                    onCommit(emojis[index - base.size])
                    bopomofo = ""
                }
                tick++
            },
            clipboard = clipboard,
            onPasteClip = onPasteClip,
        )
        ZhuyinKeyboard(
            onSymbol = { symbol ->
                // Symbols and tone marks both go into the buffer; a tone mark just acts as a
                // syllable delimiter inside [BopomofoPinyin.bufferToPinyin].
                bopomofo += symbol
                syncEngine()
                tick++
            },
            onPunctuation = { mark ->
                // Commit any in-progress reading first, then the punctuation mark.
                if (bopomofo.isNotEmpty()) {
                    val text = engine.selectCandidate(0)
                    if (text.isNotEmpty()) onCommit(text)
                    bopomofo = ""
                    engine.reset()
                }
                onCommit(mark)
                tick++
            },
            onSpace = {
                // 空格 = 一聲 (陰平): finalise the current syllable with a first-tone mark ˉ, never
                // commit. Committing is by tapping a candidate or Enter. An empty buffer still inserts
                // a literal space; a trailing tone/mark is ignored so space never doubles it.
                when {
                    bopomofo.isEmpty() -> onCommit(" ")
                    BopomofoPinyin.isSymbol(bopomofo.last()) -> {
                        bopomofo += 'ˉ'
                        syncEngine()
                    }
                }
                tick++
            },
            onBackspace = {
                if (bopomofo.isEmpty()) {
                    onBackspace()
                } else {
                    bopomofo = bopomofo.dropLast(1)
                    syncEngine()
                }
                tick++
            },
            onBackspaceLong = {
                // Clear an in-progress Bopomofo buffer, otherwise delete the whole line.
                if (bopomofo.isEmpty()) {
                    onDeleteLine()
                } else {
                    bopomofo = ""
                    engine.reset()
                }
                tick++
            },
            onEnter = {
                if (bopomofo.isNotEmpty()) {
                    // Commit the best reading on Enter, then insert nothing extra.
                    val text = engine.selectCandidate(0)
                    if (text.isNotEmpty()) onCommit(text)
                    bopomofo = ""
                    engine.reset()
                } else {
                    onEnter()
                }
                tick++
            },
            onEmoji = onEmoji,
            onPunctuationPanel = onPunctuationPanel,
        )
    }
}
