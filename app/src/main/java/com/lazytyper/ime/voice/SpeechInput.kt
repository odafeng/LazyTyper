package com.lazytyper.ime.voice

import android.content.Context
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Drives Android's on-device [SpeechRecognizer] for the IME. Free (no cloud), recognises
 * Traditional Chinese ("zh-TW", falling back to the device default if that model is
 * absent). All recogniser callbacks arrive on the main thread, so this controller is
 * main-thread-confined and is owned by [com.lazytyper.ime.LazyTyperService].
 *
 * Continuous "keep dictating" mode: after each FINAL result we restart recognition until
 * the user taps stop, so the user can talk in several sentences without re-tapping. Errors
 * (no-match, busy, etc.) are surfaced via [onState] and recovered from gracefully — a
 * no-match in continuous mode just restarts rather than ending the session.
 *
 * @param onPartial live partial transcript for the listening UI.
 * @param onFinal a final utterance ready to commit (caller decides raw vs AI-polished).
 * @param onState coarse listening on/off plus a short status string for the panel.
 */
class SpeechInput(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onState: (listening: Boolean, status: String) -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null

    // True between start() and stop(); drives the continuous restart-after-final loop.
    private var active = false

    /** Whether on-device speech recognition exists at all on this device. */
    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    /** Begin (or resume) continuous listening. Safe to call when already active. */
    fun start() {
        if (active) return
        if (!isAvailable()) {
            onState(false, STATUS_UNAVAILABLE)
            return
        }
        active = true
        startSession()
    }

    /** Stop listening and tear down the current session. Safe to call when idle. */
    fun stop() {
        active = false
        destroyRecognizer()
        onState(false, STATUS_IDLE)
    }

    /** Release everything; call from the service's onDestroy / onFinishInput. */
    fun release() {
        active = false
        destroyRecognizer()
    }

    private fun startSession() {
        destroyRecognizer()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(listener)
        recognizer = sr
        runCatching { sr.startListening(buildIntent()) }
            .onFailure {
                active = false
                destroyRecognizer()
                onState(false, STATUS_ERROR)
            }
    }

    private fun destroyRecognizer() {
        recognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
    }

    private fun buildIntent() =
        android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            // Prefer Traditional Chinese; the system falls back to the default if the
            // zh-TW model is not installed on the device.
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, LOCALE_ZH_TW)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LOCALE_ZH_TW)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Don't force offline: many devices have no offline zh-TW model, which makes
            // recognition fail outright. Let the system pick the best available recogniser.
        }

    // Restart for the next utterance while the user is still dictating.
    private fun restartIfActive() {
        if (active) startSession()
    }

    private val listener =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onState(true, STATUS_LISTENING)

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                firstResult(partialResults)?.takeIf { it.isNotEmpty() }?.let(onPartial)
            }

            override fun onResults(results: Bundle?) {
                firstResult(results)?.takeIf { it.isNotEmpty() }?.let(onFinal)
                restartIfActive()
            }

            override fun onError(error: Int) {
                // In continuous mode a no-match / timeout just means "no speech this turn";
                // keep the session alive by restarting. Hard errors stop the session.
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    -> restartIfActive()
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        if (active) startSession() else Unit
                    }
                    else -> {
                        if (active) {
                            active = false
                            destroyRecognizer()
                            onState(false, STATUS_ERROR)
                        }
                    }
                }
            }

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }

    private fun firstResult(bundle: Bundle?): String? =
        bundle
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()

    private companion object {
        val LOCALE_ZH_TW: String = Locale.TRADITIONAL_CHINESE.toLanguageTag()
        const val STATUS_LISTENING = "聆聽中…"
        const val STATUS_IDLE = "點擊麥克風開始說話"
        const val STATUS_ERROR = "語音辨識發生錯誤，請再試一次"
        const val STATUS_UNAVAILABLE = "此裝置不支援語音辨識"
    }
}
