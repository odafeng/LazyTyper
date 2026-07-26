package com.lazytyper.ime.ui

/**
 * The overlay panel currently covering the keyboard body, or [NONE] when the active
 * [InputMode] panel is shown. Overlays are opened by the persistent corner key
 * (tap → [EMOJI], long-press → [PUNCTUATION]) or by long-pressing the Chinese mode
 * segment (→ [HANDWRITING]), and stay latched until dismissed.
 */
enum class Overlay {
    NONE,
    EMOJI,
    PUNCTUATION,
    CLIPBOARD,
    HANDWRITING,
}
