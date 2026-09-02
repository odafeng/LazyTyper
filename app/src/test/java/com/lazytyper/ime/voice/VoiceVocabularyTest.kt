package com.lazytyper.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceVocabularyTest {
    @Test
    fun `takes the word column of the user's custom words`() {
        val custom =
            """
            hsf	黃士峯
            sf	士峯
            gr	高榮
            """.trimIndent()
        assertEquals(listOf("黃士峯", "士峯", "高榮"), VoiceVocabulary.from(custom))
    }

    @Test
    fun `tolerates spaces as the separator and drops keyless or blank lines`() {
        val custom = "hsf 黃士峯\n\nbroken\n   \ngr\t高榮"
        assertEquals(listOf("黃士峯", "高榮"), VoiceVocabulary.from(custom))
    }

    @Test
    fun `de-duplicates repeated words across different keys`() {
        assertEquals(listOf("黃士峯"), VoiceVocabulary.from("hsf\t黃士峯\nhuang\t黃士峯"))
    }

    @Test
    fun `empty custom words yields an empty list`() {
        assertEquals(emptyList<String>(), VoiceVocabulary.from(""))
    }
}
