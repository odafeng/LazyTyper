package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class SimplifiedToTraditionalTest {
    private val s2t =
        SimplifiedToTraditional.fromAsset(
            listOf("简\t簡", "体\t體", "中\t中", "国\t國", "时\t時", "间\t間").joinToString("\n"),
        )

    @Test
    fun `converts mapped characters and leaves the rest untouched`() {
        assertEquals("簡體中文", s2t.convert("简体中文"))
        assertEquals("時間", s2t.convert("时间"))
        // Unmapped characters (already Traditional, latin, punctuation) pass through verbatim.
        assertEquals("你好 OK！", s2t.convert("你好 OK！"))
    }

    @Test
    fun `identity converter returns input unchanged`() {
        assertEquals("简体", SimplifiedToTraditional.IDENTITY.convert("简体"))
    }
}
