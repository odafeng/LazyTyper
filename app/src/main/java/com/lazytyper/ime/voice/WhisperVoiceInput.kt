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
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Cloud-Whisper dictation: records the user's speech with [MediaRecorder] (AAC/m4a, 16 kHz),
 * then on stop uploads it to the user's backend `/api/voice`, which runs Groq Whisper and
 * returns the raw multilingual transcript. Unlike streaming recognition this is
 * record-then-transcribe (no live partial), so the status goes 錄音中… → 辨識中… → committed text.
 *
 * The Groq/Anthropic keys never touch the app — only the backend URL + bearer token from
 * [AppConfig]. All callbacks fire on the main thread (the upload hops to IO and back).
 *
 * @param sharedClient the IME-wide OkHttp client, so the upload reuses the TCP+TLS connection
 *   that [warm] (and the refine warm-up) already established instead of paying a fresh
 *   handshake to the US-hosted backend right when the user is waiting for text.
 * @param onState coarse listening on/off plus a short status string for the panel.
 * @param onFinal finished raw transcript ready for the caller's refine/commit pipeline.
 */
class WhisperVoiceInput(
    private val context: Context,
    private val scope: CoroutineScope,
    private val config: AppConfig,
    sharedClient: OkHttpClient,
    private val onState: (listening: Boolean, status: String) -> Unit,
    private val onFinal: (String) -> Unit,
) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var recording = false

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

    /** Begin recording. Safe to call when already recording. */
    fun start() {
        if (recording) return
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
            val text =
                runCatching { transcribe(file) }
                    .onFailure { Log.w(TAG, "transcribe failed", it) }
                    .getOrNull()
            file.delete()
            // State BEFORE onFinal: onFinal's own status (e.g. "AI 整理中…") must not be
            // overwritten by the idle prompt while the refine is still running.
            onState(false, if (text == null) STATUS_ERROR else STATUS_IDLE)
            if (!text.isNullOrEmpty()) onFinal(text)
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

    private suspend fun transcribe(file: File): String =
        withContext(Dispatchers.IO) {
            val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            // transcribeOnly: get the raw multilingual transcript back; the app's own refine pass
            // (with the user's style profile + cursor context) then cleans it.
            val payload =
                JSONObject().put("audio", b64).put("mime", "audio/mp4").put("transcribeOnly", true).toString()
            val request =
                Request.Builder()
                    .url(config.backendUrl.trimEnd('/') + "/api/voice")
                    .header("Authorization", "Bearer ${config.appToken}")
                    .post(payload.toRequestBody(JSON))
                    .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException("voice ${response.code}")
                JSONObject(body).optString("text")
            }
        }

    private companion object {
        const val TAG = "WhisperVoiceInput"
        const val SAMPLE_RATE = 16_000
        const val BIT_RATE = 64_000
        const val READ_TIMEOUT_S = 60L
        const val CALL_TIMEOUT_S = 75L // whole-call cap so a stalled upload can't hang forever
        val JSON = "application/json; charset=utf-8".toMediaType()

        // No "recording" text — the pulsing red mic button is the cue (user preference).
        const val STATUS_RECORDING = ""
        const val STATUS_TRANSCRIBING = "AI 辨識整理中…"
        const val STATUS_IDLE = "點擊麥克風開始說話"
        const val STATUS_ERROR = "語音辨識發生錯誤，請再試一次"
        const val STATUS_NO_BACKEND = "請先在 App 設定頁填好 AI 後端"
    }
}
