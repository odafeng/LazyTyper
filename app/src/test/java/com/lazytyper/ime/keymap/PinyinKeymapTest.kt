package com.lazytyper.ime.keymap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinKeymapTest {
    @Test
    fun `covers all 26 latin letters`() {
        assertEquals(26, PinyinKeymap.letters.size)
        assertEquals(('a'..'z').toSet(), PinyinKeymap.letters.toSet())
    }

    @Test
    fun `rows are the standard qwerty layout`() {
        assertEquals(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), PinyinKeymap.rows.map { it.joinToString("") })
    }

    @Test
    fun `letters are unique`() {
        assertTrue(PinyinKeymap.letters.size == PinyinKeymap.letters.toSet().size)
    }
}
