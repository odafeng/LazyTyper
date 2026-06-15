package com.lazytyper.ime.engine

/**
 * Pure-Kotlin Pinyin -> Hanzi engine (no NDK). It buffers the latin letters typed on
 * the QWERTY layout, segments them into syllables via [PinyinDictionary] (greedy
 * longest match), and offers frequency-ranked Hanzi candidates for the *leading*
 * syllable. Selecting a candidate commits that one Hanzi, consumes its letters, and
 * leaves any remaining letters in the pre-edit so the next syllable can be chosen.
 *
 * This is an MVP converter: per-syllable candidates, no phrase/context model. It
 * replaces [StubEngine] so typing produces real Hanzi instead of echoing latin.
 */
class PinyinEngine(private val dict: PinyinDictionary) : ImeEngine {
    private val buffer = StringBuilder()

    override val composing: String
        get() = buffer.toString()

    override val candidates: List<String>
        get() {
            if (buffer.isEmpty()) return emptyList()
            val leading = leadingSyllable()
            return if (leading.isNotEmpty()) dict.candidates(leading) else emptyList()
        }

    override fun pushKey(asciiKey: Char) {
        if (asciiKey in 'a'..'z') {
            buffer.append(asciiKey)
        }
    }

    override fun backspace() {
        if (buffer.isNotEmpty()) {
            buffer.deleteCharAt(buffer.length - 1)
        }
    }

    override fun selectCandidate(index: Int): String {
        val hanzi = candidates.getOrNull(index) ?: return ""
        val leading = leadingSyllable()
        if (leading.isNotEmpty()) {
            buffer.delete(0, leading.length)
        } else {
            buffer.setLength(0)
        }
        return hanzi
    }

    override fun reset() {
        buffer.setLength(0)
    }

    /** First segmented syllable of the current buffer, or "" if none matches the start. */
    private fun leadingSyllable(): String {
        val first = dict.segment(buffer.toString()).firstOrNull().orEmpty()
        return if (dict.isSyllable(first)) first else ""
    }
}
