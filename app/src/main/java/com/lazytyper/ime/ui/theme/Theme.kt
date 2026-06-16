package com.lazytyper.ime.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Refined dark palette with real depth: the root panel, the keys and the filled action keys sit at
// three distinct elevations (near-black -> raised -> more raised) so the surface reads layered, not
// flat. Outlines are a low-contrast hairline. A single restrained blue accent (NOT purple) marks
// only the active things — the mic and the selected mode — so the rest stays calm and premium.
private val RootBg = Color(0xFF09090C) // keyboard root background (near-black for strong contrast)
private val KeySurface = Color(0xFF2D2F38) // letter keys — clearly raised so they read as tiles
private val ActionKey = Color(0xFF3B3E48) // filled keys (space / 換行 / ⌫) — one step brighter
private val OnDark = Color(0xFFF1F1F4) // primary text / glyphs (high contrast)
private val Muted = Color(0xFF92939B) // secondary text / hints
private val Accent = Color(0xFFCBA86A) // restrained champagne gold — active mode + mic + best candidate
private val OnAccent = Color(0xFF20180A) // dark warm text/glyph on the gold accent
private val SoftRed = Color(0xFFE5707E) // recording pulse + error states (softer than pure red)

private val LazyTyperColors =
    darkColorScheme(
        primary = ActionKey,
        onPrimary = OnDark,
        tertiary = Accent,
        onTertiary = OnAccent,
        surface = KeySurface,
        onSurface = OnDark,
        surfaceVariant = RootBg,
        onSurfaceVariant = Muted,
        background = RootBg,
        onBackground = OnDark,
        // Transparent so the OutlinedButton keys lose their boxed border and read as clean filled
        // tiles — the raised surface colour alone separates them from the dark background.
        outline = Color(0x00000000),
        error = SoftRed,
        onError = OnAccent,
    )

// Slightly larger, consistent corner radii read softer and more premium than the M3 defaults.
private val LazyTyperShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(11.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(18.dp),
    )

/** Wraps keyboard / settings UI in the refined dark theme. */
@Composable
fun LazyTyperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LazyTyperColors, shapes = LazyTyperShapes, content = content)
}
