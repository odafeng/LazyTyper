package com.lazytyper.ime.engine

import com.lazytyper.ime.keymap.BopomofoKeymap

/**
 * Conversion-less fallback engine. It echoes the typed Bopomofo symbols so the full
 * keyboard pipeline (tap -> pre-edit -> commit) is verifiable before libchewing is
 * built. Selecting the (only) candidate commits the raw Bopomofo string.
 *
 * This is NOT a real IME engine — there is no Bopomofo -> Hanzi conversion here.
 * [ChewingEngine] replaces it once the native submodule is in place.
 */
class StubEngine : ImeEngine {
    private val buffer = StringBuilder()

    override val composing: String
        get() = buffer.toString()

    override val candidates: List<String>
        get() = if (buffer.isEmpty()) emptyList() else listOf(buffer.toString())

    override fun pushKey(asciiKey: Char) {
        val symbol = BopomofoKeymap.symbolByAscii[asciiKey] ?: return
        buffer.append(symbol)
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
