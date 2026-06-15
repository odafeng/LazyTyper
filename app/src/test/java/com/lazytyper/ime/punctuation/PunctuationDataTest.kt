package com.lazytyper.ime.punctuation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PunctuationDataTest {
    @Test
    fun `full toggle selects full-width set`() {
        assertEquals(PunctuationData.full, PunctuationData.glyphsFor(PunctuationWidth.FULL))
    }

    @Test
    fun `half toggle selects half-width set`() {
        assertEquals(PunctuationData.half, PunctuationData.glyphsFor(PunctuationWidth.HALF))
    }

    @Test
    fun `full set contains full-width marks`() {
        assertTrue(PunctuationData.full.contains("，"))
        assertTrue(PunctuationData.full.contains("。"))
        assertTrue(PunctuationData.full.contains("「"))
    }

    @Test
    fun `half set contains ascii marks only`() {
        assertTrue(PunctuationData.half.contains(","))
        assertTrue(PunctuationData.half.contains("."))
        assertFalse(PunctuationData.half.contains("，"))
    }

    @Test
    fun `glyphs are unique within each set`() {
        assertEquals(PunctuationData.full.size, PunctuationData.full.toSet().size)
        assertEquals(PunctuationData.half.size, PunctuationData.half.toSet().size)
    }
}
