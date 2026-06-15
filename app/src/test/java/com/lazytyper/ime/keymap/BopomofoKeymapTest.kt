package com.lazytyper.ime.keymap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BopomofoKeymapTest {
    @Test
    fun `covers all 37 phonetic symbols plus 4 tone marks`() {
        // 21 initials + 3 medials + 13 finals = 37 phonetic symbols, plus ˊ ˇ ˋ ˙.
        assertEquals(41, BopomofoKeymap.keys.size)
    }

    @Test
    fun `ascii keys are unique so no symbol collides on the standard layout`() {
        val asciiKeys = BopomofoKeymap.keys.map { it.asciiKey }
        assertEquals(asciiKeys.size, asciiKeys.toSet().size)
    }

    @Test
    fun `symbols are unique`() {
        val symbols = BopomofoKeymap.keys.map { it.symbol }
        assertEquals(symbols.size, symbols.toSet().size)
    }

    @Test
    fun `standard layout maps known symbols to expected keys`() {
        assertEquals('1', BopomofoKeymap.asciiBySymbol["ㄅ"])
        assertEquals('s', BopomofoKeymap.asciiBySymbol["ㄋ"])
        assertEquals('u', BopomofoKeymap.asciiBySymbol["ㄧ"])
        assertEquals('6', BopomofoKeymap.asciiBySymbol["ˊ"])
    }

    @Test
    fun `reverse lookup round-trips`() {
        BopomofoKeymap.keys.forEach { key ->
            assertEquals(key.symbol, BopomofoKeymap.symbolByAscii[key.asciiKey])
            assertTrue(BopomofoKeymap.asciiBySymbol.containsKey(key.symbol))
        }
    }
}
