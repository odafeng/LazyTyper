package com.lazytyper.ime.engine

import android.content.Context
import java.io.File
import kotlin.math.ln

/**
 * On-device, free, private self-learning layer: remembers the Hanzi words/phrases the user
 * actually picks from the candidate bar and boosts them in future ranking. Persisted as two tiny
 * tab-separated files in the app's private storage — nothing leaves the device.
 *
 * Two signals are learned:
 *  - a per-word count ([boost]), so favourite words float up; and
 *  - a per-(prev,word) count ([bigramBoost]), so the user's own habitual word pairings
 *    (黃 -> 士峯) outrank the generic corpus continuation.
 *
 * Both are wired into [PinyinDictionary] as only-boost terms (added on top of the static
 * dictionary + corpus-bigram score, so they can never bury a good candidate). [record] is called
 * whenever the user commits a candidate, with a [record]-time weight that grows when the user had
 * to scroll past the engine's top guesses — a hand-corrected pick is a far stronger habit signal
 * than accepting candidate 0, so the keyboard stops repeating that miss much faster.
 */
class UserLexicon(context: Context) {
    private val uniFile = File(context.filesDir, UNI_FILE)
    private val biFile = File(context.filesDir, BI_FILE)
    private val counts = HashMap<String, Int>()
    private val bigrams = HashMap<String, HashMap<String, Int>>()

    init {
        load()
    }

    /** Extra log-prob bonus for [word] based on how often the user has chosen it. */
    fun boost(word: String): Double {
        val count = counts[word] ?: return 0.0
        return (USER_WEIGHT * ln(1.0 + count)).coerceAtMost(USER_CAP)
    }

    /** Extra bonus for emitting [curr] right after [prev] the way this user habitually does. */
    fun bigramBoost(
        prev: String,
        curr: String,
    ): Double {
        if (prev.isEmpty()) return 0.0
        val count = bigrams[prev]?.get(curr) ?: return 0.0
        return (USER_BIGRAM_WEIGHT * ln(1.0 + count)).coerceAtMost(USER_BIGRAM_CAP)
    }

    /**
     * Remember that the user just committed [word] after [prev], adding [weight] to both the word
     * count and the (prev,word) pairing. Sentences / non-Hanzi text are skipped on either side.
     */
    fun record(
        prev: String,
        word: String,
        weight: Int,
    ) {
        if (!isLearnable(word) || weight <= 0) return
        counts[word] = (counts[word] ?: 0) + weight
        if (isLearnable(prev)) {
            val row = bigrams.getOrPut(prev) { HashMap() }
            row[word] = (row[word] ?: 0) + weight
        }
        save()
    }

    private fun isLearnable(word: String): Boolean {
        return word.length in 1..MAX_LEARN_LEN && word.none { it in 'a'..'z' || it in 'A'..'Z' }
    }

    private fun load() {
        runCatching {
            if (uniFile.exists()) {
                uniFile.forEachLine { line ->
                    val parts = line.split('\t')
                    val count = parts.getOrNull(1)?.toIntOrNull()
                    if (parts.isNotEmpty() && parts[0].isNotEmpty() && count != null) counts[parts[0]] = count
                }
            }
        }
        runCatching {
            if (biFile.exists()) {
                biFile.forEachLine { line ->
                    val parts = line.split('\t')
                    if (parts.size < 3) return@forEachLine
                    val count = parts[2].toIntOrNull() ?: return@forEachLine
                    if (parts[0].isEmpty() || parts[1].isEmpty()) return@forEachLine
                    bigrams.getOrPut(parts[0]) { HashMap() }[parts[1]] = count
                }
            }
        }
    }

    private fun save() {
        runCatching {
            uniFile.writeText(counts.entries.joinToString("\n") { "${it.key}\t${it.value}" })
        }
        runCatching {
            biFile.writeText(
                bigrams.entries
                    .flatMap { (prev, row) -> row.entries.map { "$prev\t${it.key}\t${it.value}" } }
                    .joinToString("\n"),
            )
        }
    }

    private companion object {
        const val UNI_FILE = "user_lexicon.txt"
        const val BI_FILE = "user_bigrams.txt"
        const val USER_WEIGHT = 1.2 // scale of the learned-word bonus
        const val USER_CAP = 6.0 // clamp so a single favourite can't dominate the score
        const val USER_BIGRAM_WEIGHT = 1.2 // scale of the learned word-pairing bonus
        const val USER_BIGRAM_CAP = 6.0 // clamp so one habitual pair can't dominate either
        const val MAX_LEARN_LEN = 8 // learn words/short phrases, not whole dictated sentences
    }
}
