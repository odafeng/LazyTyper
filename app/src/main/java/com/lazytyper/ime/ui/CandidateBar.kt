package com.lazytyper.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Top strip showing the live pre-edit and the candidates as rounded chips. The best candidate
 * (index 0) is tinted with the accent so the eye lands on it; tapping a chip commits via [onSelect].
 */
@Composable
fun CandidateBar(
    composing: String,
    candidates: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    clipboard: List<String> = emptyList(),
    onPasteClip: (String) -> Unit = {},
) {
    // When nothing is being composed and there are no candidates, the bar offers recent clipboard
    // entries to re-paste; as soon as the user types, candidates take the strip back over.
    val showClips = composing.isEmpty() && candidates.isEmpty() && clipboard.isNotEmpty()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (composing.isNotEmpty()) {
            Text(
                text = composing,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showClips) {
                itemsIndexed(clipboard) { _, clip ->
                    CandidateChip(
                        text = clipLabel(clip),
                        selected = false,
                        onClick = { onPasteClip(clip) },
                        icon = ImeIcons.ContentPaste,
                    )
                }
            } else {
                itemsIndexed(candidates) { index, candidate ->
                    CandidateChip(text = candidate, selected = index == 0, onClick = { onSelect(index) })
                }
            }
        }
    }
}

/** A one-line, truncated label for a clipboard entry; the chip's paste icon marks it as a clip. */
private fun clipLabel(clip: String): String {
    val flat = clip.replace('\n', ' ').trim()
    return if (flat.length > CLIP_LABEL_MAX) flat.take(CLIP_LABEL_MAX) + "…" else flat
}

private const val CLIP_LABEL_MAX = 16

@Composable
private fun CandidateChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    val background =
        if (selected) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    Row(
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.small)
                .background(background)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = text,
            fontSize = if (icon != null) 16.sp else 20.sp,
            color = if (selected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
