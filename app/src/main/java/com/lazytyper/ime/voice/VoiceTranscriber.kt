package com.lazytyper.ime.voice

/**
 * Automatic-speech-recognition seam (e.g. Whisper). Turns captured PCM/encoded audio
 * into raw transcript text.
 *
 * TODO(cloud-voice): the real implementation will POST [audio] to a cloud ASR endpoint.
 * The endpoint URL + API key belong in BuildConfig (see app/build.gradle.kts
 * buildConfigField) so no secret is hard-coded here.
 */
interface VoiceTranscriber {
    suspend fun transcribe(audio: ByteArray): String
}

/**
 * Safe placeholder: performs no recognition and returns an empty string, so the commit
 * path stays inert until a real provider is wired in.
 */
object NoOpVoiceTranscriber : VoiceTranscriber {
    override suspend fun transcribe(audio: ByteArray): String = ""
}
