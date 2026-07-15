package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A normal-sized key that lives inside a keyboard's function row (Typeless "@"-style): tap opens
 * the emoji overlay. Sits in the same row as the other keys rather than on its own line.
 */
@Composable
fun RowScope.EmojiKey(
    onEmoji: () -> Unit,
    weight: Float = 1.1f,
) {
    KeyCap(onClick = onEmoji, weight = weight, height = 52.dp) {
        Text(text = "😀", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Dedicated entry to the punctuation/symbol overlay — a plain tap key next to [EmojiKey]. */
@Composable
fun RowScope.SymbolKey(
    onPunctuationPanel: () -> Unit,
    weight: Float = 1.1f,
) {
    KeyCap(onClick = onPunctuationPanel, weight = weight, height = 52.dp) {
        Text(text = "符", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
