package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared 換行 (newline) + ⌫ (backspace) + 返回鍵盤 row for the emoji / punctuation panels,
 * so text can be edited and the panel dismissed without leaving it. Long-pressing ⌫
 * deletes the line. When [onSpace] is supplied a 空格 key is shown between 換行 and ⌫
 * (the punctuation panel passes it so a space is typeable without leaving the panel).
 */
@Composable
fun PanelActionRow(
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSpace: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(
            onClick = onEnter,
            modifier = Modifier.weight(if (onSpace != null) 2f else 3f).height(48.dp),
        ) {
            Text(text = "換行", fontSize = 16.sp)
        }
        if (onSpace != null) {
            Button(
                onClick = onSpace,
                modifier = Modifier.weight(3f).height(48.dp),
            ) {
                Text(text = "空格", fontSize = 16.sp)
            }
        }
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        Button(
            onClick = onClose,
            // Slimmer content padding + single line so the label fits its slot even when the space
            // key is present (it used to wrap to "⌨ 返 / 回" once the row gained a fourth button).
            modifier = Modifier.weight(2f).height(48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            Text(text = "⌨返回", fontSize = 14.sp, maxLines = 1, softWrap = false)
        }
    }
}
