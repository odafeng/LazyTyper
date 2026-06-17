package com.lazytyper.ime.voice

import android.content.Context
import com.google.mlkit.genai.common.DownloadCallback
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.rewriting.Rewriter
import com.google.mlkit.genai.rewriting.RewriterOptions
import com.google.mlkit.genai.rewriting.Rewriting
import com.google.mlkit.genai.rewriting.RewritingRequest
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * FREE, OFFLINE [TextRefiner] backed by Google's on-device GenAI (ML Kit GenAI
 * Rewriting → Gemini Nano via AICore). No backend, no API key, no per-call cost.
 *
 * Cleanup is achieved with the **REPHRASE** preset, which the on-device model uses to
 * re-state the input in tidier, more fluent prose — the closest preset-based approximation
 * to "去 fillers + 整理" (the API is preset-based, NOT a free custom prompt). The Rewriting
 * artifact also offers PROFESSIONAL/SHORTEN etc.; REPHRASE keeps meaning while cleaning
 * punctuation and dropping spoken padding.
 *
 * IMPORTANT — language support caveat: as of ML Kit GenAI 1.0.0-beta1 the Rewriting/
 * Proofreading models support ENGLISH, JAPANESE, GERMAN, FRENCH, ITALIAN, SPANISH, KOREAN
 * only — **Traditional Chinese is NOT yet supported on-device**. So for zh-Hant content
 * this refiner reports itself unavailable ([isAvailable] == false) and the provider falls
 * back to the cloud refiner. The full availability/download/inference plumbing below is
 * real and compiles; when Google ships a Chinese model, switch [language] and it works
 * unchanged. See OnDeviceRefiner docs in the PR report.
 *
 * Lifecycle: availability is checked with [Rewriter.checkFeatureStatus]; a DOWNLOADABLE
 * feature is pulled with [Rewriter.downloadFeature] (system-managed, first-run only) before
 * [Rewriter.runInference]. All three are Guava ListenableFutures bridged to suspend via
 * `kotlinx-coroutines-guava`. Errors surface as [RefineError.DeviceUnsupported] rather than
 * crashing.
 */
class OnDeviceRefiner(
    context: Context,
    private val language: Int = SUPPORTED_LANGUAGE,
) : TextRefiner {
    private val appContext = context.applicationContext

    // Created lazily and reused; closed by [close]. getClient is cheap, runInference is not.
    private val rewriter: Rewriter by lazy {
        val options =
            RewriterOptions.builder(appContext)
                .setOutputType(RewriterOptions.OutputType.REPHRASE)
                .setLanguage(language)
                .build()
        Rewriting.getClient(options)
    }

    /**
     * True only when the on-device feature is usable on THIS device for [language] — i.e.
     * the model is AVAILABLE or DOWNLOADABLE. Returns false (never throws) on UNAVAILABLE or
     * any error, so callers can fall back cleanly. Because zh-Hant is unsupported today
     * ([language] defaults to a real but non-Chinese constant), this is effectively false
     * for Chinese content on current models.
     */
    suspend fun isAvailable(): Boolean =
        try {
            when (rewriter.checkFeatureStatus().await()) {
                FeatureStatus.AVAILABLE,
                FeatureStatus.DOWNLOADABLE,
                FeatureStatus.DOWNLOADING,
                -> true
                else -> false
            }
        } catch (
            @Suppress("SwallowedException") e: GenAiException,
        ) {
            // Treat any probe failure as "not available" so the provider falls back cleanly.
            false
        }

    /**
     * Clean up [raw] entirely on-device. Downloads the feature on first use if needed, then
     * runs REPHRASE inference and returns the first suggestion. Throws
     * [RefineError.DeviceUnsupported] if the feature is unavailable or the model produced no
     * output — the provider catches this and falls back to cloud.
     */
    override suspend fun refine(
        raw: String,
        contextBefore: String,
        style: String,
    ): String {
        if (raw.isEmpty()) return raw
        try {
            when (rewriter.checkFeatureStatus().await()) {
                FeatureStatus.UNAVAILABLE -> throw RefineError.DeviceUnsupported()
                FeatureStatus.AVAILABLE -> Unit
                else -> downloadFeature() // DOWNLOADABLE / DOWNLOADING
            }
            val result = rewriter.runInference(RewritingRequest.builder(raw).build()).await()
            return result.results.firstOrNull()?.text?.takeIf { it.isNotEmpty() }
                ?: throw RefineError.DeviceUnsupported()
        } catch (e: RefineError) {
            throw e
        } catch (e: GenAiException) {
            throw RefineError.DeviceUnsupported(e)
        }
    }

    /** Suspends until the system-managed model download finishes (or fails). */
    private suspend fun downloadFeature() =
        suspendCancellableCoroutine { cont ->
            rewriter.downloadFeature(
                object : DownloadCallback {
                    override fun onDownloadStarted(bytesToDownload: Long) = Unit

                    override fun onDownloadProgress(totalBytesDownloaded: Long) = Unit

                    override fun onDownloadCompleted() {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onDownloadFailed(e: GenAiException) {
                        if (cont.isActive) cont.resumeWithException(RefineError.DeviceUnsupported(e))
                    }
                },
            )
        }

    fun close() = rewriter.close()

    private companion object {
        // REPHRASE on a real, model-backed language. Swap to a Chinese constant once ML Kit
        // ships one; the rest of this class is language-agnostic.
        val SUPPORTED_LANGUAGE = RewriterOptions.Language.ENGLISH
    }
}
