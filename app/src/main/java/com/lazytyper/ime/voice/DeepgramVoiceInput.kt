package com.lazytyper.ime.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.lazytyper.ime.config.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject

/**
 * Real-time streaming dictation via Deepgram. Audio is captured with [AudioRecord] as raw 16 kHz
 * mono PCM and streamed over a WebSocket straight to Deepgram (using a short-lived token minted by
 * the backend, so the Deepgram key never lives in the app).
 *
 * Capture starts the INSTANT the user taps — audio is buffered locally while the token fetch +
 * WebSocket handshake happen in parallel, then flushed in order once connected — so nothing said in
 * the first second or two is lost (that gap was the main source of perceived lag).
 *
 * Live transcript UX: [onPartial] fires continuously with the running transcript (finalized
 * segments + the current interim word) so the caller can show it as IME composing text — words
 * appear as the user speaks. When the user stops, Deepgram flushes and [onFinal] fires once with
 * the whole raw transcript (the caller finalizes it, then refines in the background).
 *
 * @param onFinal the whole raw transcript once the user stops — caller finalizes + refines it.
 * @param onPartial the running transcript on every update — caller shows it live (composing text).
 * @param onState coarse listening on/off plus a short status string.
 */
class DeepgramVoiceInput(
    private val context: Context,
    private val scope: CoroutineScope,
    private val config: AppConfig,
    private val onFinal: (String) -> Unit,
    private val onState: (listening: Boolean, status: String) -> Unit,
    private val onPartial: (String) -> Unit = {},
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val client = OkHttpClient()
    private var webSocket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var readThread: Thread? = null

    @Volatile private var running = false

    @Volatile private var stopping = false

    @Volatile private var connected = false
    private var finalEmitted = false

    // Audio captured before the socket is open, flushed in order on connect. Guarded by [sendLock].
    private val pending = ArrayDeque<ByteString>()
    private val sendLock = Any()

    // Accumulated finalized transcript segments, plus the current (not-yet-final) interim word.
    private val finalText = StringBuilder()

    @Volatile private var interim = ""

    fun isAvailable(): Boolean = config.isConfigured && hasMicPermission()

    /** Begin streaming. Capture starts immediately; the connection catches up. */
    fun start() {
        if (running) return
        val problem = preflight()
        if (problem != null) {
            onState(false, problem)
            return
        }
        running = true
        stopping = false
        connected = false
        finalEmitted = false
        finalText.setLength(0)
        interim = ""
        synchronized(sendLock) { pending.clear() }
        onState(true, STATUS_LISTENING)
        if (!startCapture()) {
            fail()
            return
        }
        playStartCue()
        scope.launch {
            val token = runCatching { fetchToken() }.getOrNull()
            if (token == null || !running) {
                fail()
                return@launch
            }
            connect(token)
        }
    }

    /** Stop streaming; Deepgram flushes the final transcript, then [onFinal] fires once. */
    fun stop() {
        if (!running) return
        running = false
        stopping = true
        stopAudio()
        // Send CloseStream and WAIT for Deepgram to flush its last segment (the tail audio still in
        // flight). emitFinalOnce fires from the close handlers once that finalized transcript lands —
        // emitting early instead would truncate whatever the user said just before stopping/pausing.
        runCatching { webSocket?.send(JSONObject().put("type", "CloseStream").toString()) }
        onState(false, STATUS_TRANSCRIBING)
    }

    /** Release everything; call from the service's onDestroy / onFinishInput. */
    fun release() {
        running = false
        stopping = false
        stopAudio()
        runCatching { webSocket?.cancel() }
        webSocket = null
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /** Returns a status string if dictation can't start (mic / backend), else null. */
    private fun preflight(): String? =
        when {
            !hasMicPermission() -> STATUS_NO_MIC
            !config.isConfigured -> STATUS_NO_BACKEND
            else -> null
        }

    // Short start-of-recording beep, but ONLY when the ringer is in normal (sound) mode — silent
    // and vibrate modes stay quiet, matching the phone's setting.
    private fun playStartCue() {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_SYSTEM, CUE_VOLUME)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, CUE_MS)
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { tone.release() } }, CUE_MS + 80L)
        }
    }

    // --- audio capture ---------------------------------------------------------------------

    @Suppress("MissingPermission") // guarded by hasMicPermission() before start.
    private fun startCapture(): Boolean {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        val bufSize = maxOf(minBuf, CHUNK_BYTES * 2)
        val record =
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, CHANNEL, ENCODING, bufSize)
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { record.release() }
            return false
        }
        audioRecord = record
        record.startRecording()
        readThread =
            Thread {
                val buffer = ByteArray(CHUNK_BYTES)
                while (running) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) sendOrBuffer(buffer.toByteString(0, read))
                }
            }.also { it.start() }
        return true
    }

    // Send live once connected; otherwise buffer (bounded) so early speech isn't lost. The lock
    // keeps buffered audio ahead of live audio so Deepgram receives one in-order PCM stream.
    private fun sendOrBuffer(chunk: ByteString) {
        synchronized(sendLock) {
            val ws = webSocket
            if (connected && ws != null) {
                ws.send(chunk)
            } else {
                if (pending.size >= MAX_PENDING_CHUNKS) pending.removeFirst()
                pending.addLast(chunk)
            }
        }
    }

    private fun flushPending() {
        synchronized(sendLock) {
            connected = true
            val ws = webSocket
            while (pending.isNotEmpty()) ws?.send(pending.removeFirst())
        }
    }

    private fun stopAudio() {
        readThread = null
        audioRecord?.let { rec ->
            runCatching { if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop() }
            runCatching { rec.release() }
        }
        audioRecord = null
    }

    // --- connection ------------------------------------------------------------------------

    private suspend fun fetchToken(): String? =
        withContext(Dispatchers.IO) {
            val request =
                Request.Builder()
                    .url(config.backendUrl.trimEnd('/') + "/api/dg-token")
                    .header("Authorization", "Bearer ${config.appToken}")
                    .post(ByteArray(0).toRequestBody(null))
                    .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                JSONObject(response.body?.string().orEmpty()).optString("access_token").ifEmpty { null }
            }
        }

    private fun connect(token: String) {
        val request =
            Request.Builder()
                .url(DEEPGRAM_WS_URL)
                .header("Authorization", "Bearer $token")
                .build()
        webSocket = client.newWebSocket(request, listener)
    }

    private fun fail() {
        running = false
        stopAudio()
        runCatching { webSocket?.cancel() }
        webSocket = null
        onState(false, STATUS_ERROR)
    }

    /** The running transcript shown live: finalized segments plus the current interim word. */
    private fun running(): String {
        val sb = StringBuilder(finalText)
        if (interim.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(interim)
        }
        return stripCjkSpaces(sb.toString())
    }

    // Deepgram's zh model (and our segment joins) sprinkle spaces between Chinese words; Chinese
    // shouldn't have them. Drop a space only when BOTH neighbours are CJK, so 中英混打 ("說 hello")
    // and English word spacing are left intact.
    private fun stripCjkSpaces(text: String): String = CJK_SPACE.replace(text, "")

    private fun emitFinalOnce() {
        if (finalEmitted) return
        finalEmitted = true
        val text = stripCjkSpaces(finalText.toString().trim())
        // InputConnection work happens on the caller's main thread; hop there from the WS thread.
        if (text.isNotEmpty()) mainHandler.post { onFinal(text) }
        onState(false, STATUS_IDLE)
    }

    // --- websocket events ------------------------------------------------------------------

    private val listener =
        object : WebSocketListener() {
            override fun onOpen(
                webSocket: WebSocket,
                response: Response,
            ) {
                if (running || stopping) flushPending() else runCatching { webSocket.cancel() }
            }

            override fun onMessage(
                webSocket: WebSocket,
                text: String,
            ) {
                val (transcript, isFinal) = parseTranscript(text) ?: return
                if (transcript.isEmpty()) return
                if (isFinal) {
                    if (finalText.isNotEmpty()) finalText.append(' ')
                    finalText.append(transcript)
                    interim = ""
                } else {
                    interim = transcript
                }
                val running = running()
                mainHandler.post { onPartial(running) }
            }

            override fun onClosing(
                webSocket: WebSocket,
                code: Int,
                reason: String,
            ) {
                if (stopping) emitFinalOnce()
                runCatching { webSocket.close(NORMAL_CLOSE, null) }
            }

            override fun onClosed(
                webSocket: WebSocket,
                code: Int,
                reason: String,
            ) {
                if (stopping) emitFinalOnce()
            }

            override fun onFailure(
                webSocket: WebSocket,
                t: Throwable,
                response: Response?,
            ) {
                Log.w(TAG, "deepgram ws failure", t)
                if (stopping) emitFinalOnce() else fail()
            }
        }

    private fun parseTranscript(text: String): Pair<String, Boolean>? =
        runCatching {
            val json = JSONObject(text)
            if (json.optString("type") != "Results") return null
            val alt =
                json.getJSONObject("channel").getJSONArray("alternatives").optJSONObject(0)
                    ?: return null
            alt.optString("transcript") to json.optBoolean("is_final")
        }.getOrNull()

    private companion object {
        const val TAG = "DeepgramVoiceInput"

        // A run of spaces/tabs flanked by CJK characters on both sides — removed for Chinese.
        val CJK_SPACE = Regex("(?<=[\\u3400-\\u9fff\\uf900-\\ufaff])[ \\t]+(?=[\\u3400-\\u9fff\\uf900-\\ufaff])")
        const val SAMPLE_RATE = 16_000
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val CHUNK_BYTES = 4096
        const val MAX_PENDING_CHUNKS = 100 // ~12 s of audio cap while the socket connects
        const val NORMAL_CLOSE = 1000
        const val CUE_VOLUME = 70 // start-beep loudness (0-100)
        const val CUE_MS = 120
        const val DEEPGRAM_WS_URL =
            "wss://api.deepgram.com/v1/listen?model=nova-3&language=zh-TW" +
                "&encoding=linear16&sample_rate=16000&channels=1&interim_results=true&punctuate=true"

        // Empty while listening — the pulsing red mic is the only cue (no live transcript shown).
        const val STATUS_LISTENING = ""
        const val STATUS_TRANSCRIBING = "AI 整理中…"
        const val STATUS_IDLE = "點擊麥克風開始說話"
        const val STATUS_ERROR = "語音連線發生錯誤，請再試一次"
        const val STATUS_NO_MIC = "請先到 LazyTyper App 設定頁授權麥克風權限"
        const val STATUS_NO_BACKEND = "請先在 App 設定頁填好 AI 後端"
    }
}
