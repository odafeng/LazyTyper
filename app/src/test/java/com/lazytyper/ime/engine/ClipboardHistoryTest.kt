package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipboardHistoryTest {
    @Test
    fun `newest clip moves to the front and de-duplicates`() {
        var items = listOf("b", "c")
        items = ClipboardHistory.merged(items, "a", 10)
        assertEquals(listOf("a", "b", "c"), items)
        // Re-copying an existing entry floats it back to the front without duplicating.
        items = ClipboardHistory.merged(items, "c", 10)
        assertEquals(listOf("c", "a", "b"), items)
    }

    @Test
    fun `history is capped at the limit`() {
        var items = emptyList<String>()
        for (i in 1..15) items = ClipboardHistory.merged(items, "clip$i", 10)
        assertEquals(10, items.size)
        assertEquals("clip15", items.first())
        assertEquals("clip6", items.last())
    }
}
