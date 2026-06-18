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
    private const val UNIGRAMS_ASSET = "pinyin_unigrams.txt"
    private const val BIGRAMS_ASSET = "pinyin_bigrams.txt"
    private const val SHORTCUTS_ASSET = "pinyin_shortcuts.txt"
    private const val ENGLISH_WORDS_ASSET = "english_words.txt"

    fun create(context: Context): ImeEngine {
        val dataDir = chewingDataDir(context)
        ChewingEngine.tryCreate(dataDir.absolutePath)?.let { return it }
        return createPinyinEngine(context) ?: StubEngine()
    }

    private fun createPinyinEngine(context: Context): PinyinEngine? {
        val userLexicon = UserLexicon(context)
        val dict =
            buildDictionary(
                context,
                userBoost = userLexicon::boost,
                userBigramBoost = userLexicon::bigramBoost,
            ) ?: return null
        return PinyinEngine(
            dict,
            onWordCommitted = userLexicon::record,
            onBulkLearn = userLexicon::recordBulk,
            onReloadLearning = userLexicon::reload,
        )
    }

    /**
     * Loads a plain [PinyinDictionary] (no user-learning boosts) from the bundled assets — used by
     * the history-import flow, which only needs the corpus vocabulary to segment written text.
     * Returns null when the core assets are missing.
     */
    fun loadDictionary(context: Context): PinyinDictionary? = buildDictionary(context)

    private fun buildDictionary(
        context: Context,
        userBoost: (String) -> Double = { 0.0 },
        userBigramBoost: (String, String) -> Double = { _, _ -> 0.0 },
    ): PinyinDictionary? =
        try {
            val syllables = context.assets.open(SYLLABLES_ASSET).bufferedReader().use { it.readText() }
            val words = context.assets.open(WORDS_ASSET).bufferedReader().use { it.readText() }
            val extra = readOptionalAsset(context, WORDS_EXTRA_ASSET)
            PinyinDictionary.fromAssets(
                syllables,
                words,
                extra,
                unigramsText = readOptionalAsset(context, UNIGRAMS_ASSET),
                bigramsText = readOptionalAsset(context, BIGRAMS_ASSET),
                shortcutsText = readOptionalAsset(context, SHORTCUTS_ASSET),
                englishWordsText = readOptionalAsset(context, ENGLISH_WORDS_ASSET),
                userBoost = userBoost,
                userBigramBoost = userBigramBoost,
            )
        } catch (e: java.io.IOException) {
            Log.w(TAG, "pinyin dictionary assets missing; falling back to stub", e)
            null
        }

    // Optional n-gram assets: absent on a stripped build just means no contextual re-ranking.
    private fun readOptionalAsset(
        context: Context,
        name: String,
    ): String =
        runCatching {
            context.assets.open(name).bufferedReader().use { it.readText() }
        }.getOrDefault("")

    private fun chewingDataDir(context: Context): File = File(context.filesDir, "chewing").apply { mkdirs() }
}
