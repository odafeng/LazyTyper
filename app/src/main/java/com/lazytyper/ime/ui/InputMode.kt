package com.lazytyper.ime.ui

/**
 * The panels the keyboard can show. PINYIN is the typing fallback; EMOJI / PUNCTUATION
 * are the tappable value-add panels; VOICE is the (later-phase) voice-first panel.
 *
 * [label] is the glyph shown on the persistent mode bar. Later agents fill in the
 * EMOJI / PUNCTUATION / VOICE panels; this enum is the single switch point they plug into.
 */
enum class InputMode(val label: String) {
    PINYIN("拼音"),
    EMOJI("😀"),
    PUNCTUATION("標點"),
    VOICE("🎤"),
}
