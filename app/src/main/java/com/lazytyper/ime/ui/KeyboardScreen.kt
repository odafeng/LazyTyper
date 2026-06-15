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
 * Root keyboard composable. Hosts a persistent [ModeBar] plus the panel for the current
 * [InputMode]. PINYIN drives the conversion loop ([engine] + [CandidateBar]); EMOJI /
 * PUNCTUATION / VOICE are placeholder panels later agents fill in. Default = PINYIN.
 *
 * The engine is mutable and external to Compose, so [tick] is bumped after every
 * mutation to force a recomposition that re-reads engine state.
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
    var mode by remember { mutableStateOf(InputMode.PINYIN) }

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column {
            ModeBar(current = mode, onSelect = { mode = it })
            when (mode) {
                InputMode.PINYIN ->
                    PinyinPanel(
                        engine = engine,
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                    )
                InputMode.EMOJI ->
                    EmojiPanel(
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                    )
                InputMode.PUNCTUATION ->
                    PunctuationPanel(
                        onCommit = onCommit,
                        onBackspace = onBackspace,
                        onDeleteLine = onDeleteLine,
                        onEnter = onEnter,
                    )
                InputMode.VOICE -> VoicePanel(onCommit = onCommit)
            }
        }
    }
}

@Composable
private fun PinyinPanel(
    engine: ImeEngine,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
) {
    var tick by remember { mutableIntStateOf(0) }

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
                engine.pushKey(ascii)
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
        )
    }
}
