package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinEngineTest {
    private fun newEngine(): PinyinEngine =
        PinyinEngine(
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                loadAsset("pinyin_words_extra.txt"),
            ),
        )

    private fun type(
        engine: PinyinEngine,
        text: String,
    ) = text.forEach { engine.pushKey(it) }

    @Test
    fun `top candidate is the full-sentence conversion of the whole buffer`() {
        val engine = newEngine()
        type(engine, "nihao")
        assertEquals("nihao", engine.composing)
        assertEquals("你好", engine.candidates.first())
    }

    @Test
    fun `decodes a long multi-word pinyin sentence`() {
        val engine = newEngine()
        type(engine, "jintiantianqihenhao")
        assertEquals("今天天氣很好", engine.candidates.first())
    }

    @Test
    fun `P1 decodes a tricky whole-buffer sentence with no raw-latin leakage`() {
        val engine = newEngine()
        type(engine, "zhesheikandedao")
        val top = engine.candidates.first()
        assertEquals("這誰看得到", top)
        assertFalse("raw latin leaked: $top", top.any { it in 'a'..'z' })
    }

    @Test
    fun `P1 converts the regression example set`() {
        assertEquals("你好", decodeTop("nihao"))
        assertEquals("中國", decodeTop("zhongguo"))
        assertEquals("今天天氣很好", decodeTop("jintiantianqihenhao"))
        assertEquals("我們是中國人", decodeTop("womenshizhongguoren"))
        assertEquals("喜歡", decodeTop("xihuan"))
        assertEquals("北京", decodeTop("beijing"))
    }

    @Test
    fun `P2 pure-initials abbreviated pinyin resolves to the word`() {
        assertTrue(candidatesOf("zg").contains("中國"))
        assertTrue(candidatesOf("bj").contains("北京"))
        assertTrue(candidatesOf("nh").contains("你好"))
        assertTrue(candidatesOf("wm").contains("我們"))
        assertTrue(candidatesOf("zgr").contains("中國人"))
    }

    private fun decodeTop(text: String): String {
        val engine = newEngine()
        type(engine, text)
        return engine.candidates.first()
    }

    private fun candidatesOf(text: String): List<String> {
        val engine = newEngine()
        type(engine, text)
        return engine.candidates
    }

    @Test
    fun `composes words from single characters when no phrase exists`() {
        val engine = newEngine()
        type(engine, "woaini")
        assertEquals("我愛你", engine.candidates.first())
    }

    @Test
    fun `selecting candidate zero commits the whole sentence and clears the buffer`() {
        val engine = newEngine()
        type(engine, "nihao")
        val committed = engine.selectCandidate(0)
        assertEquals("你好", committed)
        assertEquals("", engine.composing)
        assertTrue(engine.candidates.isEmpty())
    }

    @Test
    fun `backspace edits the latin buffer`() {
        val engine = newEngine()
        type(engine, "hao")
        engine.backspace()
        assertEquals("ha", engine.composing)
    }

    @Test
    fun `reset clears all state`() {
        val engine = newEngine()
        type(engine, "zhongguo")
        engine.reset()
        assertEquals("", engine.composing)
        assertTrue(engine.candidates.isEmpty())
    }

    @Test
    fun `selecting out-of-range index commits nothing and keeps the buffer`() {
        val engine = newEngine()
        type(engine, "guo")
        assertEquals("", engine.selectCandidate(999))
        assertEquals("guo", engine.composing)
    }

    private fun loadAsset(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "$name test fixture missing"
        }.bufferedReader().use { it.readText() }
}
