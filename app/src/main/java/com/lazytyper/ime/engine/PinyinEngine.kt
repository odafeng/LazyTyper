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
            // 'v' is the ü-substitute ONLY right after an initial that takes ü (l/n/j/q/x): lv→綠,
            // nv→女, jv→居. Anywhere else it's a literal letter (a lone v, tv, v2…), so leave it alone.
            val prev = buffer.lastOrNull()
            val ch = if (asciiKey == 'v' && prev != null && prev in U_INITIALS) 'u' else asciiKey
            buffer.append(ch)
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

    private companion object {
        // Initials whose ü is commonly typed as 'v' (Sogou habit): l/n/j/q/x. Only here does 'v'→'u'.
        val U_INITIALS = setOf('l', 'n', 'j', 'q', 'x')
    }
}
