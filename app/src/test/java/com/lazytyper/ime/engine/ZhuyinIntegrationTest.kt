package com.lazytyper.ime.engine

import com.lazytyper.ime.keymap.BopomofoPinyin
import org.junit.Assert.assertEquals
import org.junit.Test

class ZhuyinIntegrationTest {
    private fun newEngine(): PinyinEngine =
        PinyinEngine(
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                loadAsset("pinyin_words_extra.txt"),
            ),
        )

    private fun topFor(bopomofo: String): String {
        val engine = newEngine()
        BopomofoPinyin.bufferToPinyin(bopomofo).forEach { engine.pushKey(it) }
        return engine.candidates.first()
    }

    @Test fun nihao() {
        assertEquals("nihao", BopomofoPinyin.bufferToPinyin("ㄋㄧˇㄏㄠˇ"))
        assertEquals("你好", topFor("ㄋㄧˇㄏㄠˇ"))
    }

    @Test fun taiyu() {
        assertEquals("taiyu", BopomofoPinyin.bufferToPinyin("ㄊㄞˊㄩˇ"))
        assertEquals("臺語", topFor("ㄊㄞˊㄩˇ"))
    }

    @Test fun zhongguo() {
        assertEquals("中國", topFor("ㄓㄨㄥㄍㄨㄛˊ"))
    }

    private fun loadAsset(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)).bufferedReader().use { it.readText() }
}
