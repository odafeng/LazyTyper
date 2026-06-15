package com.lazytyper.ime.keymap

import org.junit.Assert.assertEquals
import org.junit.Test

class EnglishKeymapTest {
    @Test
    fun `covers all 26 latin letters`() {
        assertEquals(26, EnglishKeymap.letters.size)
        assertEquals(('a'..'z').toSet(), EnglishKeymap.letters.toSet())
    }

    @Test
    fun `rows are the standard qwerty layout`() {
        assertEquals(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), EnglishKeymap.rows.map { it.joinToString("") })
    }

    @Test
    fun `applyShift uppercases when shifted`() {
        assertEquals('A', EnglishKeymap.applyShift('a', shifted = true))
        assertEquals('Z', EnglishKeymap.applyShift('z', shifted = true))
    }

    @Test
    fun `applyShift stays lowercase when not shifted`() {
        assertEquals('a', EnglishKeymap.applyShift('a', shifted = false))
        assertEquals('q', EnglishKeymap.applyShift('q', shifted = false))
    }
}
