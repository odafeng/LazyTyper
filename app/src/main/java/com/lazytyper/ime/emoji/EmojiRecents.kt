package com.lazytyper.ime.emoji

import android.content.Context
import android.content.SharedPreferences

/**
 * Pure recents logic: a most-recently-used list that dedups and is capped at [MAX].
 * Kept free of Android so it can be unit-tested on the JVM; [EmojiRecentsStore] adds the
 * [SharedPreferences] persistence on top.
 */
object EmojiRecents {
    const val MAX = 30

    /**
     * Returns [current] with [emoji] moved to the front. Any existing copy is removed
     * first (dedup), and the result is capped to [MAX] entries.
     */
    fun add(
        current: List<String>,
        emoji: String,
    ): List<String> = (listOf(emoji) + current.filter { it != emoji }).take(MAX)
}

/**
 * Persists the emoji recents list across keyboard restarts using [SharedPreferences].
 * The list is stored as a single newline-joined string (emoji never contain newlines).
 */
class EmojiRecentsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<String> =
        prefs.getString(KEY, "")
            .orEmpty()
            .split("\n")
            .filter { it.isNotEmpty() }

    fun add(emoji: String): List<String> {
        val updated = EmojiRecents.add(load(), emoji)
        prefs.edit().putString(KEY, updated.joinToString("\n")).apply()
        return updated
    }

    private companion object {
        const val PREFS_NAME = "lazytyper_emoji"
        const val KEY = "recents"
    }
}
