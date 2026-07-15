package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazytyper.ime.keymap.PinyinKeymap

private val DIGITS = "1234567890".toList()

/**
 * The QWERTY letter grid plus a function row. Lowercase letters feed the pinyin
 * engine via [onKey]; when [shiftState] is not OFF the keys report UPPERCASE letters
 * (committed directly as English by the caller). [onShiftTap] toggles one-shot shift,
 * [onShiftLong] toggles caps-lock.
 */
@Composable
fun PinyinKeyboard(
    onKey: (Char) -> Unit,
    onDigit: (Char) -> Unit,
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    shiftState: ShiftState,
    onShiftTap: () -> Unit,
    onShiftLong: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val upper = shiftState != ShiftState.OFF
    val letterRows = PinyinKeymap.rows
    Column(
        modifier = modifier.fillMaxWidth().padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KeyRow(row = DIGITS, onKey = onDigit, uppercase = false)
        letterRows.dropLast(1).forEach { row ->
            KeyRow(row = row, onKey = onKey, uppercase = upper)
        }
        ShiftRow(
            shiftState = shiftState,
            onShiftTap = onShiftTap,
            onShiftLong = onShiftLong,
            row = letterRows.last(),
            onKey = onKey,
            uppercase = upper,
            onBackspace = onBackspace,
            onBackspaceLong = onBackspaceLong,
        )
        FunctionRow(
            onPunctuation = onPunctuation,
            onSpace = onSpace,
            onEnter = onEnter,
            onEmoji = onEmoji,
            onPunctuationPanel = onPunctuationPanel,
        )
    }
}

@Composable
private fun KeyRow(
    row: List<Char>,
    onKey: (Char) -> Unit,
    uppercase: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        row.forEach { letter ->
            LetterKey(letter = letter, uppercase = uppercase, onKey = onKey)
        }
    }
}

@Composable
private fun ShiftRow(
    shiftState: ShiftState,
    onShiftTap: () -> Unit,
    onShiftLong: () -> Unit,
    row: List<Char>,
    onKey: (Char) -> Unit,
    uppercase: Boolean,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LongPressKey(
            onClick = onShiftTap,
            onLongClick = onShiftLong,
            onDoubleClick = onShiftLong,
            filled = shiftState != ShiftState.OFF,
            modifier = Modifier.weight(1.5f),
        ) {
            Text(
                text = if (shiftState == ShiftState.LOCKED) "⇪" else "⇧",
                fontSize = 18.sp,
                color =
                    if (shiftState != ShiftState.OFF) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
        }
        row.forEach { letter ->
            LetterKey(letter = letter, uppercase = uppercase, onKey = onKey)
        }
        // Backspace sits right after 'm' (standard QWERTY position); long-press clears the line.
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1.5f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun RowScope.LetterKey(
    letter: Char,
    uppercase: Boolean,
    onKey: (Char) -> Unit,
) {
    val ch = if (uppercase) letter.uppercaseChar() else letter
    KeyCap(onClick = { onKey(ch) }) {
        Text(text = ch.toString(), fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun FunctionRow(
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EmojiKey(onEmoji = onEmoji, weight = 1.0f)
        SymbolKey(onPunctuationPanel = onPunctuationPanel, weight = 1.0f)
        PunctuationKey(primary = "，", secondary = "？", onPunctuation = onPunctuation, modifier = Modifier.weight(1.0f))
        KeyCap(onClick = onSpace, weight = 2.4f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "空格", fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        PunctuationKey(primary = "。", secondary = "！", onPunctuation = onPunctuation, modifier = Modifier.weight(1.0f))
        PunctuationKey(primary = "、", secondary = ".", onPunctuation = onPunctuation, modifier = Modifier.weight(1.0f))
        KeyCap(onClick = onEnter, weight = 1.6f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "換行", fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/** Tap inserts [primary]; long-press inserts [secondary] (shown as a small hint). */
@Composable
private fun PunctuationKey(
    primary: String,
    secondary: String,
    onPunctuation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LongPressKey(
        onClick = { onPunctuation(primary) },
        onLongClick = { onPunctuation(secondary) },
        modifier = modifier,
    ) {
        Text(text = primary, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = secondary,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = 3.dp),
        )
    }
}
