package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
    modifier: Modifier = Modifier,
) {
    val upper = shiftState != ShiftState.OFF
    val letterRows = PinyinKeymap.rows
    Column(
        modifier = modifier.fillMaxWidth().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
        )
        FunctionRow(
            onPunctuation = onPunctuation,
            onSpace = onSpace,
            onBackspace = onBackspace,
            onBackspaceLong = onBackspaceLong,
            onEnter = onEnter,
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
        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
        Spacer(Modifier.weight(1.5f))
    }
}

@Composable
private fun RowScope.LetterKey(
    letter: Char,
    uppercase: Boolean,
    onKey: (Char) -> Unit,
) {
    val ch = if (uppercase) letter.uppercaseChar() else letter
    OutlinedButton(
        onClick = { onKey(ch) },
        modifier = Modifier.weight(1f).height(44.dp),
        contentPadding = PaddingValues(0.dp),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
        Text(text = ch.toString(), fontSize = 18.sp)
    }
}

@Composable
private fun FunctionRow(
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PunctuationKey(primary = "，", secondary = "？", onPunctuation = onPunctuation, modifier = Modifier.weight(1.1f))
        Button(
            onClick = onSpace,
            modifier = Modifier.weight(2.5f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(text = "空格／選字", fontSize = 14.sp)
        }
        PunctuationKey(primary = "。", secondary = "！", onPunctuation = onPunctuation, modifier = Modifier.weight(1.1f))
        PunctuationKey(primary = "、", secondary = ".", onPunctuation = onPunctuation, modifier = Modifier.weight(1.1f))
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1.2f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        Button(
            onClick = onEnter,
            modifier = Modifier.weight(1.4f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(text = "換行", fontSize = 14.sp)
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
