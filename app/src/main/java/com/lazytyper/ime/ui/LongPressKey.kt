package com.lazytyper.ime.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/**
 * A key that distinguishes a tap from a long-press — used for ，/。 (long-press → ？/！) and ⌫
 * (long-press → delete the whole line). Shares the same premium look as [KeyCap]: top-lit gradient,
 * soft shadow, and a press-scale for tactile feedback. [filled] uses the action-key colour.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LongPressKey(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    onDoubleClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val base = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, label = "lpScale")
    val shape = MaterialTheme.shapes.small
    val top = lerp(base, Color.White, if (pressed) 0.20f else 0.08f)
    val bottom = lerp(base, Color.Black, 0.06f)
    Box(
        modifier =
            modifier
                .height(52.dp)
                .scale(scale)
                .shadow(if (pressed) 0.dp else 4.dp, shape, clip = false)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(top, bottom)))
                .combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onDoubleClick = onDoubleClick,
                ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
