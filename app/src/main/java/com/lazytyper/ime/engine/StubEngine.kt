package com.lazytyper.ime.engine

/**
 * Conversion-less fallback engine. It echoes the typed latin pinyin letters so the full
 * keyboard pipeline (tap -> pre-edit -> commit) is verifiable before libchewing is
 * built. Selecting the (only) candidate commits the raw pinyin string.
 *
 * This is NOT a real IME engine — there is no Pinyin -> Hanzi conversion here.
 * [ChewingEngine] replaces it once the native submodule is in place.
 */
class StubEngine : ImeEngine {
    private val buffer = StringBuilder()

    override val composing: String
        get() = buffer.toString()

    override val candidates: List<String>
        get() = if (buffer.isEmpty()) emptyList() else listOf(buffer.toString())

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
        val text = candidates.getOrNull(index) ?: return ""
        reset()
        return text
    }

    override fun reset() {
        buffer.setLength(0)
    }
}
