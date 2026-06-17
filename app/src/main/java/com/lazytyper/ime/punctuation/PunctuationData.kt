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

    /** Glyphs for a width, in display order. */
    fun glyphsFor(width: PunctuationWidth): List<String> =
        when (width) {
            PunctuationWidth.HALF -> half
            PunctuationWidth.FULL -> full
        }
}
