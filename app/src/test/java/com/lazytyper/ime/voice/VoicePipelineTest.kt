package com.lazytyper.ime.voice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class VoicePipelineTest {
    @Test
    fun `noop pipeline yields empty text so commit stays inert`() =
        runBlocking {
            assertEquals("", VoicePipeline().listen())
        }

    @Test
    fun `transcript flows through transcribe then refine`() =
        runBlocking {
            val pipeline =
                VoicePipeline(
                    audioSource =
                        object : AudioSource {
                            override suspend fun capture() = ByteArray(1)
                        },
                    transcriber =
                        object : VoiceTranscriber {
                            override suspend fun transcribe(audio: ByteArray) = "hello world"
                        },
                    refiner =
                        object : TextRefiner {
                            override suspend fun refine(
                                raw: String,
                                contextBefore: String,
                                style: String,
                            ) = raw.uppercase()
                        },
                )
            assertEquals("HELLO WORLD", pipeline.listen())
        }

    @Test
    fun `empty transcript skips refine and returns empty`() =
        runBlocking {
            var refined = false
            val pipeline =
                VoicePipeline(
                    audioSource =
                        object : AudioSource {
                            override suspend fun capture() = ByteArray(1)
                        },
                    transcriber =
                        object : VoiceTranscriber {
                            override suspend fun transcribe(audio: ByteArray) = ""
                        },
                    refiner =
                        object : TextRefiner {
                            override suspend fun refine(
                                raw: String,
                                contextBefore: String,
                                style: String,
                            ): String {
                                refined = true
                                return raw
                            }
                        },
                )
            assertEquals("", pipeline.listen())
            assertEquals(false, refined)
        }
}
