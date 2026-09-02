package com.lazytyper.ime.voice

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WhisperVoiceInputTest {
    @Test
    fun `payload carries audio plus context and style for the one-trip cleanup`() {
        val json =
            JSONObject(
                WhisperVoiceInput.buildPayload(
                    b64Audio = "QUJD",
                    mime = "audio/mp4",
                    contextBefore = "嗨嗨，",
                    style = "常用詞:好喔",
                ),
            )
        assertEquals("QUJD", json.getString("audio"))
        assertEquals("audio/mp4", json.getString("mime"))
        assertEquals("嗨嗨，", json.getString("context"))
        assertEquals("常用詞:好喔", json.getString("style"))
        assertFalse(json.has("transcribeOnly"))
        assertFalse(json.has("vocab"))
    }

    @Test
    fun `payload carries the user's proper nouns when there are any`() {
        val json =
            JSONObject(
                WhisperVoiceInput.buildPayload(
                    b64Audio = "QUJD",
                    mime = "audio/mp4",
                    contextBefore = "",
                    style = "",
                    vocab = listOf("黃士峯", "高榮"),
                ),
            )
        val vocab = json.getJSONArray("vocab")
        assertEquals(2, vocab.length())
        assertEquals("黃士峯", vocab.getString(0))
        assertEquals("高榮", vocab.getString(1))
    }

    @Test
    fun `blank context and style are omitted from the payload`() {
        val json = JSONObject(WhisperVoiceInput.buildPayload("QUJD", "audio/mp4", "", " "))
        assertFalse(json.has("context"))
        assertFalse(json.has("style"))
    }

    @Test
    fun `parses cleaned text and raw transcript`() {
        val result = WhisperVoiceInput.parseResult("""{"text":"今天天氣真好！","raw":"今天 天气 真好"}""")
        assertEquals("今天天氣真好！", result.text)
        assertEquals("今天 天气 真好", result.raw)
    }

    @Test
    fun `old backend without raw falls back to text for command parsing`() {
        val result = WhisperVoiceInput.parseResult("""{"text":"換行"}""")
        assertEquals("換行", result.text)
        assertEquals("換行", result.raw)
    }
}
