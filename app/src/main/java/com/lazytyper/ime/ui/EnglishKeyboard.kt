package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazytyper.ime.keymap.EnglishKeymap

/**
 * English QWERTY (EN mode). Letters build a local composing word (shown in the [CandidateBar],
 * NOT yet in the editor) and [englishCandidates] offers completions + typo corrections for it:
 * the literal text leads (always committable verbatim), then frequency-ranked dictionary words.
 * Space commits the word then types the space it stands for; tapping a candidate commits just
 * that word — no automatic trailing space is ever added.
 * Enter / punctuation / digits commit the word first. A Shift key toggles case. Styling reuses
 * [KeyCap] / [LongPressKey]. The half-typed word is flushed on dispose so it is never lost when
 * the user switches mode or hides the keyboard.
 */
private val DIGITS = "1234567890".toList()

@Composable
fun EnglishKeyboard(
    englishCandidates: (String) -> List<String>,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    modifier: Modifier = Modifier,
    clipboard: List<String> = emptyList(),
    onPasteClip: (String) -> Unit = {},
) {
    var shift by remember { mutableStateOf(ShiftState.OFF) }
    var buffer by remember { mutableStateOf("") }

    // The half-typed word lives only here (the editor sees nothing until commit), so flush it
    // verbatim if the keyboard leaves composition (mode switch, opening a panel, or being hidden).
    val pending by rememberUpdatedState(buffer)
    val commitLatest by rememberUpdatedState(onCommit)
    DisposableEffect(Unit) {
        onDispose { if (pending.isNotEmpty()) commitLatest(pending) }
    }

    // Commit the in-progress word verbatim, no trailing space — used before punctuation / a digit /
    // Enter so "word." reads naturally.
    fun flush() {
        if (buffer.isNotEmpty()) {
            onCommit(buffer)
            buffer = ""
        }
    }

    // Finish a chosen word verbatim — no automatic trailing space; the user types spaces themselves.
    fun commitWord(word: String) {
        onCommit(word)
        buffer = ""
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val candidates = englishCandidates(buffer)
        CandidateBar(
            composing = buffer,
            candidates = candidates,
            onSelect = { index -> candidates.getOrNull(index)?.let { commitWord(it) } },
            clipboard = clipboard,
            onPasteClip = onPasteClip,
        )
        KeyRow(
            row = DIGITS,
            label = { it.toString() },
            onKey = {
                flush()
                onCommit(it.toString())
            },
        )
        EnglishKeymap.rows.forEach { row ->
            KeyRow(
                row = row,
                label = { EnglishKeymap.applyShift(it, shift != ShiftState.OFF).toString() },
                onKey = {
                    buffer += EnglishKeymap.applyShift(it, shift != ShiftState.OFF).toString()
                    // 首字大寫:一次性的 Shift 在打出一個字母後就回到小寫;全大寫 (LOCKED) 維持不變。
                    if (shift == ShiftState.ONCE) shift = ShiftState.OFF
                },
            )
        }
        FunctionRow(
            shift = shift,
            // 按一下 OFF→ONCE(首字大寫);再按一下 ONCE→LOCKED(全大寫);LOCKED→OFF。
            onShift = {
                shift =
                    when (shift) {
                        ShiftState.OFF -> ShiftState.ONCE
                        ShiftState.ONCE -> ShiftState.LOCKED
                        ShiftState.LOCKED -> ShiftState.OFF
                    }
            },
            onPeriod = {
                flush()
                onCommit(".")
            },
            onSlash = {
                flush()
                onCommit("/")
            },
            onColon = {
                flush()
                onCommit(":")
            },
            // Space commits candidate 0 — the literal text normally, the autocorrect when the buffer
            // is a stuck typo (see PinyinDictionary.englishCandidates) — then types the space itself.
            onSpace = {
                if (buffer.isNotEmpty()) commitWord(candidates.firstOrNull() ?: buffer)
                onCommit(" ")
            },
            onBackspace = { if (buffer.isNotEmpty()) buffer = buffer.dropLast(1) else onBackspace() },
            onBackspaceLong = { if (buffer.isNotEmpty()) buffer = "" else onDeleteLine() },
            onEnter = { if (buffer.isNotEmpty()) flush() else onEnter() },
            // Opening a panel / switching mode disposes this keyboard; the dispose hook flushes the word.
            onEmoji = onEmoji,
            onPunctuationPanel = onPunctuationPanel,
        )
    }
}

@Composable
private fun KeyRow(
    row: List<Char>,
    label: (Char) -> String,
    onKey: (Char) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        row.forEach { letter ->
            KeyCap(onClick = { onKey(letter) }) {
                Text(text = label(letter), fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun FunctionRow(
    shift: ShiftState,
    onShift: () -> Unit,
    onPeriod: () -> Unit,
    onSlash: () -> Unit,
    onColon: () -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // OFF = plain; ONCE (首字大寫) & LOCKED (全大寫) both highlighted; LOCKED shows the ⇪ glyph.
        val active = shift != ShiftState.OFF
        KeyCap(
            onClick = onShift,
            weight = 1.4f,
            height = 52.dp,
            tone = if (active) KeyTone.ACCENT else KeyTone.SURFACE,
        ) {
            val color =
                if (active) {
                    MaterialTheme.colorScheme.onTertiary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            Text(text = if (shift == ShiftState.LOCKED) "⇪" else "⇧", fontSize = 18.sp, color = color)
        }
        SymbolKey(onPunctuationPanel = onPunctuationPanel, weight = 1f)
        EmojiKey(onEmoji = onEmoji, weight = 1f)
        KeyCap(onClick = onSpace, weight = 2.4f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "space", fontSize = 16.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        // Tap 「/」, long-press 「:」 — the colon has no key of its own but URLs and times need it.
        LongPressKey(onClick = onSlash, onLongClick = onColon, modifier = Modifier.weight(1f)) {
            Text(text = "/", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = ":",
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = 3.dp),
            )
        }
        KeyCap(onClick = onPeriod, height = 52.dp) {
            Text(text = ".", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
        }
        KeyCap(onClick = onEnter, weight = 1.3f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "⏎", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1.3f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}
