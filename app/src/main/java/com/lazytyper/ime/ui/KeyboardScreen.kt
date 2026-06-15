package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lazytyper.ime.engine.ImeEngine

/**
 * Root keyboard composable, Typeless-style. A top segmented [ModeBar] switches the active
 * [InputMode] (VOICE / EN / PINYIN). The body shows that mode's panel, with a persistent
 * corner key ([CornerEmojiKey]) that latches open an [Overlay] (tap → emoji, long-press →
 * punctuation). While an overlay is open it replaces the body and offers a "返回鍵盤"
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
    modifier: Modifier = Modifier,
) {
    var mode by remember { mutableStateOf(InputMode.VOICE) }
    var overlay by remember { mutableStateOf(Overlay.NONE) }

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column {
            ModeBar(current = mode, onSelect = { mode = it })
            when (overlay) {
                Overlay.NONE -> {
                    ModeBody(
                        mode = mode,
                        engine = engine,
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                    )
                    CornerEmojiKey(
                        onEmoji = { overlay = Overlay.EMOJI },
                        onPunctuation = { overlay = Overlay.PUNCTUATION },
                    )
                }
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
) {
    when (mode) {
        InputMode.VOICE -> VoicePanel(onCommit = onCommit)
        InputMode.EN ->
            EnglishKeyboard(
                onCommit = onCommit,
                onSpace = { onCommit(" ") },
                onBackspace = onBackspace,
                onBackspaceLong = onDeleteLine,
                onEnter = onEnter,
            )
        InputMode.PINYIN ->
            PinyinPanel(
                engine = engine,
                onCommit = onCommit,
                onBackspace = onBackspace,
                onDeleteLine = onDeleteLine,
                onEnter = onEnter,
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
) {
    var tick by remember { mutableIntStateOf(0) }
    var shift by remember { mutableStateOf(ShiftState.OFF) }

    // Reading [tick] here registers a snapshot dependency, so bumping it after an
    // engine mutation forces this composable to re-read engine.composing/candidates.
    @Suppress("UNUSED_VARIABLE")
    val recomposeKey = tick

    Column {
        CandidateBar(
            composing = engine.composing,
            candidates = engine.candidates,
            onSelect = { index ->
                val text = engine.selectCandidate(index)
                if (text.isNotEmpty()) onCommit(text)
                tick++
            },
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
                if (engine.candidates.isNotEmpty()) {
                    val text = engine.selectCandidate(0)
                    if (text.isNotEmpty()) onCommit(text)
                } else {
                    onCommit(" ")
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
        )
    }
}
