package com.lazytyper.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandTest {
    @Test
    fun `recognises editing commands`() {
        assertEquals(VoiceCommand.DeleteLastSentence, VoiceCommand.parse("刪掉最後一句"))
        assertEquals(VoiceCommand.DeleteChar, VoiceCommand.parse("刪掉一個字"))
        assertEquals(VoiceCommand.Newline, VoiceCommand.parse("換行"))
        assertEquals(VoiceCommand.ClearAll, VoiceCommand.parse("全部刪掉"))
    }

    @Test
    fun `recognises spoken punctuation`() {
        assertEquals(VoiceCommand.InsertText("。"), VoiceCommand.parse("句號"))
        assertEquals(VoiceCommand.InsertText("，"), VoiceCommand.parse("逗號"))
        assertEquals(VoiceCommand.InsertText("？"), VoiceCommand.parse("問號"))
    }

    @Test
    fun `tolerates trailing punctuation and polite prefixes`() {
        assertEquals(VoiceCommand.Newline, VoiceCommand.parse("換行。"))
        assertEquals(VoiceCommand.DeleteLastSentence, VoiceCommand.parse("幫我刪掉最後一句"))
        assertEquals(VoiceCommand.ClearAll, VoiceCommand.parse("請全部刪掉"))
    }

    @Test
    fun `ordinary dictation is not a command`() {
        assertNull(VoiceCommand.parse("我想刪掉這個檔案"))
        assertNull(VoiceCommand.parse("今天天氣很好"))
        assertNull(VoiceCommand.parse("請問你叫什麼名字"))
    }

    @Test
    fun `last sentence delete count covers the trailing sentence`() {
        // Delete back to (and excluding) the previous boundary; the trailing 。 of the removed
        // sentence is included in the count.
        assertEquals("我想說點什麼。".length, VoiceCommand.lastSentenceDeleteCount("你好。我想說點什麼。"))
        assertEquals("我想說點什麼".length, VoiceCommand.lastSentenceDeleteCount("你好。我想說點什麼"))
        // No boundary at all: the whole buffer is one sentence.
        assertEquals("只有一句話".length, VoiceCommand.lastSentenceDeleteCount("只有一句話"))
        assertEquals(0, VoiceCommand.lastSentenceDeleteCount(""))
    }
}
