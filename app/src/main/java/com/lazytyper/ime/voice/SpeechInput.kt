package com.lazytyper.ime.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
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

    // Restarts are POSTED (never run inline inside a recogniser callback) so the previous
    // session is fully torn down before a new one starts — tearing down mid-callback is what
    // caused the CANCELLED / GRPC churn. This handler also lets us cancel a pending restart.
    private val handler = Handler(Looper.getMainLooper())

    // Consecutive transient errors with no successful result in between. A flaky network
    // recogniser (GRPC_ERROR / CANCELLED) is retried up to [MAX_RETRIES] before we give up,
    // so a single hiccup no longer kills the whole session and leaves the user with no text.
    private var consecutiveErrors = 0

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
        consecutiveErrors = 0
        startSession()
    }

    /** Stop listening and tear down the current session. Safe to call when idle. */
    fun stop() {
        active = false
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        onState(false, STATUS_IDLE)
    }

    /** Release everything; call from the service's onDestroy / onFinishInput. */
    fun release() {
        active = false
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
    }

    private fun startSession() {
        destroyRecognizer()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(listener)
        recognizer = sr
        runCatching { sr.startListening(buildIntent()) }
            .onFailure {
                Log.w(TAG, "startListening threw", it)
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

    // Restart for the next utterance while the user is still dictating. POSTED (not inline)
    // so the current recogniser finishes its callback and is torn down before the next one
    // starts; a small delay lets the audio resource be released to avoid RECOGNIZER_BUSY.
    private fun restartIfActive() {
        if (!active) return
        handler.postDelayed({ if (active) startSession() }, RESTART_DELAY_MS)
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
                consecutiveErrors = 0
                restartIfActive()
            }

            override fun onError(error: Int) {
                Log.w(TAG, "onError: code=$error active=$active errors=$consecutiveErrors")
                if (!active) return
                // No-match / timeout just mean "no speech this turn" — restart without counting
                // it as a failure. Every other error (incl. the transient network / CANCELLED /
                // GRPC_ERROR seen on Samsung's online recogniser) is retried up to MAX_RETRIES so
                // one hiccup no longer aborts the session and leaves the user with no text.
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    -> restartIfActive()
                    else -> {
                        consecutiveErrors++
                        if (consecutiveErrors <= MAX_RETRIES) {
                            restartIfActive()
                        } else {
                            active = false
                            handler.removeCallbacksAndMessages(null)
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
        const val TAG = "SpeechInput"
        const val RESTART_DELAY_MS = 300L
        const val MAX_RETRIES = 3
        val LOCALE_ZH_TW: String = Locale.TRADITIONAL_CHINESE.toLanguageTag()
        const val STATUS_LISTENING = "聆聽中…"
        const val STATUS_IDLE = "點擊麥克風開始說話"
        const val STATUS_ERROR = "語音辨識發生錯誤，請再試一次"
        const val STATUS_UNAVAILABLE = "此裝置不支援語音辨識"
    }
}
