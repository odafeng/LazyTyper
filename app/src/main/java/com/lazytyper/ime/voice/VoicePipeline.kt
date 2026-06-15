package com.lazytyper.ime.voice

/**
 * Wires the voice seams into one call: capture audio, transcribe it, then refine the
 * transcript. Returns the text ready to commit, or an empty string when nothing was
 * recognised (the NoOp default).
 *
 * Constructed with NoOp parts so the whole path is safe + inert today; a later
 * cloud-voice agent swaps in real [AudioSource] / [VoiceTranscriber] / [TextRefiner].
 */
class VoicePipeline(
    private val audioSource: AudioSource = NoOpAudioSource,
    private val transcriber: VoiceTranscriber = NoOpVoiceTranscriber,
    private val refiner: TextRefiner = NoOpTextRefiner,
) {
    suspend fun listen(): String {
        val audio = audioSource.capture()
        val raw = transcriber.transcribe(audio)
        if (raw.isEmpty()) return ""
        return refiner.refine(raw)
    }
}
