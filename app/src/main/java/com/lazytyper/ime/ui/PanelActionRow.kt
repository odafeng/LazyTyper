package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared 換行 (newline) + ⌫ (backspace) row so the emoji / punctuation panels can edit
 * text without switching back to the typing keyboard.
 */
@Composable
fun PanelActionRow(
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(
            onClick = onEnter,
            modifier = Modifier.weight(3f).height(44.dp),
        ) {
            Text(text = "換行", fontSize = 16.sp)
        }
        Button(
            onClick = onBackspace,
            modifier = Modifier.weight(1f).height(44.dp),
        ) {
            Text(text = "⌫", fontSize = 18.sp)
        }
    }
}
