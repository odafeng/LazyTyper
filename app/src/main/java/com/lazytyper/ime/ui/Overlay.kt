package com.lazytyper.ime.ui

/**
 * The overlay panel currently covering the keyboard body, or [NONE] when the active
 * [InputMode] panel is shown. The overlay is opened by the persistent corner key
 * (tap → [EMOJI], long-press → [PUNCTUATION]) and stays latched until dismissed.
 */
enum class Overlay {
    NONE,
    EMOJI,
    PUNCTUATION,
    CLIPBOARD,
}
