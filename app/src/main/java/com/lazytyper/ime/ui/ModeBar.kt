package com.lazytyper.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Top bar: an app label on the left and a right-aligned segmented control that switches
 * the active [InputMode], Typeless-style. The control shows three segments — VOICE, EN
 * and a single Chinese segment that covers both PINYIN and ZHUYIN.
 *
 * The Chinese segment's label is 拼 or 注 depending on which sub-mode is active. Tapping
 * it when a Chinese mode is ALREADY active flips 拼音 ⇄ 注音 (per the user: "在拼音的拼字
 * 上面點一下就可以切換"); tapping it from another mode resumes [chineseMode], the last-used
 * Chinese sub-mode. The current segment is highlighted.
 */
@Composable
fun ModeBar(
    current: InputMode,
    chineseMode: InputMode,
    onSelect: (InputMode) -> Unit,
    onSwitchKeyboard: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenClipboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // ⌨ opens the system keyboard picker to switch to another installed keyboard.
            Text(
                text = "⌨",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.tertiary,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onSwitchKeyboard)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                text = "LazyTyper",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // 📋 opens the clipboard / voice-dictation history to re-paste a past result.
            Text(
                text = "📋",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.tertiary,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenClipboard)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            // ⚙ opens LazyTyper's own settings (AI backend, custom words, personalisation…).
            Text(
                text = "⚙",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.tertiary,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Row(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp),
        ) {
            Segment(
                label = InputMode.VOICE.label,
                selected = current == InputMode.VOICE,
                onClick = { onSelect(InputMode.VOICE) },
            )
            Segment(
                label = InputMode.EN.label,
                selected = current == InputMode.EN,
                onClick = { onSelect(InputMode.EN) },
            )
            // One segment for both Chinese sub-modes: label reflects the active/last sub-mode;
            // tapping toggles when already Chinese, otherwise resumes the last Chinese sub-mode.
            val chineseLabel = (if (current.isChinese) current else chineseMode).label
            Segment(
                label = chineseLabel,
                selected = current.isChinese,
                onClick = {
                    onSelect(
                        when {
                            current == InputMode.PINYIN -> InputMode.ZHUYIN
                            current == InputMode.ZHUYIN -> InputMode.PINYIN
                            else -> chineseMode
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun Segment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontSize = 14.sp,
        color =
            if (selected) {
                MaterialTheme.colorScheme.onTertiary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        modifier =
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                ).clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}
