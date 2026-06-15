package com.lazytyper.ime.voice

/**
 * Microphone capture seam. A real implementation will record one utterance and return
 * the encoded bytes to feed [VoiceTranscriber].
 *
 * TODO(cloud-voice): back this with AudioRecord (RECORD_AUDIO permission already
 * declared). No actual streaming is built in this skeleton wave.
 */
interface AudioSource {
    suspend fun capture(): ByteArray
}

/**
 * Safe placeholder: captures nothing and returns an empty buffer.
 */
object NoOpAudioSource : AudioSource {
    override suspend fun capture(): ByteArray = ByteArray(0)
}
