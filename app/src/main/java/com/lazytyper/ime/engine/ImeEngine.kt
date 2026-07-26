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

    /**
     * Insert an explicit syllable boundary into the pre-edit (the pinyin ' ' separator), so the
     * engine treats it as a hard split when decoding (xi'an → 西安, not 西按/現…). No-op for engines
     * that decode without an explicit boundary.
     */
    fun pushSeparator() {}

    /** Remove the last letter from the pre-edit. */
    fun backspace()

    /**
     * Choose candidate [index]. Returns the text to commit into the target field
     * (empty if nothing is ready yet), and advances engine state.
     */
    fun selectCandidate(index: Int): String

    /** Drop all pre-edit/candidate state. */
    fun reset()

    /**
     * Word candidates for a directly-typed latin [buffer] in EN mode (completions + typo
     * corrections). Empty by default; the Pinyin engine overrides it from its English vocabulary.
     */
    fun englishCandidates(buffer: String): List<String> = emptyList()

    /**
     * Learn the user's own writing style from a block of already-written Hanzi [text] (a dictated
     * sentence, or imported chat history): segment it into words and fold them into the on-device
     * learning layer so future ranking favours the words and pairings this user actually writes.
     * No-op for engines without a learner.
     */
    fun learnText(text: String) {}

    /** Re-read the on-device learning store, so changes made elsewhere (e.g. a history import) take
     *  effect without restarting the keyboard process. No-op for engines without a learner. */
    fun reloadLearning() {}
}
