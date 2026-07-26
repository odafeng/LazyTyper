package com.lazytyper.ime.engine

/**
 * Pure-Kotlin sentence-level Pinyin -> Hanzi engine (no NDK). It buffers the latin
 * letters typed on the QWERTY layout and, on every keystroke, decodes the *whole*
 * buffer into the best Traditional-Chinese sentence via [PinyinDictionary] (greedy
 * syllable segmentation + a Viterbi word decoder over word-unigram frequencies).
 *
 * Candidate index 0 is always the best full-sentence conversion of the entire buffer;
 * the remaining candidates are alternative leading-word interpretations so the user
 * can still steer the result. Selecting candidate 0 (or pressing space, which the UI
 * maps to index 0) commits the whole sentence and clears the buffer.
 */
class PinyinEngine(
    private val dict: PinyinDictionary,
    // Called when the user commits a candidate so an on-device learner can adapt future ranking:
    // (word just before this one, the committed word, a learning weight that grows the further
    // down the bar the user had to reach — i.e. the more wrong the engine's top guess was).
    private val onWordCommitted: (prev: String, word: String, rankWeight: Int) -> Unit = { _, _, _ -> },
    // Bulk learning from already-written Hanzi (a dictated sentence / imported history), as a list of
    // sentences of words; and a reload hook so an external import takes effect without a restart.
    private val onBulkLearn: (List<List<String>>) -> Unit = {},
    private val onReloadLearning: () -> Unit = {},
) : ImeEngine {
    private val buffer = StringBuilder()

    // The previous committed word, fed back as bigram context so ranking follows what the user
    // just typed. Reset on [reset] so context never leaks across text fields.
    private var lastCommitted = ""

    override val composing: String
        get() = buffer.toString()

    override val candidates: List<String>
        get() {
            if (buffer.isEmpty()) return emptyList()
            val raw = buffer.toString()
            return if (SEPARATOR in raw) separatedCandidates(raw) else wholeCandidates(raw)
        }

    /**
     * Whole-buffer candidates: decode with 'v' read as the ü-substitute after l/n/j/q/x (lv→綠,
     * nv→女), but ALSO keep the literal raw text (lv, tv…) reachable so a real "lv" can be committed.
     */
    private fun wholeCandidates(raw: String): List<String> {
        val normalized = normalizeUmlaut(raw)
        val decoded = dict.decodeCandidates(normalized, prevContext = contextKey(lastCommitted))
        return if (normalized != raw) (decoded + raw).distinct() else decoded
    }

    /**
     * Buffer carrying explicit syllable boundaries (from [pushSeparator]): lock every segment but the
     * last to its best whole decode, then offer the LAST segment's full candidate list, each prefixed
     * with the locked text. The user's separator becomes a hard split (xi'an → 西安) while the last
     * syllable can still be steered from the bar (西按, 西岸…); selecting picks the prefixed string.
     */
    private fun separatedCandidates(raw: String): List<String> {
        val segments = raw.split(SEPARATOR).filter { it.isNotEmpty() }
        if (segments.isEmpty()) return emptyList()
        val prefix = segments.dropLast(1).joinToString("") { dict.decode(normalizeUmlaut(it)) }
        return wholeCandidates(segments.last()).map { prefix + it }.distinct()
    }

    override fun pushKey(asciiKey: Char) {
        // Buffer keeps exactly what was typed (including 'v'); the ü reading is applied at decode time.
        if (asciiKey in 'a'..'z') buffer.append(asciiKey)
    }

    override fun pushSeparator() {
        // A hard syllable boundary, only between real syllables — never leading or doubled.
        if (buffer.isNotEmpty() && buffer.last() != SEPARATOR) buffer.append(SEPARATOR)
    }

    /** 'v' → 'u' only when it directly follows an ü-taking initial (l/n/j/q/x); elsewhere left literal. */
    private fun normalizeUmlaut(raw: String): String {
        if ('v' !in raw) return raw
        return buildString(raw.length) {
            for (i in raw.indices) {
                val c = raw[i]
                append(if (c == 'v' && i > 0 && raw[i - 1] in U_INITIALS) 'u' else c)
            }
        }
    }

    override fun backspace() {
        if (buffer.isNotEmpty()) {
            buffer.deleteCharAt(buffer.length - 1)
        }
    }

    override fun selectCandidate(index: Int): String {
        if (buffer.isEmpty()) return ""
        val chosen = candidates.getOrNull(index) ?: return ""
        buffer.setLength(0)
        // The deeper the picked candidate, the more the engine mis-ranked it -> learn it harder.
        val rankWeight = (1 + index).coerceAtMost(MAX_RANK_WEIGHT)
        onWordCommitted(contextKey(lastCommitted), chosen, rankWeight)
        lastCommitted = chosen
        return chosen
    }

    override fun reset() {
        buffer.setLength(0)
        lastCommitted = ""
    }

    override fun englishCandidates(buffer: String): List<String> = dict.englishCandidates(buffer)

    override fun learnText(text: String) {
        val sentences = dict.segmentHanziSentences(text)
        if (sentences.isNotEmpty()) onBulkLearn(sentences)
    }

    override fun reloadLearning() = onReloadLearning()

    /** Use the last commit as context only when it is a short Hanzi word, never a dictated sentence. */
    private fun contextKey(s: String): String {
        val isShortHanzi = s.length in 1..MAX_CONTEXT_LEN && s.none { it in 'a'..'z' || it in 'A'..'Z' }
        return if (isShortHanzi) s else ""
    }

    private companion object {
        const val SEPARATOR = '\'' // explicit syllable boundary inserted by 空格 in pinyin mode

        // Initials whose ü is commonly typed as 'v' (Sogou habit): l/n/j/q/x. Only here does 'v'→'u'.
        val U_INITIALS = setOf('l', 'n', 'j', 'q', 'x')
        const val MAX_RANK_WEIGHT = 6 // cap the wrong-guess learning boost so one pick can't dominate
        const val MAX_CONTEXT_LEN = 4 // only short committed words seed bigram context
    }
}
