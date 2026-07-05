package com.lazytyper.ime.voice

/**
 * Decides whether the AI-refined text may safely REPLACE the raw transcript that was committed
 * to the field while the cloud refine was in flight (Typeless-style commit-raw-then-polish).
 *
 * Safe means the text just before the cursor is still exactly the committed raw text — the user
 * hasn't typed, deleted, or moved the cursor since the commit. Anything else keeps the raw text:
 * polish must never destroy an edit the user already made on top of it.
 */
object VoiceRefineSwap {
    /**
     * @param textBeforeCursor `InputConnection.getTextBeforeCursor(committed.length, 0)` at swap
     *   time — the last `committed.length` chars before the cursor (null if the field is gone).
     * @param committed the raw (already-Traditional) transcript committed when ASR finished.
     * @param refined the cloud-cleaned replacement.
     */
    fun shouldSwap(
        textBeforeCursor: CharSequence?,
        committed: String,
        refined: String,
    ): Boolean =
        committed.isNotEmpty() &&
            refined.isNotBlank() &&
            refined != committed &&
            textBeforeCursor?.toString() == committed
}
