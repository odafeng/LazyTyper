package com.lazytyper.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazytyper.ime.punctuation.PunctuationData
import com.lazytyper.ime.punctuation.PunctuationWidth

/**
 * The tappable punctuation panel. A top 半形 / 全形 toggle selects the [PunctuationWidth]
 * of the grid shown; tapping a mark commits it via [onCommit] and the panel stays open.
 * Styling mirrors the [EmojiPanel].
 *
 * [defaultWidth] is the width the panel opens at — EN mode passes 半形 (HALF) so direct English
 * typing gets ASCII punctuation by default, Chinese modes keep 全形 (FULL). It re-applies whenever
 * the effective default changes (e.g. switching mode while the panel is open), and the user can
 * still flip the toggle by hand within the session.
 */
@Composable
fun PunctuationPanel(
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    defaultWidth: PunctuationWidth = PunctuationWidth.FULL,
) {
    var width by remember(defaultWidth) { mutableStateOf(defaultWidth) }
    val glyphs = PunctuationData.glyphsFor(width)

    Column(modifier = modifier.fillMaxWidth()) {
        WidthToggle(current = width, onSelect = { width = it })
        DigitRow(width = width, onTap = onCommit)
        PunctuationGrid(glyphs = glyphs, onTap = onCommit)
        PanelActionRow(
            onBackspace = onBackspace,
            onBackspaceLong = onDeleteLine,
            onEnter = onEnter,
            onClose = onClose,
            onSpace = { onCommit(" ") },
        )
    }
}

@Composable
private fun WidthToggle(
    current: PunctuationWidth,
    onSelect: (PunctuationWidth) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PunctuationWidth.entries.forEach { entry ->
            val selected = entry == current
            Text(
                text = entry.label,
                fontSize = 14.sp,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ).clickable { onSelect(entry) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun DigitRow(
    width: PunctuationWidth,
    onTap: (String) -> Unit,
) {
    val digits =
        if (width == PunctuationWidth.FULL) {
            listOf("１", "２", "３", "４", "５", "６", "７", "８", "９", "０")
        } else {
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        digits.forEach { d ->
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onTap(d) },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = d, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun PunctuationGrid(
    glyphs: List<String>,
    onTap: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 44.dp),
        modifier = Modifier.fillMaxWidth().height(200.dp).padding(horizontal = 4.dp),
    ) {
        items(glyphs) { mark ->
            Box(
                modifier =
                    Modifier
                        .padding(3.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onTap(mark) },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = mark, fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
