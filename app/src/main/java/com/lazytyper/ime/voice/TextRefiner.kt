package com.lazytyper.ime.voice

/**
 * Post-ASR cleanup seam (e.g. Claude). Fixes punctuation/filler/style on the raw
 * transcript before it is committed.
 *
 * TODO(cloud-voice): the real implementation will call the Anthropic Messages API.
 * The endpoint URL + API key belong in BuildConfig (see app/build.gradle.kts
 * buildConfigField) so no secret is hard-coded here.
 */
interface TextRefiner {
    suspend fun refine(raw: String): String
}

/**
 * Safe placeholder: returns the input unchanged, so wiring can be exercised without a
 * network call.
 */
object NoOpTextRefiner : TextRefiner {
    override suspend fun refine(raw: String): String = raw
}
