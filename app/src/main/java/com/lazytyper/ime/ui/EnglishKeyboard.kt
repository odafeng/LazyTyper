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
 * Enter ([onEnter]). Styling reuses [LongPressKey] and mirrors [PinyinKeyboard].
 */
private val DIGITS = "1234567890".toList()

@Composable
fun EnglishKeyboard(
    onCommit: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shifted by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                Text(text = label(letter), fontSize = 18.sp)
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
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(
            onClick = onShift,
            modifier = Modifier.weight(1.5f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
            colors =
                if (shifted) {
                    ButtonDefaults.buttonColors()
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                },
        ) {
            Text(text = "⇧", fontSize = 18.sp)
        }
        OutlinedButton(
            onClick = { onCommit(",") },
            modifier = Modifier.weight(1f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
        ) {
            Text(text = ",", fontSize = 18.sp)
        }
        Button(
            onClick = onSpace,
            modifier = Modifier.weight(3f).height(48.dp),
        ) {
            Text(text = "space", fontSize = 16.sp)
        }
        OutlinedButton(
            onClick = { onCommit(".") },
            modifier = Modifier.weight(1f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
        ) {
            Text(text = ".", fontSize = 18.sp)
        }
        Button(
            onClick = onEnter,
            modifier = Modifier.weight(1.5f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(text = "⏎", fontSize = 18.sp)
        }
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
