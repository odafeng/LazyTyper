package com.lazytyper.ime.learn

import com.lazytyper.ime.engine.PinyinDictionary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleProfileTest {
    private val dict =
        PinyinDictionary.fromAssets(
            loadAsset("pinyin_syllables.txt"),
            loadAsset("pinyin_words.txt"),
            loadAsset("pinyin_words_extra.txt"),
            unigramsText = loadAsset("pinyin_unigrams.txt"),
            bigramsText = loadAsset("pinyin_bigrams.txt"),
        )

    @Test
    fun `builds a profile capturing particles, common words, emoji and names`() {
        val text = "欸今天開會陳小明也會來啦😂\n".repeat(6)
        val profile = StyleProfile.build(text, dict)
        assertTrue("particle expected in:\n$profile", profile.contains("欸"))
        assertTrue("common word expected in:\n$profile", profile.contains("今天") || profile.contains("開會"))
        assertTrue("emoji expected in:\n$profile", profile.contains("😂"))
        assertTrue("name expected in:\n$profile", profile.contains("陳小明"))
    }

    @Test
    fun `a real dictionary word is not mistaken for a name`() {
        // 高 is a surname but 高興 is a common word; it must NOT be listed under names.
        val text = "今天好高興喔我們去吃飯啦真的很高興\n".repeat(6)
        val profile = StyleProfile.build(text, dict)
        val namesLine = profile.lineSequence().firstOrNull { it.contains("人名/專名") }.orEmpty()
        assertFalse("高興 should not be flagged as a name:\n$profile", namesLine.contains("高興"))
    }

    @Test
    fun `too little text yields no profile`() {
        assertTrue(StyleProfile.build("你好", dict).isEmpty())
        assertTrue(StyleProfile.build("", dict).isEmpty())
    }

    private fun loadAsset(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "$name test fixture missing"
        }.bufferedReader().use { it.readText() }
}
