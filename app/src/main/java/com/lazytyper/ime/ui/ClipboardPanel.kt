package com.lazytyper.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * History panel listing recent clips AND every voice-dictation result (newest first), so a past
 * utterance can be re-pasted at any time — tapping a row commits it via [onPaste]. 清除 wipes the
 * stored history; the shared [PanelActionRow] keeps ⌫ / 換行 / 返回鍵盤 available without leaving.
 * The list itself is fed by [com.lazytyper.ime.engine.ClipboardHistory].
 */
@Composable
fun ClipboardPanel(
    items: List<String>,
    onPaste: (String) -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                text = if (items.isEmpty()) "尚無紀錄（語音辨識與複製的內容會出現在這裡）" else "點一下即可貼上",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (items.isNotEmpty()) {
                Text(
                    text = "清除",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClear)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().height(196.dp).padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(items) { entry ->
                HistoryRow(text = entry, onClick = { onPaste(entry) })
            }
        }
        PanelActionRow(
            onBackspace = onBackspace,
            onBackspaceLong = onDeleteLine,
            onEnter = onEnter,
            onClose = onClose,
        )
    }
}

@Composable
private fun HistoryRow(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
