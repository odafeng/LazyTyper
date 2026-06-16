package com.lazytyper.ime.voice

/**
 * A spoken editing command recognised from a finished voice transcript, e.g. 「刪掉最後一句」、
 * 「換行」、「句號」. When [parse] returns non-null the IME performs the edit on the field instead of
 * committing the words as text. Recognition is deliberately conservative — it only fires when the
 * WHOLE utterance (after trimming punctuation and a polite prefix) matches a known phrase — so
 * ordinary dictation like 「我想刪掉這個檔案」is left as text.
 */
sealed interface VoiceCommand {
    /** Delete the last sentence before the cursor (back to the previous sentence boundary). */
    data object DeleteLastSentence : VoiceCommand

    /** Delete one character before the cursor. */
    data object DeleteChar : VoiceCommand

    /** Insert a line break. */
    data object Newline : VoiceCommand

    /** Clear everything in the field. */
    data object ClearAll : VoiceCommand

    /** Insert a literal piece of text (a punctuation mark spoken by name). */
    data class InsertText(val text: String) : VoiceCommand

    companion object {
        /** Sentence boundaries used by [lastSentenceDeleteCount]. */
        private val BOUNDARIES = setOf('。', '！', '？', '!', '?', '\n', '；', ';')

        private val EXACT: Map<String, VoiceCommand> =
            mapOf(
                "換行" to Newline, "下一行" to Newline, "換一行" to Newline, "斷行" to Newline,
                "刪掉最後一句" to DeleteLastSentence, "刪除最後一句" to DeleteLastSentence,
                "刪掉上一句" to DeleteLastSentence, "刪除上一句" to DeleteLastSentence,
                "刪掉這一句" to DeleteLastSentence, "刪掉這句" to DeleteLastSentence,
                "刪掉一個字" to DeleteChar, "刪除一個字" to DeleteChar, "刪掉一個" to DeleteChar,
                "刪掉前一個字" to DeleteChar, "退一格" to DeleteChar, "刪掉" to DeleteChar, "刪除" to DeleteChar,
                "全部刪掉" to ClearAll, "全部刪除" to ClearAll, "全部清掉" to ClearAll,
                "全部清除" to ClearAll, "清空" to ClearAll, "清除" to ClearAll,
            )

        private val PUNCT: Map<String, String> =
            mapOf(
                "句號" to "。", "逗號" to "，", "逗點" to "，", "問號" to "？",
                "驚嘆號" to "！", "感嘆號" to "！", "驚歎號" to "！",
                "頓號" to "、", "冒號" to "：", "分號" to "；", "刪節號" to "…", "省略號" to "…",
            )

        private val PREFIXES = listOf("請幫我", "可以幫我", "幫我", "麻煩", "可以", "請")

        /** The [VoiceCommand] for [raw], or null when it should be treated as ordinary text. */
        fun parse(raw: String): VoiceCommand? {
            var s = raw.trim().trim { it.isWhitespace() || it in "。，、！？!?,. 　" }
            for (p in PREFIXES) {
                if (s.startsWith(p) && s.length > p.length) {
                    s = s.removePrefix(p).trim()
                    break
                }
            }
            EXACT[s]?.let { return it }
            PUNCT[s]?.let { return InsertText(it) }
            return null
        }

        /**
         * How many characters before the cursor make up the last sentence (so the IME can delete
         * them for [DeleteLastSentence]). A trailing sentence-ending mark belongs to the sentence
         * being removed; everything up to and including the PREVIOUS boundary is kept.
         */
        fun lastSentenceDeleteCount(before: String): Int {
            if (before.isEmpty()) return 0
            val trimmed = before.trimEnd()
            if (trimmed.isEmpty()) return before.length
            var i = trimmed.length - 1
            if (trimmed[i] in BOUNDARIES) i-- // the closing mark of the sentence we delete
            while (i >= 0 && trimmed[i] !in BOUNDARIES) i--
            return before.length - (i + 1)
        }
    }
}
