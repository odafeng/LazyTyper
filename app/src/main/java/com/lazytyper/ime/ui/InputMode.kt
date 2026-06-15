package com.lazytyper.ime.ui

/**
 * The input modes selectable from the top segmented toggle (Typeless-style):
 * VOICE (voice-first main screen), EN (direct English QWERTY), and the two Chinese
 * sub-modes PINYIN / ZHUYIN. Both Chinese sub-modes share ONE segment in the [ModeBar]:
 * tapping it while a Chinese mode is already active flips 拼音 ⇄ 注音 (see [isChinese]).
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
    ZHUYIN("注"),
    ;

    /** True for the two Chinese sub-modes that share the toggle's Chinese segment. */
    val isChinese: Boolean get() = this == PINYIN || this == ZHUYIN
}
