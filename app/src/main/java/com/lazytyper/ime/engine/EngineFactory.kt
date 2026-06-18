package com.lazytyper.ime.engine

import android.content.Context
import android.util.Log
import com.lazytyper.ime.config.AppConfig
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
        val customWords = parseCustomWords(context)
        val dict =
            buildDictionary(
                context,
                // Merge user words BOTH as dictionary entries (so a real-pinyin key joins sentence
                // decoding) AND as exact-key shortcuts (so ANY key — incl. abbreviations that aren't
                // valid pinyin — still leads candidate 0 on a whole-buffer match).
                customWordsText = customWords.joinToString("\n") { (k, w) -> "$k\t$w\t$CUSTOM_WORD_FREQ" },
                customShortcutsText = customWords.joinToString("\n") { (k, w) -> "$k\t$w" },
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
        customWordsText: String = "",
        customShortcutsText: String = "",
        userBoost: (String) -> Double = { 0.0 },
        userBigramBoost: (String, String) -> Double = { _, _ -> 0.0 },
    ): PinyinDictionary? =
        try {
            val syllables = context.assets.open(SYLLABLES_ASSET).bufferedReader().use { it.readText() }
            val words = context.assets.open(WORDS_ASSET).bufferedReader().use { it.readText() }
            val extra = readOptionalAsset(context, WORDS_EXTRA_ASSET)
            // User shortcuts ride on top of the bundled ones; parseShortcuts merges per key.
            val shortcuts = readOptionalAsset(context, SHORTCUTS_ASSET) + "\n" + customShortcutsText
            PinyinDictionary.fromAssets(
                syllables,
                words,
                extra,
                customWordsText,
                unigramsText = readOptionalAsset(context, UNIGRAMS_ASSET),
                bigramsText = readOptionalAsset(context, BIGRAMS_ASSET),
                shortcutsText = shortcuts,
                englishWordsText = readOptionalAsset(context, ENGLISH_WORDS_ASSET),
                userBoost = userBoost,
                userBigramBoost = userBigramBoost,
            )
        } catch (e: java.io.IOException) {
            Log.w(TAG, "pinyin dictionary assets missing; falling back to stub", e)
            null
        }

    /**
     * Parses the user's [AppConfig.customWords] (one `pinyin 詞` per line) into (key, word) pairs.
     * Each line is split on whitespace into a latin pinyin/abbreviation key and the word; lines
     * without both, or with a non-latin key, are skipped so a typo never corrupts the dictionary.
     */
    private fun parseCustomWords(context: Context): List<Pair<String, String>> {
        val raw = AppConfig(context).customWords
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.trim().split(Regex("\\s+"), limit = 2)
                if (parts.size < 2) return@mapNotNull null
                val key = parts[0].lowercase()
                val word = parts[1].trim()
                if (word.isEmpty() || key.isEmpty() || !key.all { it in 'a'..'z' }) {
                    null
                } else {
                    key to word
                }
            }.toList()
    }

    // High enough that a custom word leads its pinyin key over the corpus readings.
    private const val CUSTOM_WORD_FREQ = 100000L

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
