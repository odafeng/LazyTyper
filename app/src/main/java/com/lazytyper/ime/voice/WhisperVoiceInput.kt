package com.lazytyper.ime.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import android.util.Log
import com.lazytyper.ime.config.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Cloud-Whisper dictation: records the user's speech with [MediaRecorder] (AAC/m4a, 16 kHz),
 * then on stop uploads it to the user's backend `/api/voice`, which runs Groq Whisper AND the
 * Claude cleanup in ONE invocation (single Taiwan↔US round trip) and returns the finished text
 * plus the raw transcript. Unlike streaming recognition this is record-then-transcribe (no live
 * partial), so the status goes 錄音中… → 辨識整理中… → committed text, shown exactly once.
 *
 * The Groq/Anthropic keys never touch the app — only the backend URL + bearer token from
 * [AppConfig]. All callbacks fire on the main thread (the upload hops to IO and back).
 *
 * @param sharedClient the IME-wide OkHttp client, so the upload reuses the TCP+TLS connection
 *   that [warm] already established instead of paying a fresh handshake to the US-hosted
 *   backend right when the user is waiting for text.
 * @param onState coarse listening on/off plus a short status string for the panel.
 * @param onFinal the raw transcript (for spoken-command parsing) + the cleaned text to commit.
 */
class WhisperVoiceInput(
    private val context: Context,
    private val scope: CoroutineScope,
    private val config: AppConfig,
    sharedClient: OkHttpClient,
    private val onState: (listening: Boolean, status: String) -> Unit,
    private val onFinal: (raw: String, refined: String) -> Unit,
) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var recording = false

    // The cursor-context + style profile riding along the next upload; set by start().
    private var contextBefore = ""
    private var style = ""
    private var vocab: List<String> = emptyList()

    // Derived from the shared client (same connection pool) with longer limits: a multi-minute
    // dictation is a big upload, so the refine-sized timeouts would cut it off.
    private val client =
        sharedClient.newBuilder()
            .readTimeout(READ_TIMEOUT_S, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS)
            .build()

    init {
        // Sweep orphaned takes a prior crash (killed mid-recording) may have left in the cache; the
        // normal stop()/release() paths already delete their own file, so this only catches strays.
        runCatching {
            context.cacheDir.listFiles { f -> f.name.startsWith("voice_") && f.name.endsWith(".m4a") }
                ?.forEach { it.delete() }
        }
    }

    /** Whisper needs the backend configured (it does the transcription). */
    fun isAvailable(): Boolean = config.isConfigured

    /**
     * Fire-and-forget GET to `/api/voice` when dictation starts, so the (possibly cold)
     * serverless function AND the TLS connection are hot by the time the user stops talking
     * and the latency-sensitive audio upload begins. Failures are ignored.
     */
    fun warm() {
        if (!config.isConfigured) return
        val request =
            Request.Builder()
                .url(config.backendUrl.trimEnd('/') + "/api/voice")
                .get()
                .build()
        client.newCall(request).enqueue(
            object : Callback {
                override fun onFailure(
                    call: Call,
                    e: IOException,
                ) = Unit

                override fun onResponse(
                    call: Call,
                    response: Response,
                ) = response.close()
            },
        )
    }

    /**
     * Begin recording. Safe to call when already recording. [contextBefore] (text already in the
     * field before the cursor) and [style] (the user's style profile) are forwarded to the
     * backend's cleanup pass so tone matching and homophone choice personalise the result.
     */
    fun start(
        contextBefore: String = "",
        style: String = "",
        vocab: List<String> = emptyList(),
    ) {
        if (recording) return
        this.contextBefore = contextBefore
        this.style = style
        this.vocab = vocab
        if (!config.isConfigured) {
            onState(false, STATUS_NO_BACKEND)
            return
        }
        val file = File(context.cacheDir, "voice_${System.nanoTime()}.m4a")
        val rec = newRecorder()
        val ok =
            runCatching {
                rec.setAudioSource(MediaRecorder.AudioSource.MIC)
                rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                rec.setAudioSamplingRate(SAMPLE_RATE)
                rec.setAudioEncodingBitRate(BIT_RATE)
                rec.setOutputFile(file.absolutePath)
                rec.prepare()
                rec.start()
            }.isSuccess
        if (!ok) {
            runCatching { rec.release() }
            file.delete()
            onState(false, STATUS_ERROR)
            return
        }
        recorder = rec
        outputFile = file
        recording = true
        onState(true, STATUS_RECORDING)
    }

    /** Stop recording and kick off the upload + transcription. Safe to call when idle. */
    fun stop() {
        if (!recording) return
        recording = false
        val rec = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        // stop() throws if no audio was captured (e.g. instant tap) — treat as an empty take.
        val captured = runCatching { rec?.stop() }.isSuccess
        runCatching { rec?.release() }
        val hasAudio = file != null && file.exists() && file.length() > 0L
        if (!captured || !hasAudio) {
            file?.delete()
            onState(false, STATUS_IDLE)
            return
        }
        onState(false, STATUS_TRANSCRIBING)
        scope.launch {
            val result =
                runCatching { transcribe(file) }
                    .onFailure { Log.w(TAG, "transcribe failed", it) }
                    .getOrNull()
            file.delete()
            onState(false, if (result == null) STATUS_ERROR else STATUS_IDLE)
            if (result != null && result.raw.isNotEmpty()) onFinal(result.raw, result.text)
        }
    }

    /** Release everything; call from the service's onDestroy / onFinishInput. */
    fun release() {
        recording = false
        runCatching { recorder?.release() }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }

    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

    /** The backend's `/api/voice` answer: cleaned text to commit + the raw Whisper transcript. */
    data class VoiceResult(val text: String, val raw: String)

    private suspend fun transcribe(file: File): VoiceResult =
        withContext(Dispatchers.IO) {
            val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            val payload = buildPayload(b64, "audio/mp4", contextBefore, style, vocab)
            val request =
                Request.Builder()
                    .url(config.backendUrl.trimEnd('/') + "/api/voice")
                    .header("Authorization", "Bearer ${config.appToken}")
                    .post(payload.toRequestBody(JSON))
                    .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException("voice ${response.code}")
                parseResult(body)
            }
        }

    companion object {
        /** One-round-trip payload: audio + the personalisation the backend cleanup needs. */
        fun buildPayload(
            b64Audio: String,
            mime: String,
            contextBefore: String,
            style: String,
            vocab: List<String> = emptyList(),
        ): String =
            JSONObject()
                .put("audio", b64Audio)
                .put("mime", mime)
                .apply { if (contextBefore.isNotBlank()) put("context", contextBefore) }
                .apply { if (style.isNotBlank()) put("style", style) }
                // The user's own proper nouns: biases recognition, repairs homophones in the
                // cleanup step, and survives the Traditional-variant pass. See VoiceVocabulary.
                .apply { if (vocab.isNotEmpty()) put("vocab", JSONArray(vocab)) }
                .toString()

        /** Extracts the cleaned `text` + raw transcript; an old backend without `raw` falls back
         *  to `text` so spoken-command parsing still sees something sensible. */
        fun parseResult(body: String): VoiceResult {
            val json = JSONObject(body)
            val text = json.optString("text")
            return VoiceResult(text = text, raw = json.optString("raw").ifEmpty { text })
        }

        private const val TAG = "WhisperVoiceInput"
        private const val SAMPLE_RATE = 16_000
        private const val BIT_RATE = 64_000
        private const val READ_TIMEOUT_S = 60L
        private const val CALL_TIMEOUT_S = 75L // whole-call cap so a stalled upload can't hang forever
        private val JSON = "application/json; charset=utf-8".toMediaType()

        // No "recording" text — the pulsing red mic button is the cue (user preference).
        private const val STATUS_RECORDING = ""
        private const val STATUS_TRANSCRIBING = "AI 辨識整理中…"
        private const val STATUS_IDLE = "點擊麥克風開始說話"
        private const val STATUS_ERROR = "語音辨識發生錯誤，請再試一次"
        private const val STATUS_NO_BACKEND = "請先在 App 設定頁填好 AI 後端"
    }
}
