package com.lazytyper.ime.emoji

import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiRecentsTest {
    @Test
    fun `add prepends a new emoji`() {
        assertEquals(listOf("😀"), EmojiRecents.add(emptyList(), "😀"))
        assertEquals(listOf("🐶", "😀"), EmojiRecents.add(listOf("😀"), "🐶"))
    }

    @Test
    fun `add dedups by moving an existing emoji to the front`() {
        val result = EmojiRecents.add(listOf("😀", "🐶", "🍎"), "🐶")
        assertEquals(listOf("🐶", "😀", "🍎"), result)
    }

    @Test
    fun `add caps the list at MAX entries`() {
        val full = (1..EmojiRecents.MAX).map { it.toString() }
        val result = EmojiRecents.add(full, "new")
        assertEquals(EmojiRecents.MAX, result.size)
        assertEquals("new", result.first())
        assertEquals((EmojiRecents.MAX - 1).toString(), result.last())
    }

    @Test
    fun `add drops the oldest entry when at capacity`() {
        val full = (1..EmojiRecents.MAX).map { it.toString() }
        val result = EmojiRecents.add(full, "new")
        assertEquals(EmojiRecents.MAX, result.size)
        // "1" was the front (most recent); the oldest "MAX" should be dropped.
        assertEquals(false, result.contains(EmojiRecents.MAX.toString()))
    }
}
