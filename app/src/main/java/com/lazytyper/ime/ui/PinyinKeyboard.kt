package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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

/**
 * The QWERTY letter grid plus a function row (space / backspace). Each letter key
 * reports its ASCII code via [onKey]; the engine builds the pinyin buffer from it.
 */
private val DIGITS = "1234567890".toList()

@Composable
fun PinyinKeyboard(
    onKey: (Char) -> Unit,
    onDigit: (Char) -> Unit,
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        KeyRow(row = DIGITS, onKey = onDigit)
        PinyinKeymap.rows.forEach { row ->
            KeyRow(row = row, onKey = onKey)
        }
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
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        row.forEach { letter ->
            OutlinedButton(
                onClick = { onKey(letter) },
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(0.dp),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
                Text(text = letter.toString(), fontSize = 18.sp)
            }
        }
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
        PunctuationKey(primary = "，", secondary = "？", onPunctuation = onPunctuation, modifier = Modifier.weight(1.2f))
        Button(
            onClick = onSpace,
            modifier = Modifier.weight(3f).height(48.dp),
        ) {
            Text(text = "空格／選字", fontSize = 15.sp)
        }
        PunctuationKey(primary = "。", secondary = "！", onPunctuation = onPunctuation, modifier = Modifier.weight(1.2f))
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1.3f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        Button(
            onClick = onEnter,
            modifier = Modifier.weight(1.6f).height(48.dp),
        ) {
            Text(text = "換行", fontSize = 15.sp)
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
