package com.lazytyper.ime.punctuation

/**
 * A curated, categorized set of common punctuation marks for the tappable
 * [com.lazytyper.ime.ui.PunctuationPanel].
 *
 * [PunctuationCategory.COMMON] holds the everyday full-width CJK marks, [BRACKETS] the
 * paired brackets/quotes (full-width), and [HALF] the English half-width marks for when
 * ASCII punctuation is wanted. Tapping a glyph commits exactly that string.
 */
enum class PunctuationCategory(val label: String) {
    COMMON("常用"),
    BRACKETS("括號"),
    HALF("英文"),
}

object PunctuationData {
    val common =
        listOf(
            "，", "。", "！", "？", "、", "；", "：", "…", "—", "～",
            "·", "．", "「", "」", "“", "”", "（", "）", "％", "＆",
        )

    val brackets =
        listOf(
            "「", "」", "『", "』", "（", "）", "《", "》", "〈", "〉",
            "【", "】", "〔", "〕", "［", "］", "｛", "｝", "“", "”",
            "‘", "’", "〝", "〞", "＜", "＞",
        )

    val half =
        listOf(
            ",", ".", "!", "?", ";", ":", "'", "\"", "(", ")",
            "[", "]", "{", "}", "<", ">", "/", "\\", "|", "-",
            "_", "+", "=", "*", "&", "%", "#", "@", "~", "`",
        )

    /** Glyphs for a category, in display order. */
    fun glyphsFor(category: PunctuationCategory): List<String> =
        when (category) {
            PunctuationCategory.COMMON -> common
            PunctuationCategory.BRACKETS -> brackets
            PunctuationCategory.HALF -> half
        }
}
