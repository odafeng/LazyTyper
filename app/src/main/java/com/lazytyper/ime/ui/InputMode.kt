package com.lazytyper.ime.ui

/**
 * The three input modes selectable from the top segmented toggle (Typeless-style):
 * VOICE (voice-first main screen), EN (direct English QWERTY), PINYIN (Chinese typing).
 *
 * Emoji / punctuation are no longer modes — they are overlay panels reached via the
 * persistent corner key (see [Overlay]).
 *
 * [label] is the glyph shown on the segmented toggle.
 */
enum class InputMode(val label: String) {
    VOICE("🎙"),
    EN("EN"),
    PINYIN("拼"),
}
