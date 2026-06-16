package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazytyper.ime.keymap.EnglishKeymap

/**
 * Direct English QWERTY (EN mode). Unlike the pinyin keyboard there is no engine: every
 * key commits straight to the editor via [onCommit]. A Shift key toggles upper/lower case,
 * with a number row, ，. (half-width), space, ⌫ (tap + long-press → [onDeleteLine]) and
 * Enter ([onEnter]). Styling reuses [KeyCap] / [LongPressKey].
 */
private val DIGITS = "1234567890".toList()

@Composable
fun EnglishKeyboard(
    onCommit: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shifted by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KeyRow(row = DIGITS, label = { it.toString() }, onKey = { onCommit(it.toString()) })
        EnglishKeymap.rows.forEach { row ->
            KeyRow(
                row = row,
                label = { EnglishKeymap.applyShift(it, shifted).toString() },
                onKey = { onCommit(EnglishKeymap.applyShift(it, shifted).toString()) },
            )
        }
        FunctionRow(
            shifted = shifted,
            onShift = { shifted = !shifted },
            onCommit = onCommit,
            onSpace = onSpace,
            onBackspace = onBackspace,
            onBackspaceLong = onBackspaceLong,
            onEnter = onEnter,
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
    shifted: Boolean,
    onShift: () -> Unit,
    onCommit: (String) -> Unit,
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
        KeyCap(
            onClick = onShift,
            weight = 1.4f,
            height = 52.dp,
            tone = if (shifted) KeyTone.ACCENT else KeyTone.SURFACE,
        ) {
            val color =
                if (shifted) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface
            Text(text = "⇧", fontSize = 18.sp, color = color)
        }
        EmojiKey(onEmoji = onEmoji, onPunctuationPanel = onPunctuationPanel)
        KeyCap(onClick = onSpace, weight = 3f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "space", fontSize = 16.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        KeyCap(onClick = { onCommit(".") }, height = 52.dp) {
            Text(text = ".", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
        }
        KeyCap(onClick = onEnter, weight = 1.4f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "⏎", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1.4f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}
