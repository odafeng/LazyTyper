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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider

/**
 * Premium key tile: a top-lit vertical gradient + soft drop shadow makes it read as a raised
 * physical key, and a press scales it down + brightens it for tactile feedback. Used across all
 * keyboards so every key feels the same.
 *
 * Character keys (every tone except [KeyTone.ACTION], i.e. not space/enter) also pop a magnified
 * preview bubble above the finger while pressed — the Samsung-style cue, since the finger covers
 * the key itself.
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
    // Letter/symbol keys get the pop-up preview; space/enter (ACTION) don't.
    val showPreview = tone != KeyTone.ACTION
    var keySize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier =
            modifier
                .weight(weight)
                .height(height)
                .onSizeChanged { keySize = it }
                .scale(scale)
                .shadow(if (pressed) 0.dp else 4.dp, shape, clip = false)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(top, bottom)))
                .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (pressed && showPreview && keySize.width > 0) {
            KeyPreview(keySize = keySize, base = base, shape = shape, content = content)
        }
    }
}

/** Magnified key bubble shown above the pressed key (Samsung-style); [content] is re-rendered larger. */
@Composable
private fun KeyPreview(
    keySize: IntSize,
    base: Color,
    shape: Shape,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val provider =
        remember {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                ): IntOffset {
                    val x = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
                    val y = anchorBounds.top - popupContentSize.height
                    return IntOffset(
                        x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                        y.coerceAtLeast(0),
                    )
                }
            }
        }
    val w = with(density) { keySize.width.toDp() }
    val h = with(density) { keySize.height.toDp() }
    val top = lerp(base, Color.White, 0.22f)
    val bottom = lerp(base, Color.Black, 0.04f)
    Popup(popupPositionProvider = provider) {
        // padding(bottom) leaves a small gap so the bubble floats just above the key.
        Box(
            modifier = Modifier.padding(bottom = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(w * 1.3f)
                        .height(h * 1.45f)
                        .shadow(10.dp, shape, clip = false)
                        .clip(shape)
                        .background(Brush.verticalGradient(listOf(top, bottom))),
                contentAlignment = Alignment.Center,
            ) {
                Box(modifier = Modifier.scale(1.5f), contentAlignment = Alignment.Center, content = content)
            }
        }
    }
}
