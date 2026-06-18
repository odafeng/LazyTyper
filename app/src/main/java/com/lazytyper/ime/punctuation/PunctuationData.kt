package com.lazytyper.ime.punctuation

/**
 * Punctuation marks for the tappable [com.lazytyper.ime.ui.PunctuationPanel], split by
 * character width. The panel's primary control is a 半形 / 全形 toggle: [PunctuationWidth.FULL]
 * is the everyday full-width CJK set, [PunctuationWidth.HALF] the ASCII half-width set.
 * Tapping a glyph commits exactly that string.
 */
enum class PunctuationWidth(val label: String) {
    HALF("半形"),
    FULL("全形"),
}

object PunctuationData {
    val full =
        listOf(
            "，", "。", "！", "？", "、", "；", "：", "…", "—", "～",
            "·", "．", "「", "」", "『", "』", "“", "”", "‘", "’",
            "（", "）", "《", "》", "〈", "〉", "【", "】", "〔", "〕",
            "％", "＆", "＠", "＃", "＊", "＄",
        )

    val half =
        listOf(
            ",", ".", "!", "?", ";", ":", "'", "\"", "(", ")",
            "[", "]", "{", "}", "<", ">", "/", "\\", "|", "-",
            "_", "+", "=", "*", "&", "%", "#", "@", "~", "`", "$",
        )

    /**
     * Text/character arrows. Width-agnostic (the same Unicode glyph in either mode), so they are
     * appended to whichever set is showing rather than duplicated into [full] / [half].
     */
    val arrows =
        listOf(
            "→", "←", "↑", "↓", "↔", "↕", "↖", "↗", "↘", "↙",
            "⇒", "⇐", "⇑", "⇓", "⇔", "⇄",
        )

    /** Glyphs for a width, in display order; the arrows trail the width-specific set. */
    fun glyphsFor(width: PunctuationWidth): List<String> =
        when (width) {
            PunctuationWidth.HALF -> half + arrows
            PunctuationWidth.FULL -> full + arrows
        }
}
