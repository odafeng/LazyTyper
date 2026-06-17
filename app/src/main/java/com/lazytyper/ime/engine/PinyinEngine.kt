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
    // Called with each committed candidate so an on-device learner can adapt future ranking.
    private val onWordCommitted: (String) -> Unit = {},
) : ImeEngine {
    private val buffer = StringBuilder()

    override val composing: String
        get() = buffer.toString()

    override val candidates: List<String>
        get() = if (buffer.isEmpty()) emptyList() else dict.decodeCandidates(buffer.toString())

    override fun pushKey(asciiKey: Char) {
        if (asciiKey in 'a'..'z') {
            // 'v' is never a real pinyin letter — accept it as the common ü-substitute (Sogou habit):
            // lv→綠, nv→女, lve→略, jv→居… The dictionary keys ü as 'u', so normalise at the input edge.
            buffer.append(if (asciiKey == 'v') 'u' else asciiKey)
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
        onWordCommitted(chosen)
        return chosen
    }

    override fun reset() {
        buffer.setLength(0)
    }
}
