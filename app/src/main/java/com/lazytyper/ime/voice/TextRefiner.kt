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
    /**
     * Clean [raw]. [contextBefore] is the text already in the field just before the cursor (may be
     * empty); a refiner MAY use it to match tone/register and avoid repeating a salutation, but must
     * still only return the cleaned [raw] — never echo the context.
     */
    suspend fun refine(
        raw: String,
        contextBefore: String = "",
    ): String
}

/**
 * Safe placeholder: returns the input unchanged, so wiring can be exercised without a
 * network call.
 */
object NoOpTextRefiner : TextRefiner {
    override suspend fun refine(
        raw: String,
        contextBefore: String,
    ): String = raw
}
