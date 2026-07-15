package com.lazytyper.ime.learn

import org.junit.Assert.assertEquals
import org.junit.Test

class SeedLearningTest {
    @Test
    fun `seed lines fill an empty custom-words store`() {
        val merged = SeedLearning.mergeCustomWords("", "kx 高雄\nhsf 黃士峯")
        assertEquals("kx 高雄\nhsf 黃士峯", merged)
    }

    @Test
    fun `user-defined keys win over seed entries`() {
        val merged = SeedLearning.mergeCustomWords("kx 高鐵", "kx 高雄\nsmq 三民區")
        assertEquals("kx 高鐵\nsmq 三民區", merged)
    }

    @Test
    fun `re-importing the same seed adds nothing`() {
        val once = SeedLearning.mergeCustomWords("", "kx 高雄\nsmq 三民區")
        assertEquals(once, SeedLearning.mergeCustomWords(once, "kx 高雄\nsmq 三民區"))
    }

    @Test
    fun `malformed and duplicate seed lines are skipped`() {
        val merged = SeedLearning.mergeCustomWords("", "只有詞沒有鍵?\nkx 高雄\nKX 高雄市\n\n   ")
        // Key matching is case-insensitive, so the duplicate KX line is dropped too.
        assertEquals("kx 高雄", merged)
    }
}
