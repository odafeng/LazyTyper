package com.lazytyper.ime.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiKeywordsTest {
    @Test
    fun `maps a known emotion word to its emoji, best first`() {
        assertEquals("😄", EmojiKeywords.emojisFor("開心").first())
        assertTrue(EmojiKeywords.emojisFor("生日").contains("🎂"))
        assertEquals(listOf("☕"), EmojiKeywords.emojisFor("咖啡"))
    }

    @Test
    fun `unknown or empty word yields no suggestion`() {
        assertTrue(EmojiKeywords.emojisFor("隨便一個沒對應的詞").isEmpty())
        assertTrue(EmojiKeywords.emojisFor("").isEmpty())
    }

    @Test
    fun `matching is exact, not substring`() {
        // 開 alone must NOT inherit 開心's emoji — only the full word triggers a suggestion.
        assertTrue(EmojiKeywords.emojisFor("開").isEmpty())
    }
}
