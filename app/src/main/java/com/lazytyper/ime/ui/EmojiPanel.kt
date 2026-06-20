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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazytyper.ime.emoji.EmojiCategory
import com.lazytyper.ime.emoji.EmojiData
import com.lazytyper.ime.emoji.EmojiRecentsStore

/**
 * The tappable emoji panel. A row of [EmojiCategory] tabs selects which curated grid of
 * emoji is shown; tapping an emoji commits it via [onCommit] and records it in the
 * recents store (persisted across keyboard restarts). The [EmojiCategory.RECENT] tab
 * shows those recents.
 */
@Composable
fun EmojiPanel(
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { EmojiRecentsStore(context) }
    var recents by remember { mutableStateOf(store.load()) }
    var category by remember { mutableStateOf(EmojiCategory.SMILEYS) }

    val glyphs =
        if (category == EmojiCategory.RECENT) recents else EmojiData.glyphsFor(category)

    Column(modifier = modifier.fillMaxWidth()) {
        CategoryTabs(current = category, onSelect = { category = it })
        if (glyphs.isEmpty()) {
            EmptyRecents()
        } else {
            EmojiGrid(
                glyphs = glyphs,
                onTap = { emoji ->
                    onCommit(emoji)
                    recents = store.add(emoji)
                },
            )
        }
        PanelActionRow(
            onSpace = { onCommit(" ") },
            onBackspace = onBackspace,
            onBackspaceLong = onDeleteLine,
            onEnter = onEnter,
            onClose = onClose,
        )
    }
}

@Composable
private fun CategoryTabs(
    current: EmojiCategory,
    onSelect: (EmojiCategory) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EmojiCategory.entries.forEach { entry ->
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
private fun EmojiGrid(
    glyphs: List<String>,
    onTap: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 44.dp),
        modifier = Modifier.fillMaxWidth().height(200.dp).padding(horizontal = 4.dp),
    ) {
        items(glyphs) { emoji ->
            Box(
                modifier =
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onTap(emoji) },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = emoji, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun EmptyRecents() {
    Box(
        modifier = Modifier.fillMaxWidth().height(200.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "尚無最近使用的 emoji",
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
