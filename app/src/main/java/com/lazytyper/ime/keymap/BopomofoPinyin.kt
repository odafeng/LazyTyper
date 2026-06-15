package com.lazytyper.ime.keymap

/**
 * Componential converter from a Bopomofo (注音) syllable to its toneless Hanyu Pinyin
 * spelling, so 注音 taps can drive the SAME pinyin [com.lazytyper.ime.engine.ImeEngine]
 * (the Hanzi dictionary is keyed by toneless pinyin). No Hanzi mapping lives here — only
 * the standard Bopomofo→pinyin orthography.
 *
 * A syllable is decomposed into 聲母 (initial), 介音 (medial ㄧㄨㄩ) and 韻母 (final),
 * then reassembled with the special spellings every Pinyin romanisation uses:
 *  - syllabic consonants: ㄓ→zhi, ㄔ→chi, ㄕ→shi, ㄖ→ri, ㄗ→zi, ㄘ→ci, ㄙ→si
 *    (only when the syllable has no medial and no final);
 *  - zero-initial spellings: ㄧ→yi, ㄧ+final→y…(ㄧㄢ→yan), ㄨ→wu, ㄨ+final→w…(ㄨㄛ→wo),
 *    ㄩ→yu, ㄩ+final→yu…(ㄩㄢ→yuan);
 *  - contractions after an initial: iou→iu (ㄋㄧㄡ→niu), uei→ui (ㄍㄨㄟ→gui),
 *    uen→un (ㄌㄨㄣ→lun), ㄨㄥ→ong (ㄓㄨㄥ→zhong);
 *  - ü handling: j/q/x + ü → u (ㄐㄩ→ju), and n/l + ü → u (ㄋㄩ→nu, ㄌㄩㄝ→lue) to match
 *    the dictionary's keying.
 *
 * Tone marks (ˊˇˋ˙) and the implicit first tone carry no spelling but FINALISE the
 * current syllable. [bufferToPinyin] converts a whole Bopomofo buffer (symbols plus tone
 * marks / spaces as delimiters) into the concatenated toneless pinyin string.
 */
object BopomofoPinyin {
    /** The 37 Bopomofo symbols, in standard order: 21 initials, 3 medials, 13 finals. */
    val initials = "ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙ".toList()
    val medials = "ㄧㄨㄩ".toList()
    val finals = "ㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦ".toList()

    /** All four tone marks plus the implicit first tone (space). All act as delimiters. */
    val tones = "ˊˇˋ˙".toList()

    private val initialMap =
        mapOf(
            'ㄅ' to "b", 'ㄆ' to "p", 'ㄇ' to "m", 'ㄈ' to "f",
            'ㄉ' to "d", 'ㄊ' to "t", 'ㄋ' to "n", 'ㄌ' to "l",
            'ㄍ' to "g", 'ㄎ' to "k", 'ㄏ' to "h",
            'ㄐ' to "j", 'ㄑ' to "q", 'ㄒ' to "x",
            'ㄓ' to "zh", 'ㄔ' to "ch", 'ㄕ' to "sh", 'ㄖ' to "r",
            'ㄗ' to "z", 'ㄘ' to "c", 'ㄙ' to "s",
        )

    /** Syllabic-consonant spelling used when an initial stands alone (no medial, no final). */
    private val syllabic =
        mapOf(
            'ㄓ' to "zhi",
            'ㄔ' to "chi",
            'ㄕ' to "shi",
            'ㄖ' to "ri",
            'ㄗ' to "zi",
            'ㄘ' to "ci",
            'ㄙ' to "si",
        )

    private val finalMap =
        mapOf(
            'ㄚ' to "a", 'ㄛ' to "o", 'ㄜ' to "e", 'ㄝ' to "e",
            'ㄞ' to "ai", 'ㄟ' to "ei", 'ㄠ' to "ao", 'ㄡ' to "ou",
            'ㄢ' to "an", 'ㄣ' to "en", 'ㄤ' to "ang", 'ㄥ' to "eng", 'ㄦ' to "er",
        )

    private val initialSet = initials.toSet()
    private val medialSet = medials.toSet()
    private val finalSet = finals.toSet()

    /** True for any of the 37 Bopomofo symbols (initial / medial / final). */
    fun isSymbol(c: Char): Boolean = c in initialSet || c in medialSet || c in finalSet

    /** True for the four tone marks (delimiters that finalise a syllable). */
    fun isTone(c: Char): Boolean = c in tones

    /**
     * Convert one Bopomofo syllable (no tone marks) to toneless pinyin. Unknown/partial
     * input falls through best-effort (so an in-progress syllable still produces letters).
     */
    fun syllableToPinyin(syllable: String): String {
        if (syllable.isEmpty()) return ""
        var i = 0
        val initialCh = syllable[i].takeIf { it in initialSet }
        if (initialCh != null) i++
        val medialCh = syllable.getOrNull(i)?.takeIf { it in medialSet }
        if (medialCh != null) i++
        val finalCh = syllable.getOrNull(i)?.takeIf { it in finalSet }

        val initial = initialCh?.let { initialMap.getValue(it) } ?: ""
        val rawFinal = finalCh?.let { finalMap.getValue(it) } ?: ""

        return when {
            // Lone initial → syllabic consonant (ㄓ→zhi, ㄗ→zi …) or the bare initial.
            initialCh != null && medialCh == null && finalCh == null ->
                syllabic[initialCh] ?: initial
            initial.isEmpty() -> zeroInitial(medialCh, rawFinal)
            else -> withInitial(initial, medialCh, rawFinal)
        }
    }

    /** Zero-initial spellings: ㄧ→yi/y…, ㄨ→wu/w…, ㄩ→yu…. */
    private fun zeroInitial(
        medialCh: Char?,
        rawFinal: String,
    ): String =
        when (medialCh) {
            'ㄧ' -> if (rawFinal.isEmpty()) "yi" else "y$rawFinal" // ㄧㄢ→yan, ㄧㄠ→yao, ㄧㄥ→ying
            'ㄨ' ->
                when {
                    rawFinal.isEmpty() -> "wu"
                    rawFinal == "eng" -> "weng"
                    else -> "w$rawFinal" // ㄨㄛ→wo, ㄨㄢ→wan, ㄨㄟ→wei
                }
            'ㄩ' ->
                when {
                    rawFinal.isEmpty() -> "yu"
                    else -> "yu$rawFinal" // ㄩㄢ→yuan, ㄩㄣ→yun, ㄩㄝ→yue
                }
            else -> rawFinal // bare final, no medial (ㄢ→an, ㄠ→ao …)
        }

    /** Initial + (medial)(final), applying iou→iu, uei→ui, uen→un, ㄨㄥ→ong and ü→u. */
    private fun withInitial(
        initial: String,
        medialCh: Char?,
        rawFinal: String,
    ): String {
        val rime =
            when (medialCh) {
                'ㄧ' -> "i$rawFinal" // ㄋㄧ→ni, ㄋㄧㄢ→nian; iu contraction below
                'ㄨ' ->
                    when (rawFinal) {
                        "eng" -> "ong" // ㄓㄨㄥ→zhong
                        else -> "u$rawFinal" // ㄍㄨㄛ→guo, ㄍㄨㄟ→guei→gui below
                    }
                'ㄩ' -> "v$rawFinal" // ü handled per-initial below
                else -> rawFinal
            }
        return initial + applyU(contract(rime))
    }

    /** Pinyin orthographic contractions of a rime that follows an initial. */
    private fun contract(rime: String): String =
        when (rime) {
            "iou" -> "iu" // ㄋㄧㄡ→niu
            "uei" -> "ui" // ㄍㄨㄟ→gui
            "uen" -> "un" // ㄌㄨㄣ→lun
            else -> rime
        }

    /**
     * ü (held as 'v') becomes 'u': j/q/x always drop the dots (ㄐㄩ→ju); n/l also map to u
     * to match the dictionary's keying (女→nu, 略→lue).
     */
    private fun applyU(rime: String): String = if (rime.startsWith("v")) "u" + rime.substring(1) else rime

    /**
     * Convert a whole Bopomofo buffer — symbols interleaved with tone marks / spaces that
     * act as syllable delimiters — into the concatenated toneless pinyin string.
     *
     * A new syllable starts whenever an initial follows a non-empty syllable, when a tone
     * mark / space is seen, or when a symbol cannot extend the current syllable structure
     * (initial → medial → final). This keeps multi-syllable buffers (ㄋㄧˇㄏㄠˇ→nihao)
     * correctly segmented without an external dictionary.
     */
    fun bufferToPinyin(buffer: String): String {
        val out = StringBuilder()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                out.append(syllableToPinyin(current.toString()))
                current.setLength(0)
            }
        }
        for (c in buffer) {
            when {
                isTone(c) || c == ' ' -> flush()
                c in initialSet -> {
                    // An initial always begins a fresh syllable.
                    flush()
                    current.append(c)
                }
                c in medialSet -> {
                    // Medial can only follow an initial or start a syllable; a second medial
                    // or a medial after a final means a new (zero-initial) syllable.
                    if (current.any { it in medialSet || it in finalSet }) flush()
                    current.append(c)
                }
                c in finalSet -> {
                    // A final ends the rime; a second final means a new syllable.
                    if (current.any { it in finalSet }) flush()
                    current.append(c)
                }
            }
        }
        flush()
        return out.toString()
    }
}
