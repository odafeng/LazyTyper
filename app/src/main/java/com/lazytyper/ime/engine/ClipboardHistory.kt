package com.lazytyper.ime.engine

import android.content.Context
import android.util.Base64
import java.io.File

/**
 * On-device, private clipboard history: the last few distinct things the user copied, newest first,
 * so they can be re-pasted from the candidate bar when no text is being composed. Persisted as a
 * tiny Base64-per-line file in the app's private storage — nothing leaves the device.
 *
 * The dedup/cap logic lives in [merged] (pure, unit-tested); the class wraps it with capture +
 * persistence. [add] is called when the keyboard gains focus with a fresh clip.
 */
class ClipboardHistory(context: Context) {
    private val file = File(context.filesDir, FILE_NAME)
    private var entries: List<String> = emptyList()

    init {
        load()
    }

    /** Recent clips, newest first. */
    fun items(): List<String> = entries

    /** Forget all remembered clips (the history panel's 清除 action). */
    fun clear() {
        entries = emptyList()
        runCatching { file.delete() }
    }

    /** Remember [text] as the most recent clip (no-op for blank / over-long content). */
    fun add(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_LEN) return
        if (entries.firstOrNull() == trimmed) return
        entries = merged(entries, trimmed, CAP)
        save()
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            entries =
                file.readLines().mapNotNull { line ->
                    runCatching { String(Base64.decode(line, Base64.NO_WRAP)) }.getOrNull()?.takeIf { it.isNotEmpty() }
                }
        }
    }

    private fun save() {
        runCatching {
            file.writeText(entries.joinToString("\n") { Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP) })
        }
    }

    companion object {
        private const val FILE_NAME = "clipboard_history.txt"
        const val CAP = 10 // keep the last N distinct clips
        const val MAX_LEN = 500 // skip pathologically large clips

        /** [add] moved to the front of [existing] (de-duplicated), capped at [cap]. Pure for testing. */
        fun merged(
            existing: List<String>,
            add: String,
            cap: Int,
        ): List<String> = (listOf(add) + existing.filter { it != add }).take(cap)
    }
}
