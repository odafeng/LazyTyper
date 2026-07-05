package com.lazytyper.ime.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceRefineSwapTest {
    @Test
    fun `swaps when cursor still sits right after the committed raw text`() {
        assertTrue(VoiceRefineSwap.shouldSwap("今天天氣真好", "今天天氣真好", "今天天氣真好！"))
    }

    @Test
    fun `swaps when the field had earlier text before dictation`() {
        // getTextBeforeCursor(committed.length) returns only the tail, which equals the committed text.
        assertTrue(VoiceRefineSwap.shouldSwap("氣真好", "氣真好", "氣真好喔"))
    }

    @Test
    fun `keeps raw when refined equals committed`() {
        assertFalse(VoiceRefineSwap.shouldSwap("今天天氣真好", "今天天氣真好", "今天天氣真好"))
    }

    @Test
    fun `keeps raw when the user typed after the commit`() {
        // The tail before the cursor no longer matches the committed transcript.
        assertFalse(VoiceRefineSwap.shouldSwap("氣真好啊", "天氣真好", "天氣真好！"))
    }

    @Test
    fun `keeps raw when the user deleted part of the commit`() {
        assertFalse(VoiceRefineSwap.shouldSwap("今天天氣真", "今天天氣真好", "今天天氣真好！"))
    }

    @Test
    fun `keeps raw when the input connection is gone`() {
        assertFalse(VoiceRefineSwap.shouldSwap(null, "天氣真好", "天氣真好！"))
    }

    @Test
    fun `keeps raw when refined is blank`() {
        assertFalse(VoiceRefineSwap.shouldSwap("天氣真好", "天氣真好", " "))
    }

    @Test
    fun `never swaps an empty commit`() {
        assertFalse(VoiceRefineSwap.shouldSwap("", "", "嗨"))
    }
}
