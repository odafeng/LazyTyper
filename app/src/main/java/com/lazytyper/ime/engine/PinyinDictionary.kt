package com.lazytyper.ime.engine

/**
 * Compact Pinyin -> Hanzi lookup table plus syllable segmentation.
 *
 * The data is a flat `syllable -> candidate characters` map bundled in
 * `assets/pinyin_dict.json` (toneless Hanyu Pinyin syllables; candidates are
 * pre-ranked by character frequency). This class is deliberately free of Android
 * dependencies so it can be unit-tested on the plain JVM: construct it with
 * [fromJson] over the raw asset text.
 */
class PinyinDictionary(private val table: Map<String, List<String>>) {
    /** Candidate Hanzi for a single toneless syllable, frequency-ranked (may be empty). */
    fun candidates(syllable: String): List<String> = table[syllable].orEmpty()

    /** True when [syllable] is a known pinyin reading. */
    fun isSyllable(syllable: String): Boolean = table.containsKey(syllable)

    /**
     * Greedy longest-match segmentation of a latin pinyin [buffer] into known
     * syllables. Unmatched leftover letters are returned as the trailing element so
     * the caller can keep them in the pre-edit. Example: "nihao" -> ["ni", "hao"].
     */
    fun segment(buffer: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < buffer.length) {
            val end = longestSyllableEnd(buffer, i)
            if (end > i) {
                out.add(buffer.substring(i, end))
                i = end
            } else {
                // No syllable starts here; keep the rest verbatim and stop.
                out.add(buffer.substring(i))
                break
            }
        }
        return out
    }

    private fun longestSyllableEnd(
        buffer: String,
        start: Int,
    ): Int {
        var end = minOf(buffer.length, start + MAX_SYLLABLE_LEN)
        while (end > start) {
            if (isSyllable(buffer.substring(start, end))) return end
            end--
        }
        return start
    }

    companion object {
        private const val MAX_SYLLABLE_LEN = 6 // longest pinyin syllables: zhuang, chuang...

        /**
         * Parses the bundled flat JSON object `{"syllable":"候選字串", ...}`. The asset
         * contains no escape sequences and values are CJK characters split one per
         * candidate, which keeps this parser intentionally tiny (no JSON dependency).
         */
        private val ENTRY = Regex("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"")

        fun fromJson(json: String): PinyinDictionary {
            val table = HashMap<String, List<String>>()
            ENTRY.findAll(json).forEach { match ->
                val (key, value) = match.destructured
                table[key] = value.map { it.toString() }
            }
            return PinyinDictionary(table)
        }
    }
}
