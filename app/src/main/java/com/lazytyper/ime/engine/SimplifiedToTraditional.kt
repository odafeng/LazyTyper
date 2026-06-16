package com.lazytyper.ime.engine

/**
 * Lightweight on-device Simplified→Traditional converter, used to convert a raw ASR transcript the
 * instant it is committed so the user never sees a 简体→繁體 flip. It is CHARACTER-level (one code
 * point at a time) from OpenCC's STCharacters table; the cloud refiner still applies the proper
 * phrase-aware s2twp afterwards, so any context-dependent character (后/干/里…) is corrected on the
 * background swap. Android-free so it is unit-testable on the plain JVM.
 */
class SimplifiedToTraditional private constructor(private val map: Map<String, String>) {
    /** Convert every mapped simplified code point in [text]; everything else passes through. */
    fun convert(text: String): String {
        if (map.isEmpty() || text.isEmpty()) return text
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val ch = String(Character.toChars(cp))
            sb.append(map[ch] ?: ch)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    companion object {
        /** No-op converter used when the asset is missing (degrade to leaving text unchanged). */
        val IDENTITY = SimplifiedToTraditional(emptyMap())

        /** Parse the `simp⇥trad` per-line asset (see `assets/s2t.txt`). */
        fun fromAsset(text: String): SimplifiedToTraditional {
            val map = HashMap<String, String>()
            for (line in text.lineSequence()) {
                val tab = line.indexOf('\t')
                if (tab > 0 && tab < line.length - 1) map[line.substring(0, tab)] = line.substring(tab + 1)
            }
            return SimplifiedToTraditional(map)
        }
    }
}
