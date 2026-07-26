package com.lazytyper.ime.handwriting

import org.junit.Assert.assertEquals
import org.junit.Test

class HandwritingCandidatesTest {
    @Test
    fun `trims whitespace and drops blank candidates`() {
        assertEquals(listOf("你", "好"), HandwritingCandidates.clean(listOf(" 你 ", "", "  ", "好"), 8))
    }

    @Test
    fun `de-duplicates keeping the best-ranked occurrence`() {
        assertEquals(listOf("好", "號"), HandwritingCandidates.clean(listOf("好", "號", "好"), 8))
    }

    @Test
    fun `caps the count to the limit`() {
        assertEquals(listOf("a", "b", "c"), HandwritingCandidates.clean(listOf("a", "b", "c", "d", "e"), 3))
    }

    @Test
    fun `a non-positive limit yields nothing`() {
        assertEquals(emptyList<String>(), HandwritingCandidates.clean(listOf("a", "b"), 0))
    }
}
