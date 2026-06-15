package com.lazytyper.ime.engine

import kotlin.math.ln

/**
 * Word-level Pinyin -> Hanzi dictionary plus syllable segmentation and a Viterbi
 * sentence decoder.
 *
 * Two compact, dependency-free assets back this class (parsed by [fromAssets]):
 *  - `pinyin_syllables.txt`: a space-separated set of every valid toneless Hanyu
 *    Pinyin syllable, used to segment the latin buffer.
 *  - `pinyin_words.txt`: one `pinyinkey\tHanzi\tfreq` entry per line. The key is the
 *    concatenation of the word's toneless syllables (e.g. `jintian` for 今天) and the
 *    frequency comes from a jieba-derived word-frequency list (Traditional output via
 *    OpenCC). Entries are pre-sorted by key then descending frequency.
 *
 * The class is free of Android dependencies so it is unit-testable on the plain JVM.
 */
class PinyinDictionary(
    private val syllables: Set<String>,
    private val words: Map<String, List<Entry>>,
) {
    /** One Hanzi reading of a pinyin key together with its corpus frequency. */
    data class Entry(val hanzi: String, val freq: Long)

    private val logTotal: Double = ln(words.values.sumOf { list -> list.sumOf { it.freq } }.toDouble())

    /** True when [syllable] is a known toneless pinyin reading. */
    fun isSyllable(syllable: String): Boolean = syllables.contains(syllable)

    /**
     * Hanzi candidates for a single syllable (or any whole pinyin key), most frequent
     * first. Used both by callers wanting per-key alternatives and by the decoder.
     */
    fun candidates(key: String): List<String> = words[key].orEmpty().map { it.hanzi }

    /**
     * Greedy longest-match segmentation of a latin pinyin [buffer] into known
     * syllables. Any unmatched leftover letters are returned as the trailing element
     * so the caller can keep them in the pre-edit. Example: "nihao" -> ["ni", "hao"].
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
                out.add(buffer.substring(i))
                break
            }
        }
        return out
    }

    /**
     * Sentence-level decode of [buffer]: segments it into syllables and runs a Viterbi
     * DP over the word dictionary, maximising the summed log-probability of the chosen
     * words. Because each word contributes one (negative) log-probability term, the
     * decoder naturally prefers genuine multi-syllable words over splitting into common
     * single characters.
     *
     * Returns the best full-sentence string for the syllable-segmentable prefix; any
     * trailing letters that do not form a known syllable are appended verbatim so the
     * user still sees their in-progress input. Returns "" only for an empty buffer.
     */
    fun decode(buffer: String): String {
        if (buffer.isEmpty()) return ""
        val segs = segment(buffer)
        val syllableCount = segs.count { isSyllable(it) }
        val tail = if (syllableCount < segs.size) segs.last() else ""
        if (syllableCount == 0) return tail
        val best = viterbi(segs.subList(0, syllableCount))
        return best + tail
    }

    /**
     * Alternative whole-sentence candidates for [buffer], best first. Index 0 is the
     * same string [decode] returns; the rest vary the *first* word so the user can
     * still pick a different leading interpretation (e.g. 中過 vs 中國). De-duplicated.
     */
    fun decodeCandidates(
        buffer: String,
        limit: Int = MAX_ALTERNATIVES,
    ): List<String> {
        if (buffer.isEmpty()) return emptyList()
        val segs = segment(buffer)
        val syllableCount = segs.count { isSyllable(it) }
        val tail = if (syllableCount < segs.size) segs.last() else ""
        if (syllableCount == 0) return listOfNotNull(tail.ifEmpty { null })

        val core = segs.subList(0, syllableCount)
        val out = LinkedHashSet<String>()
        out.add(viterbi(core) + tail)

        // Alternatives: force a different leading word, then optimally decode the rest.
        for (span in 1..minOf(MAX_WORD_SYLLABLES, core.size)) {
            if (out.size >= limit) break
            val key = core.subList(0, span).joinToString("")
            val rest = if (span < core.size) viterbi(core.subList(span, core.size)) else ""
            for (lead in words[key].orEmpty()) {
                out.add(lead.hanzi + rest + tail)
                if (out.size >= limit) break
            }
        }
        return out.toList()
    }

    /** Runs the Viterbi DP over a list of valid syllables and returns the best string. */
    private fun viterbi(segs: List<String>): String {
        val n = segs.size
        val score = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val text = arrayOfNulls<String>(n + 1)
        val back = IntArray(n + 1) { -1 }
        score[0] = 0.0
        text[0] = ""
        for (i in 0 until n) {
            if (score[i] == Double.NEGATIVE_INFINITY) continue
            val maxJ = minOf(n, i + MAX_WORD_SYLLABLES)
            for (j in i + 1..maxJ) {
                val key = segs.subList(i, j).joinToString("")
                val entry = words[key]?.firstOrNull() ?: continue
                val s = score[i] + (ln(entry.freq.toDouble()) - logTotal)
                if (s > score[j]) {
                    score[j] = s
                    text[j] = entry.hanzi
                    back[j] = i
                }
            }
        }
        if (score[n] == Double.NEGATIVE_INFINITY) {
            // Should not happen given single-char coverage, but fall back to syllables.
            return segs.joinToString("")
        }
        val parts = ArrayDeque<String>()
        var i = n
        while (i > 0) {
            parts.addFirst(text[i].orEmpty())
            i = back[i]
        }
        return parts.joinToString("")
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
        private const val MAX_WORD_SYLLABLES = 4 // dictionary caps words at 4 syllables
        private const val MAX_ALTERNATIVES = 8

        /**
         * Builds a dictionary from the two raw asset texts. Pure string parsing, no JSON
         * dependency, so it runs unmodified in plain-JVM unit tests.
         */
        fun fromAssets(
            syllablesText: String,
            wordsText: String,
        ): PinyinDictionary {
            val syllables = syllablesText.trim().split(' ').filter { it.isNotEmpty() }.toHashSet()
            val words = HashMap<String, MutableList<Entry>>()
            wordsText.lineSequence().forEach { line ->
                val parts = line.split('\t')
                val freq = parts.getOrNull(2)?.trim()?.toLongOrNull()
                if (parts.size >= 3 && freq != null) {
                    words.getOrPut(parts[0]) { mutableListOf() }.add(Entry(parts[1], freq))
                }
            }
            return PinyinDictionary(syllables, words)
        }
    }
}
