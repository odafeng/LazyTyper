package com.lazytyper.ime.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Typed failures the IME can surface to the user without leaking stack traces.
 */
sealed class RefineError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Backend URL / token not filled in yet — point the user at settings. */
    object NotConfigured : RefineError("AI 後端尚未設定")

    /** The on-device GenAI feature is not supported / available on this device. */
    class DeviceUnsupported(cause: Throwable? = null) : RefineError("此裝置無法使用 AI 整理", cause)

    /** Backend reached but returned a non-2xx status. */
    class BadResponse(val code: Int) : RefineError("AI 後端錯誤 ($code)")

    /** Network / IO / parse failure. */
    class Network(message: String, cause: Throwable? = null) : RefineError(message, cause)
}

/**
 * Real [TextRefiner]: POSTs `{"text": raw}` to `<backendUrl>/api/refine` with an
 * `Authorization: Bearer <token>` header and returns the backend's refined `text`.
 *
 * No Anthropic key lives here — [backendUrl] + [token] come from the user's settings
 * (see [com.lazytyper.ime.config.AppConfig]). The Anthropic call happens server-side.
 *
 * Construct via [from] so a blank/incomplete config yields a refiner that throws
 * [RefineError.NotConfigured] up front. The network call runs on [Dispatchers.IO].
 */
class HttpTextRefiner(
    private val backendUrl: String,
    private val token: String,
    private val client: OkHttpClient = defaultClient(),
) : TextRefiner {
    override suspend fun refine(raw: String): String {
        if (backendUrl.isEmpty() || token.isEmpty()) throw RefineError.NotConfigured
        if (raw.isEmpty()) return raw

        val url = backendUrl.trimEnd('/') + "/api/refine"
        val payload = JSONObject().put("text", raw).toString()
        val request =
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(JSON))
                .build()

        return withContext(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw RefineError.BadResponse(response.code)
                    parseRefined(body)
                }
            } catch (e: RefineError) {
                throw e
            } catch (e: IOException) {
                throw RefineError.Network(e.message ?: "網路錯誤", e)
            }
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        /** Extracts the `text` field from a `{"text":"..."}` response body. */
        fun parseRefined(body: String): String =
            try {
                JSONObject(body).getString("text")
            } catch (e: org.json.JSONException) {
                throw RefineError.Network("回應格式錯誤: ${e.message}", e)
            }

        fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
    }
}
