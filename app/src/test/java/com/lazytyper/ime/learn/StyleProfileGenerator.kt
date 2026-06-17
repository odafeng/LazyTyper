package com.lazytyper.ime.learn

import com.lazytyper.ime.engine.PinyinDictionary
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Offline generator (not a real test): builds the [StyleProfile] from a chat-history file and writes
 * it out, so `tools/update-style.sh` can refresh the backend's USER_STYLE without the phone. It
 * reuses the SAME profile code the app ships, so the two can never drift. No-op (skipped) unless run
 * with -Dstyle.input=<chat.txt> -Dstyle.output=<out.txt>, so the normal test gate is unaffected.
 */
class StyleProfileGenerator {
    @Test
    fun generate() {
        val input = System.getProperty("style.input").orEmpty()
        val output = System.getProperty("style.output").orEmpty()
        assumeTrue("set -Dstyle.input/-Dstyle.output to generate", input.isNotBlank() && output.isNotBlank())
        val src = File(input)
        assumeTrue("input file not found: $input", src.exists())

        val dict =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                loadAsset("pinyin_words_extra.txt"),
                unigramsText = loadAsset("pinyin_unigrams.txt"),
                bigramsText = loadAsset("pinyin_bigrams.txt"),
            )
        File(output).writeText(StyleProfile.build(src.readText(), dict))
    }

    private fun loadAsset(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) { "$name missing" }
            .bufferedReader().use { it.readText() }
}
