package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StubEngineTest {
    @Test
    fun `buffers typed pinyin letters into composing`() {
        val engine = StubEngine()
        "nihao".forEach { engine.pushKey(it) }
        assertEquals("nihao", engine.composing)
        assertEquals(listOf("nihao"), engine.candidates)
    }

    @Test
    fun `ignores non-letter keys`() {
        val engine = StubEngine()
        engine.pushKey('1')
        engine.pushKey('!')
        engine.pushKey('n')
        assertEquals("n", engine.composing)
    }

    @Test
    fun `backspace removes the last letter`() {
        val engine = StubEngine()
        "ni".forEach { engine.pushKey(it) }
        engine.backspace()
        assertEquals("n", engine.composing)
    }

    @Test
    fun `selecting a candidate commits and clears the buffer`() {
        val engine = StubEngine()
        "hao".forEach { engine.pushKey(it) }
        assertEquals("hao", engine.selectCandidate(0))
        assertEquals("", engine.composing)
        assertTrue(engine.candidates.isEmpty())
    }

    @Test
    fun `empty buffer yields no candidates`() {
        assertTrue(StubEngine().candidates.isEmpty())
    }
}
