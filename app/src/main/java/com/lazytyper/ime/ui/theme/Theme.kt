package com.lazytyper.ime.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Typeless-style dark, neutral palette — deliberately no purple/accent hue.
private val PanelBackground = Color(0xFF141416) // keyboard root background (deep)
private val KeySurface = Color(0xFF2B2B30) // letter keys / unselected chips (visible vs bg)
private val KeyFilled = Color(0xFF3C3C42) // filled keys (space / 換行 / ⌫)
private val OnDark = Color(0xFFF3F3F4) // primary text / glyphs (high contrast)
private val Muted = Color(0xFF9B9BA1) // secondary text / hints
private val Outline = Color(0xFF4A4A50) // key borders

private val LazyTyperColors =
    darkColorScheme(
        primary = KeyFilled,
        onPrimary = OnDark,
        surface = KeySurface,
        onSurface = OnDark,
        surfaceVariant = PanelBackground,
        onSurfaceVariant = Muted,
        background = PanelBackground,
        onBackground = OnDark,
        outline = Outline,
    )

/** Wraps keyboard / settings UI in the Typeless-style dark theme. */
@Composable
fun LazyTyperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LazyTyperColors, content = content)
}
