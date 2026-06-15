package com.lazytyper.ime.engine

import kotlin.math.ln

/**
 * Word-level Pinyin -> Hanzi dictionary plus a Dynamic-Programming / Viterbi sentence
 * decoder that runs directly over the raw latin buffer (no pre-segmentation step).
 *
 * Three compact, dependency-free assets back this class (parsed by [fromAssets]):
 *  - `pinyin_syllables.txt`: a space-separated set of every valid toneless Hanyu
 *    Pinyin syllable, used to enumerate syllable boundaries inside the buffer.
 *  - `pinyin_words.txt`: one `pinyinkey\tHanzi\tfreq` entry per line. The key is the
 *    concatenation of the word's toneless syllables (e.g. `jintian` for 今天) and the
 *    frequency comes from a jieba-derived word-frequency list (Traditional output via
 *    OpenCC). Entries are pre-sorted by key then descending frequency.
 *  - `pinyin_words_extra.txt` (optional): supplementary readings/phrases merged on top,
 *    covering rare single-syllable readings (e.g. `shei`->誰) the base list omits.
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

    /**
     * 首字母簡拼 (initials) index: for every multi-syllable word the concatenation of its
     * syllables' leading consonant letters (zh/ch/sh collapse to z/c/s) maps to the word
     * entries that share those initials, ranked by descending frequency.
     */
    private val initialsIndex: Map<String, List<Entry>> = buildInitialsIndex()

    /** True when [syllable] is a known toneless pinyin reading. */
    fun isSyllable(syllable: String): Boolean = syllables.contains(syllable)

    /**
     * Hanzi candidates for a single syllable (or any whole pinyin key), most frequent
     * first. Used both by callers wanting per-key alternatives and by the decoder.
     */
    fun candidates(key: String): List<String> = words[key].orEmpty().map { it.hanzi }

    /**
     * Splits [buffer] into known syllables by re-running the decoder's DP and reading
     * back the chosen syllable boundaries. Unmatched trailing letters are returned as a
     * final element. Kept for callers/tests that want the segmentation only.
     */
    fun segment(buffer: String): List<String> {
        if (buffer.isEmpty()) return emptyList()
        val path = decodeSyllablePath(buffer)
        val out = mutableListOf<String>()
        var i = 0
        for (end in path) {
            out.add(buffer.substring(i, end))
            i = end
        }
        if (i < buffer.length) out.add(buffer.substring(i))
        return out
    }

    /**
     * Sentence-level decode of [buffer]. Returns the best full-sentence string; any
     * trailing letters that cannot extend a valid syllable path are appended verbatim so
     * the user still sees their in-progress input. Returns "" only for an empty buffer.
     */
    fun decode(buffer: String): String = decodeCandidates(buffer, limit = 1).firstOrNull() ?: ""

    /**
     * Whole-buffer candidates for [buffer], best first and de-duplicated:
     *  0. the optimal DP decode of the whole buffer (P1);
     *  - alternative leading-word interpretations (steering);
     *  - 首字母簡拼 (initials) matches when the buffer reads as pure initials (P2);
     *  - prefix-prediction completions while a partial word is still being typed (P3).
     */
    fun decodeCandidates(
        buffer: String,
        limit: Int = MAX_ALTERNATIVES,
    ): List<String> {
        if (buffer.isEmpty()) return emptyList()

        val matchedLen = longestSyllablePathLen(buffer)
        val tail = buffer.substring(matchedLen)
        val out = LinkedHashSet<String>()
        val initials = if (buffer.length >= 2) initialsIndex[buffer].orEmpty() else emptyList()

        // 首字母簡拼: when the buffer does NOT fully decode as pinyin (a latin tail remains)
        // but matches an initials word, that pure-initials intent leads; a fully-decoded
        // buffer keeps its sentence as candidate 0 and offers initials afterwards.
        if (tail.isNotEmpty()) initials.forEach { out.add(it.hanzi) }

        if (matchedLen > 0) {
            val head = buffer.substring(0, matchedLen)
            val best = viterbi(head)
            out.add(best.text + tail)
            addLeadingAlternatives(head, tail, out, limit)
        }

        if (tail.isEmpty()) initials.forEach { out.add(it.hanzi) }

        // Prefix prediction: complete a partial trailing word so the user sees likely words.
        addPrefixPredictions(buffer, out, limit)

        if (out.isEmpty()) out.add(buffer)
        return out.toList().take(limit)
    }

    private fun addLeadingAlternatives(
        head: String,
        tail: String,
        out: LinkedHashSet<String>,
        limit: Int,
    ) {
        val path = decodeSyllablePath(head)
        val spans = 1..minOf(MAX_WORD_SYLLABLES, path.size)
        for (span in spans) {
            if (out.size >= limit) return
            val keyEnd = path[span - 1]
            val entries = words[head.substring(0, keyEnd)].orEmpty()
            if (entries.isEmpty()) continue
            val rest = if (keyEnd < head.length) viterbi(head.substring(keyEnd)).text else ""
            entries.map { it.hanzi + rest + tail }.take(limit).forEach { out.add(it) }
        }
    }

    private fun addPrefixPredictions(
        buffer: String,
        out: LinkedHashSet<String>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        val matchedLen = longestSyllablePathLen(buffer)
        // Predict the trailing partial word: complete the not-yet-finished pinyin fragment.
        val head = if (matchedLen > 0) viterbi(buffer.substring(0, matchedLen)).text else ""
        val fragment = buffer.substring(matchedLen)
        val target = if (fragment.isNotEmpty()) fragment else buffer
        val prefixOf = if (fragment.isNotEmpty()) head else ""
        for (entry in prefixMatches(target, limit)) {
            out.add(prefixOf + entry.hanzi)
            if (out.size >= limit) break
        }
    }

    /** Word entries whose pinyin key starts with [prefix], ranked by frequency. */
    private fun prefixMatches(
        prefix: String,
        limit: Int,
    ): List<Entry> {
        if (prefix.isEmpty()) return emptyList()
        return words.asSequence()
            .filter { (key, _) -> key.length > prefix.length && key.startsWith(prefix) }
            .map { (_, entries) -> entries.first() }
            .sortedByDescending { it.freq }
            .take(limit)
            .toList()
    }

    /** Result of the DP: the decoded text plus its total log-probability score. */
    private data class Decoded(val text: String, val score: Double)

    /**
     * Core DP / Viterbi over the raw latin [head] (assumed fully syllable-coverable up to
     * its length). At each position it tries every valid syllable prefix of length 1..6
     * and, on top, every known multi-syllable WORD key (up to 4 syllables) as a single
     * higher-scoring transition. Falls back to the single best Hanzi per syllable so any
     * all-valid-syllable buffer fully decodes.
     */
    private fun viterbi(head: String): Decoded = Dp(head).run()

    /**
     * Mutable DP state for one [viterbi] run, bundled so the relaxation helpers need no
     * long array-passing parameter lists.
     */
    private inner class Dp(private val head: String) {
        private val n = head.length
        private val score = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        private val text = arrayOfNulls<String>(n + 1)
        private val back = IntArray(n + 1) { -1 }

        fun run(): Decoded {
            score[0] = 0.0
            text[0] = ""
            for (i in 0 until n) {
                if (score[i] == Double.NEGATIVE_INFINITY) continue
                fromPosition(i)
            }
            if (score[n] == Double.NEGATIVE_INFINITY) return Decoded(head, Double.NEGATIVE_INFINITY)
            return Decoded(reconstruct(), score[n])
        }

        /** Try every first syllable starting at [i]; each also seeds multi-syllable words. */
        private fun fromPosition(i: Int) {
            val maxSyl = minOf(n, i + MAX_SYLLABLE_LEN)
            var end = i + 1
            while (end <= maxSyl) {
                if (isSyllable(head.substring(i, end))) {
                    relax(i, end, isWord = false)
                    extendWords(i, end, sylCount = 1)
                }
                end++
            }
        }

        /**
         * From first syllable [start,firstEnd), branch over EVERY way to append further
         * syllables and relax each span the dictionary knows as a multi-syllable word.
         * Branching (not greedy) is essential so bei|jing is tried as well as bei|jin|g.
         */
        private fun extendWords(
            start: Int,
            firstEnd: Int,
            sylCount: Int,
        ) {
            if (sylCount >= MAX_WORD_SYLLABLES || firstEnd >= n) return
            val maxNext = minOf(n, firstEnd + MAX_SYLLABLE_LEN)
            var next = firstEnd + 1
            while (next <= maxNext) {
                if (isSyllable(head.substring(firstEnd, next))) {
                    relax(start, next, isWord = true)
                    extendWords(start, next, sylCount + 1)
                }
                next++
            }
        }

        private fun relax(
            i: Int,
            j: Int,
            isWord: Boolean,
        ) {
            val entry = words[head.substring(i, j)]?.firstOrNull() ?: return
            // Multi-syllable words get a bonus so genuine phrases beat char-by-char paths.
            val bonus = if (isWord) WORD_BONUS else 0.0
            val s = score[i] + (ln(entry.freq.toDouble()) - logTotal) + bonus
            if (s > score[j]) {
                score[j] = s
                text[j] = entry.hanzi
                back[j] = i
            }
        }

        private fun reconstruct(): String {
            val parts = ArrayDeque<String>()
            var i = n
            while (i > 0) {
                parts.addFirst(text[i].orEmpty())
                i = back[i]
            }
            return parts.joinToString("")
        }
    }

    /** Greedy left-to-right walk that returns the syllable boundary offsets of [head]. */
    private fun decodeSyllablePath(head: String): List<Int> {
        // Reconstruct boundaries the DP would pick: longest valid syllable at each step,
        // matching the buffer prefix that is fully coverable.
        val matchedLen = longestSyllablePathLen(head)
        val path = ArrayList<Int>()
        var i = 0
        while (i < matchedLen) {
            var end = minOf(matchedLen, i + MAX_SYLLABLE_LEN)
            var chosen = -1
            while (end > i) {
                // Pick the longest syllable that still leaves the remainder fully tileable.
                if (isSyllable(head.substring(i, end)) &&
                    (end == matchedLen || reachability(head, end, matchedLen)[matchedLen])
                ) {
                    chosen = end
                    break
                }
                end--
            }
            if (chosen < 0) break
            path.add(chosen)
            i = chosen
        }
        return path
    }

    /** Length of the longest buffer prefix that can be fully tiled by valid syllables. */
    private fun longestSyllablePathLen(buffer: String): Int {
        val reach = reachability(buffer, 0, buffer.length)
        return reach.indexOfLast { it }.coerceAtLeast(0)
    }

    /**
     * Marks which offsets in [from,end] are reachable from [from] by tiling valid
     * syllables left to right. Shared by [coverable] and [longestSyllablePathLen].
     */
    private fun reachability(
        text: String,
        from: Int,
        end: Int,
    ): BooleanArray {
        val reach = BooleanArray(end + 1)
        reach[from] = true
        for (i in from until end) {
            if (!reach[i]) continue
            val maxEnd = minOf(end, i + MAX_SYLLABLE_LEN)
            for (j in i + 1..maxEnd) {
                if (isSyllable(text.substring(i, j))) reach[j] = true
            }
        }
        return reach
    }

    private fun buildInitialsIndex(): Map<String, List<Entry>> {
        val index = HashMap<String, MutableList<Entry>>()
        for ((key, entries) in words) {
            val initials = initialsOf(key) ?: continue
            index.getOrPut(initials) { mutableListOf() }.add(entries.first())
        }
        index.values.forEach { it.sortByDescending { e -> e.freq } }
        return index
    }

    /**
     * 首字母簡拼 string for a word [key] (e.g. "zhongguo" -> "zg"), or null when the key is
     * not a genuine multi-syllable word fully tiled by valid syllables. zh/ch/sh collapse
     * to z/c/s because [initialOf] takes the first letter.
     */
    private fun initialsOf(key: String): String? {
        val path = decodeSyllablePath(key)
        if (path.size < 2 || path.last() != key.length) return null
        // The leading letter of each syllable is its 簡拼 initial (zh/ch/sh collapse to z/c/s).
        val sb = StringBuilder(path.size)
        var i = 0
        for (end in path) {
            sb.append(key[i])
            i = end
        }
        return sb.toString().takeIf { it.length >= 2 }
    }

    companion object {
        private const val MAX_SYLLABLE_LEN = 6 // longest pinyin syllables: zhuang, chuang...
        private const val MAX_WORD_SYLLABLES = 4 // dictionary caps words at 4 syllables
        private const val MAX_ALTERNATIVES = 8
        private const val WORD_BONUS = 2.0 // log-prob nudge favouring real multi-syllable words

        /**
         * Builds a dictionary from the raw asset texts. Pure string parsing, no JSON
         * dependency, so it runs unmodified in plain-JVM unit tests. [extraWordsTexts]
         * are merged on top of the base list (overriding a reading's freq with the max).
         */
        fun fromAssets(
            syllablesText: String,
            wordsText: String,
            vararg extraWordsTexts: String,
        ): PinyinDictionary {
            val syllables = syllablesText.trim().split(' ').filter { it.isNotEmpty() }.toHashSet()
            val words = HashMap<String, MutableList<Entry>>()
            sequenceOf(wordsText, *extraWordsTexts)
                .flatMap { it.lineSequence() }
                .forEach { line -> mergeLine(words, line) }
            words.values.forEach { it.sortByDescending { e -> e.freq } }
            return PinyinDictionary(syllables, words)
        }

        private fun mergeLine(
            words: HashMap<String, MutableList<Entry>>,
            line: String,
        ) {
            val parts = line.split('\t')
            val freq = parts.getOrNull(2)?.trim()?.toLongOrNull() ?: return
            if (parts.size < 3 || parts[1].isEmpty()) return
            val list = words.getOrPut(parts[0]) { mutableListOf() }
            val idx = list.indexOfFirst { it.hanzi == parts[1] }
            if (idx < 0) {
                list.add(Entry(parts[1], freq))
            } else if (freq > list[idx].freq) {
                list[idx] = Entry(parts[1], freq)
            }
        }
    }
}
