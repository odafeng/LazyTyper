package com.lazytyper.ime.engine

import android.content.Context
import java.io.File
import kotlin.math.ln

/**
 * On-device, free, private self-learning layer: remembers the Hanzi words/phrases the user
 * actually picks from the candidate bar and boosts them in future ranking. Persisted as a tiny
 * `word\tcount` file in the app's private storage — nothing leaves the device.
 *
 * [boost] is wired into [PinyinDictionary] (added on top of the static dictionary + bigram score,
 * only-boost so it can never bury a good candidate), and [record] is called whenever the user
 * commits a candidate. The two together make the keyboard adapt to the user's own habits over time.
 */
class UserLexicon(context: Context) {
    private val file = File(context.filesDir, FILE_NAME)
    private val counts = HashMap<String, Int>()

    init {
        load()
    }

    /** Extra log-prob bonus for [word] based on how often the user has chosen it. */
    fun boost(word: String): Double {
        val count = counts[word] ?: return 0.0
        return (USER_WEIGHT * ln(1.0 + count)).coerceAtMost(USER_CAP)
    }

    /** Remember that the user just committed [word]. No-op for sentences / non-Hanzi text. */
    fun record(word: String) {
        if (word.length !in 1..MAX_LEARN_LEN) return
        if (word.any { it in 'a'..'z' || it in 'A'..'Z' }) return
        counts[word] = (counts[word] ?: 0) + 1
        save()
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            file.forEachLine { line ->
                val parts = line.split('\t')
                val count = parts.getOrNull(1)?.toIntOrNull()
                if (parts.isNotEmpty() && parts[0].isNotEmpty() && count != null) counts[parts[0]] = count
            }
        }
    }

    private fun save() {
        runCatching {
            file.writeText(counts.entries.joinToString("\n") { "${it.key}\t${it.value}" })
        }
    }

    private companion object {
        const val FILE_NAME = "user_lexicon.txt"
        const val USER_WEIGHT = 1.2 // scale of the learned-word bonus
        const val USER_CAP = 6.0 // clamp so a single favourite can't dominate the score
        const val MAX_LEARN_LEN = 8 // learn words/short phrases, not whole dictated sentences
    }
}
