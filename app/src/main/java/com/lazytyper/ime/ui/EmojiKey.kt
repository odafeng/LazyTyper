package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp

/**
 * A normal-sized key that lives inside a keyboard's function row (Typeless "@"-style): tap opens
 * the emoji overlay, long-press opens the punctuation overlay. Sits in the same row as the other
 * keys rather than on its own line.
 */
@Composable
fun RowScope.EmojiKey(
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    weight: Float = 1.1f,
) {
    LongPressKey(
        onClick = onEmoji,
        onLongClick = onPunctuationPanel,
        modifier = Modifier.weight(weight),
    ) {
        Text(text = "😀", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
