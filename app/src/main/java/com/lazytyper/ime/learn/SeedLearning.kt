package com.lazytyper.ime.learn

import android.content.Context
import com.lazytyper.ime.config.AppConfig
import com.lazytyper.ime.engine.EngineFactory

/**
 * One-shot import of the owner's baked-in seed data. The two assets are gitignored — like
 * `secrets.properties` they exist only in a personal local build, never in the public repo or the
 * CI APKs:
 *  - `seed_corpus.txt`: past chat history, learned exactly like a manual history import
 *    (user-lexicon words/pairings + a voice [StyleProfile]);
 *  - `seed_custom_words.txt`: `key 詞` lines merged into [AppConfig.customWords] (keys the user
 *    already defined in Settings win over the baked ones).
 *
 * A fingerprint of both assets is stored in prefs so the import runs once per APK content — a
 * reinstall (prefs wiped) or a rebuild with new seed data re-imports automatically, an unchanged
 * keyboard start is a two-string compare.
 */
object SeedLearning {
    private const val CORPUS_ASSET = "seed_corpus.txt"
    private const val WORDS_ASSET = "seed_custom_words.txt"

    fun importIfNeeded(context: Context) {
        val corpus = readAsset(context, CORPUS_ASSET)
        val words = readAsset(context, WORDS_ASSET)
        if (corpus.isBlank() && words.isBlank()) return
        val config = AppConfig(context)
        val fingerprint = "${corpus.length}:${corpus.hashCode()}:${words.hashCode()}"
        if (config.seedFingerprint == fingerprint) return
        if (words.isNotBlank()) config.customWords = mergeCustomWords(config.customWords, words)
        if (corpus.isNotBlank()) {
            EngineFactory.create(context).learnText(corpus)
            EngineFactory.loadDictionary(context)?.let { dict ->
                config.voiceStyle = StyleProfile.build(corpus, dict)
            }
        }
        config.seedFingerprint = fingerprint
    }

    /**
     * Appends [seed]'s `key 詞` lines to [existing], skipping any key already present — so the
     * user's own Settings edits are never overwritten by a re-import. Pure, for unit tests.
     */
    fun mergeCustomWords(
        existing: String,
        seed: String,
    ): String {
        val seen = existing.lineSequence().mapNotNull(::keyOf).toHashSet()
        val fresh =
            seed.lines().filter { line ->
                val key = keyOf(line) ?: return@filter false
                seen.add(key)
            }
        if (fresh.isEmpty()) return existing
        val kept = existing.lines().filter { it.isNotBlank() }
        return (kept + fresh).joinToString("\n")
    }

    /** The shortcut key of a `key 詞` line, or null for a line without both parts. */
    private fun keyOf(line: String): String? {
        val parts = line.trim().split(Regex("\\s+"), limit = 2)
        return if (parts.size == 2 && parts[0].isNotEmpty()) parts[0].lowercase() else null
    }

    private fun readAsset(
        context: Context,
        name: String,
    ): String =
        runCatching {
            context.assets.open(name).bufferedReader().use { it.readText() }
        }.getOrDefault("")
}
