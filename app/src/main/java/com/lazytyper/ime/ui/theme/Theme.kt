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
private val SoftRed = Color(0xFFE5707E) // recording pulse + error states (softer than pure red)
private val OnError = Color(0xFF2A0E10) // dark text/glyph on the soft-red error

/**
 * Selectable accent palettes. The whole design rests on ONE accent colour (it marks only the
 * active things — the mic, the selected mode, the best candidate); everything else is the fixed
 * layered-dark foundation. Each preset is just that accent plus the dark text/glyph that sits on
 * it. [GOLD] is the original champagne default.
 */
enum class AccentTheme(
    val displayName: String,
    val accent: Color,
    val onAccent: Color,
) {
    GOLD("香檳金", Color(0xFFCBA86A), Color(0xFF20180A)),
    BLUE("天空藍", Color(0xFF6AA9E0), Color(0xFF081420)),
    GREEN("薄荷綠", Color(0xFF7FC8A0), Color(0xFF08200F)),
    CORAL("珊瑚紅", Color(0xFFE88C7D), Color(0xFF2A0E08)),
    PURPLE("薰衣草紫", Color(0xFFB69CE0), Color(0xFF140C26)),
    TEAL("青碧", Color(0xFF6FC7C7), Color(0xFF062020)),
    ;

    companion object {
        /** Resolve a stored name back to a preset, defaulting to [GOLD] for empty/unknown values. */
        fun fromName(name: String?): AccentTheme = entries.firstOrNull { it.name == name } ?: GOLD
    }
}

private fun lazyTyperColors(accent: AccentTheme) =
    darkColorScheme(
        primary = ActionKey,
        onPrimary = OnDark,
        tertiary = accent.accent,
        onTertiary = accent.onAccent,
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
        onError = OnError,
    )

// Slightly larger, consistent corner radii read softer and more premium than the M3 defaults.
private val LazyTyperShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(11.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(18.dp),
    )

/** Wraps keyboard / settings UI in the refined dark theme with the chosen [accent] (default gold). */
@Composable
fun LazyTyperTheme(
    accent: AccentTheme = AccentTheme.GOLD,
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = lazyTyperColors(accent), shapes = LazyTyperShapes, content = content)
}
