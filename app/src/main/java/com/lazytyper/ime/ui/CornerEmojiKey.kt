package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The persistent bottom-end corner key shown in every input mode (Typeless "@"-style).
 * Tap opens the emoji overlay; long-press opens the punctuation overlay. Both overlays
 * latch (stay open after finger up) — see [Overlay] in [KeyboardScreen].
 */
@Composable
fun CornerEmojiKey(
    onEmoji: () -> Unit,
    onPunctuation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        LongPressKey(
            onClick = onEmoji,
            onLongClick = onPunctuation,
            modifier = Modifier.weight(1f),
        ) {
            Text(text = "😀 / 標點", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
