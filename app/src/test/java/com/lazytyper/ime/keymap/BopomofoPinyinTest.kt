package com.lazytyper.ime.keymap

import org.junit.Assert.assertEquals
import org.junit.Test

class BopomofoPinyinTest {
    private fun pinyin(buffer: String) = BopomofoPinyin.bufferToPinyin(buffer)

    @Test
    fun `initial plus medial plus final with tone`() {
        assertEquals("ni", pinyin("ㄋㄧˇ"))
        assertEquals("guo", pinyin("ㄍㄨㄛ"))
    }

    @Test
    fun `medial u plus eng after initial becomes ong`() {
        assertEquals("zhong", pinyin("ㄓㄨㄥ"))
    }

    @Test
    fun `jqx examples`() {
        assertEquals("xi", pinyin("ㄒㄧ"))
        assertEquals("ju", pinyin("ㄐㄩ"))
    }

    @Test
    fun `syllabic consonant when initial stands alone`() {
        assertEquals("shi", pinyin("ㄕ"))
        assertEquals("zi", pinyin("ㄗ"))
        assertEquals("ri", pinyin("ㄖ"))
    }

    @Test
    fun `zero-initial spellings`() {
        assertEquals("yan", pinyin("ㄧㄢ"))
        assertEquals("wo", pinyin("ㄨㄛ"))
        assertEquals("yi", pinyin("ㄧ"))
        assertEquals("wu", pinyin("ㄨ"))
        assertEquals("yu", pinyin("ㄩ"))
        assertEquals("yuan", pinyin("ㄩㄢ"))
    }

    @Test
    fun `contractions iou uei uen`() {
        assertEquals("niu", pinyin("ㄋㄧㄡ"))
        assertEquals("gui", pinyin("ㄍㄨㄟ"))
        assertEquals("lun", pinyin("ㄌㄨㄣ"))
    }

    @Test
    fun `n and l plus u-umlaut map to u`() {
        assertEquals("nu", pinyin("ㄋㄩ"))
        assertEquals("lue", pinyin("ㄌㄩㄝ"))
    }

    @Test
    fun `multi-syllable buffers segment correctly`() {
        assertEquals("nihao", pinyin("ㄋㄧˇㄏㄠˇ"))
        assertEquals("taiyu", pinyin("ㄊㄞˊㄩˇ"))
    }

    @Test
    fun `back-to-back initials start new syllables without a tone mark`() {
        // 西安 typed without tones: ㄒㄧ then ㄢ (zero-initial) — the second initial-less
        // syllable is split by the bare final following a complete rime.
        assertEquals("xian", pinyin("ㄒㄧㄢ"))
    }

    @Test
    fun `the 37 symbols and tones are classified`() {
        assertEquals(37, BopomofoPinyin.initials.size + BopomofoPinyin.medials.size + BopomofoPinyin.finals.size)
        assertEquals(true, BopomofoPinyin.isSymbol('ㄅ'))
        assertEquals(true, BopomofoPinyin.isTone('ˇ'))
    }

    @Test
    fun `first tone macron is a delimiting tone`() {
        // 空格 = 一聲 appends ˉ; it must classify as a tone and delimit syllables like the others.
        assertEquals(true, BopomofoPinyin.isTone('ˉ'))
        assertEquals("zhongwen", pinyin("ㄓㄨㄥˉㄨㄣˊ"))
        assertEquals("nihao", pinyin("ㄋㄧˉㄏㄠˇ"))
    }
}
