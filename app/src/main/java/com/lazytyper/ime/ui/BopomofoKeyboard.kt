package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazytyper.ime.keymap.BopomofoKey
import com.lazytyper.ime.keymap.BopomofoKeymap

private const val KEYS_PER_ROW = 10

/**
 * The Bopomofo key grid plus a function row (space / backspace). Each symbol key
 * reports its ASCII code via [onKey]; the engine maps it back to the phonetic symbol.
 */
@Composable
fun BopomofoKeyboard(
    onKey: (Char) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BopomofoKeymap.keys.chunked(KEYS_PER_ROW).forEach { row ->
            KeyRow(row = row, onKey = onKey)
        }
        FunctionRow(onSpace = onSpace, onBackspace = onBackspace)
    }
}

@Composable
private fun KeyRow(
    row: List<BopomofoKey>,
    onKey: (Char) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        row.forEach { key ->
            OutlinedButton(
                onClick = { onKey(key.asciiKey) },
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Text(text = key.symbol, fontSize = 18.sp)
            }
        }
        // Pad the last (short) row so keys keep a consistent width.
        repeat(KEYS_PER_ROW - row.size) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun FunctionRow(
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(
            onClick = onSpace,
            modifier = Modifier.weight(3f).height(48.dp),
        ) {
            Text(text = "空格／選字", fontSize = 16.sp)
        }
        Button(
            onClick = onBackspace,
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Text(text = "⌫", fontSize = 18.sp)
        }
    }
}
