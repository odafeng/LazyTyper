package com.lazytyper.ime.engine

/**
 * Abstraction over the Pinyin conversion engine so the keyboard UI is decoupled
 * from libchewing. [ChewingEngine] is the real implementation; [StubEngine] is the
 * fallback used until the native library is wired (see EngineFactory).
 *
 * The UI feeds latin letters (from the QWERTY layout) into [pushKey] and reads
 * [composing] / [candidates] back to render. Committing happens by either picking a
 * candidate ([selectCandidate]) or pulling an auto-committed string.
 */
interface ImeEngine {
    /** Letters typed but not yet turned into a character (the pinyin pre-edit). */
    val composing: String

    /** Current candidate characters/phrases for the composing buffer. */
    val candidates: List<String>

    /** Feed one latin letter from the QWERTY layout (e.g. 'n' for the start of "ni"). */
    fun pushKey(asciiKey: Char)

    /** Remove the last letter from the pre-edit. */
    fun backspace()

    /**
     * Choose candidate [index]. Returns the text to commit into the target field
     * (empty if nothing is ready yet), and advances engine state.
     */
    fun selectCandidate(index: Int): String

    /** Drop all pre-edit/candidate state. */
    fun reset()
}
