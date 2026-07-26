package com.lazytyper.ime.handwriting

import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.flow.StateFlow

/** Readiness of the on-device handwriting model. */
enum class ModelState { DOWNLOADING, READY, UNAVAILABLE }

/**
 * On-device Traditional-Chinese handwriting recogniser. The interface keeps the panel free of any
 * concrete ML Kit wiring, so the recogniser can be swapped for a fake in tests.
 */
interface HandwritingRecognizer {
    /** Model readiness; the panel shows a hint while DOWNLOADING and disables recognition on UNAVAILABLE. */
    val state: StateFlow<ModelState>

    /** Resolve and download the model on first use (idempotent). Call when handwriting is first opened. */
    fun prepare() {}

    /** Recognise [ink] into at most [limit] candidate strings, best first (empty on empty ink/failure). */
    suspend fun recognize(
        ink: Ink,
        limit: Int = MAX_CANDIDATES,
    ): List<String>

    /** Release native resources. */
    fun close() {}

    companion object {
        const val MAX_CANDIDATES = 8
    }
}
