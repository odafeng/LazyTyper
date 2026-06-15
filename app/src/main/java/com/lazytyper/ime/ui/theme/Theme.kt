package com.lazytyper.ime.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Typeless-style dark, neutral palette — deliberately no purple/accent hue.
private val PanelBackground = Color(0xFF1F1F22) // keyboard root background
private val KeySurface = Color(0xFF2C2C2E) // letter keys / unselected chips
private val KeyFilled = Color(0xFF3A3A3C) // filled keys (space / 換行 / ⌫)
private val OnDark = Color(0xFFECECEC) // primary text / glyphs
private val Muted = Color(0xFF9A9A9E) // secondary text / hints
private val Outline = Color(0xFF48484A) // key borders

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
