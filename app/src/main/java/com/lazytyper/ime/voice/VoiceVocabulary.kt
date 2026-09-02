package com.lazytyper.ime.voice

/**
 * The proper nouns to send with a dictation request, derived from the custom words the user ALREADY
 * maintains in Settings ([com.lazytyper.ime.config.AppConfig.customWords], `key⇥詞` per line, also
 * seeded from `seed_custom_words.txt`).
 *
 * Deriving instead of asking for a second list is the whole point: the moment the user adds
 * `hsf⇥黃士峯` so the pinyin engine can type it, they have also stated the correct spelling — the
 * backend can use that same fact to bias recognition, to repair a homophone in the cleanup step, and
 * to stop the Traditional-variant pass rewriting 峯 to 峰. Nothing extra to keep in sync.
 *
 * Only the 詞 column is taken; the keys are typing shortcuts and mean nothing to a recogniser. The
 * baked `pinyin_shortcuts.txt` asset is deliberately NOT included — it holds ordinary words
 * (然後, 一下, 為什麼) that would dilute the list, and Google notes smaller focused lists work best.
 */
object VoiceVocabulary {
    fun from(customWords: String): List<String> =
        customWords
            .lineSequence()
            .mapNotNull { line ->
                val parts = line.trim().split(Regex("\\s+"), limit = 2)
                parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            }
            .distinct()
            .take(MAX_TERMS)
            .toList()

    // Google's ceiling is 1000 phrases; this is a keyboard's personal word list, and a bloated list
    // biases worse, so cap far below it.
    private const val MAX_TERMS = 200
}
