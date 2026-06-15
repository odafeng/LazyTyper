package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinEngineTest {
    private fun newEngine(): PinyinEngine = PinyinEngine(PinyinDictionary.fromJson(loadDictJson()))

    @Test
    fun `typing offers Hanzi candidates for the leading syllable`() {
        val engine = newEngine()
        "ni".forEach { engine.pushKey(it) }
        assertEquals("ni", engine.composing)
        assertEquals("你", engine.candidates.first())
    }

    @Test
    fun `multi-syllable buffer shows candidates for the first syllable only`() {
        val engine = newEngine()
        "nihao".forEach { engine.pushKey(it) }
        // leading syllable is "ni"
        assertEquals("你", engine.candidates.first())
    }

    @Test
    fun `selecting a candidate commits its Hanzi and consumes the leading syllable`() {
        val engine = newEngine()
        "nihao".forEach { engine.pushKey(it) }
        val first = engine.selectCandidate(0)
        assertEquals("你", first)
        assertEquals("hao", engine.composing)
        val second = engine.selectCandidate(0)
        assertEquals("好", second)
        assertEquals("", engine.composing)
        assertTrue(engine.candidates.isEmpty())
    }

    @Test
    fun `backspace edits the latin buffer`() {
        val engine = newEngine()
        "hao".forEach { engine.pushKey(it) }
        engine.backspace()
        assertEquals("ha", engine.composing)
    }

    @Test
    fun `reset clears all state`() {
        val engine = newEngine()
        "zhongguo".forEach { engine.pushKey(it) }
        engine.reset()
        assertEquals("", engine.composing)
        assertTrue(engine.candidates.isEmpty())
    }

    @Test
    fun `selecting out-of-range index commits nothing`() {
        val engine = newEngine()
        "guo".forEach { engine.pushKey(it) }
        assertEquals("", engine.selectCandidate(999))
        assertEquals("guo", engine.composing)
    }

    private fun loadDictJson(): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("pinyin_dict.json")) {
            "pinyin_dict.json test fixture missing"
        }.bufferedReader().use { it.readText() }
}
