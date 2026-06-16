package com.lazytyper.ime.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Premium key tile: a top-lit vertical gradient + soft drop shadow makes it read as a raised
 * physical key, and a press scales it down + brightens it for tactile feedback. Used across all
 * keyboards so every key feels the same.
 */
@Composable
fun RowScope.KeyCap(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    weight: Float = 1f,
    height: Dp = 50.dp,
    tone: KeyTone = KeyTone.SURFACE,
    content: @Composable BoxScope.() -> Unit,
) {
    val base =
        when (tone) {
            KeyTone.SURFACE -> MaterialTheme.colorScheme.surface
            KeyTone.ACTION -> MaterialTheme.colorScheme.primary
            KeyTone.ACCENT -> MaterialTheme.colorScheme.tertiary
        }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, label = "keyScale")
    val shape = MaterialTheme.shapes.small
    // Top edge lifted toward white (more so when pressed), bottom slightly toward black → a subtle
    // glassy sheen that sells the "raised key" look on the dark panel.
    val top = lerp(base, Color.White, if (pressed) 0.20f else 0.08f)
    val bottom = lerp(base, Color.Black, 0.06f)
    Box(
        modifier =
            modifier
                .weight(weight)
                .height(height)
                .scale(scale)
                .shadow(if (pressed) 0.dp else 4.dp, shape, clip = false)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(top, bottom)))
                .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
