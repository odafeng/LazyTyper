package com.lazytyper.ime.engine

/**
 * Abstraction over the Bopomofo conversion engine so the keyboard UI is decoupled
 * from libchewing. [ChewingEngine] is the real implementation; [StubEngine] is the
 * fallback used until the native library is wired (see EngineFactory).
 *
 * The UI feeds ASCII keys (from the standard Bopomofo layout) into [pushKey] and
 * reads [composing] / [candidates] back to render. Committing happens by either
 * picking a candidate ([selectCandidate]) or pulling an auto-committed string.
 */
interface ImeEngine {
    /** Bopomofo symbols typed but not yet turned into a character (the pre-edit). */
    val composing: String

    /** Current candidate characters/phrases for the composing buffer. */
    val candidates: List<String>

    /** Feed one ASCII key from the standard Bopomofo layout (e.g. 's' for ㄋ). */
    fun pushKey(asciiKey: Char)

    /** Remove the last Bopomofo symbol from the pre-edit. */
    fun backspace()

    /**
     * Choose candidate [index]. Returns the text to commit into the target field
     * (empty if nothing is ready yet), and advances engine state.
     */
    fun selectCandidate(index: Int): String

    /** Drop all pre-edit/candidate state. */
    fun reset()
}
