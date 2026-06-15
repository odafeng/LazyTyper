package com.lazytyper.ime.engine

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Picks the best available engine at runtime:
 *  1. real [ChewingEngine] when the native library + libchewing data are present;
 *  2. otherwise the pure-Kotlin [PinyinEngine], backed by the bundled
 *     `assets/pinyin_words.txt` word-frequency dictionary plus the
 *     `assets/pinyin_syllables.txt` valid-syllable set (sentence-level decoder);
 *  3. [StubEngine] only if those assets cannot be read.
 *
 * The native path stays stubbed until libchewing (a Rust/Cargo C-API project) is
 * cross-compiled for the Android ABIs; see docs/adr/0003-pinyin-engine.md.
 */
object EngineFactory {
    private const val TAG = "EngineFactory"
    private const val SYLLABLES_ASSET = "pinyin_syllables.txt"
    private const val WORDS_ASSET = "pinyin_words.txt"
    private const val WORDS_EXTRA_ASSET = "pinyin_words_extra.txt"

    fun create(context: Context): ImeEngine {
        val dataDir = chewingDataDir(context)
        ChewingEngine.tryCreate(dataDir.absolutePath)?.let { return it }
        return createPinyinEngine(context) ?: StubEngine()
    }

    private fun createPinyinEngine(context: Context): PinyinEngine? =
        try {
            val syllables = context.assets.open(SYLLABLES_ASSET).bufferedReader().use { it.readText() }
            val words = context.assets.open(WORDS_ASSET).bufferedReader().use { it.readText() }
            val extra =
                runCatching {
                    context.assets.open(WORDS_EXTRA_ASSET).bufferedReader().use { it.readText() }
                }.getOrDefault("")
            PinyinEngine(PinyinDictionary.fromAssets(syllables, words, extra))
        } catch (e: java.io.IOException) {
            Log.w(TAG, "pinyin dictionary assets missing; falling back to stub", e)
            null
        }

    private fun chewingDataDir(context: Context): File = File(context.filesDir, "chewing").apply { mkdirs() }
}
