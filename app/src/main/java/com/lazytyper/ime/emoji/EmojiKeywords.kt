package com.lazytyper.ime.emoji

/**
 * Context-aware emoji suggestions: maps a Traditional-Chinese word to the emoji a user most
 * likely wants right after typing it (開心 -> 😄, 生日 -> 🎂). Used to append emoji to the pinyin
 * candidate bar so they surface as you type, without opening the emoji panel.
 *
 * Kept as a small curated table (no asset, no network) so the lookup is instant and the keyboard
 * stays self-contained. Synonyms point at the same emoji set; each entry lists at most a few so the
 * candidate bar never floods. Lookup is by EXACT word match against the leading candidate.
 */
object EmojiKeywords {
    /** Emoji to offer after [word], best first; empty when the word has no mapping. */
    fun emojisFor(word: String): List<String> = MAP[word].orEmpty()

    private val MAP: Map<String, List<String>> =
        mapOf(
            "開心" to listOf("😄", "😊", "🥰"),
            "快樂" to listOf("😄", "🥳", "😊"),
            "高興" to listOf("😄", "😊"),
            "笑" to listOf("😂", "🤣", "😄"),
            "哈哈" to listOf("😂", "🤣"),
            "愛" to listOf("❤️", "🥰", "😍"),
            "喜歡" to listOf("😍", "❤️"),
            "想你" to listOf("🥰", "❤️"),
            "親親" to listOf("😘", "💋"),
            "哭" to listOf("😭", "😢"),
            "難過" to listOf("😢", "😞"),
            "傷心" to listOf("💔", "😢"),
            "生氣" to listOf("😡", "😠"),
            "累" to listOf("😩", "😮‍💨"),
            "睡覺" to listOf("😴", "💤"),
            "怕" to listOf("😱", "😨"),
            "無聊" to listOf("😑", "🥱"),
            "驚訝" to listOf("😮", "😲"),
            "加油" to listOf("💪", "🔥"),
            "厲害" to listOf("💪", "👍"),
            "讚" to listOf("👍", "🔥"),
            "棒" to listOf("👍", "👏"),
            "好" to listOf("👌", "👍"),
            "謝謝" to listOf("🙏", "🥰"),
            "感謝" to listOf("🙏"),
            "拜拜" to listOf("👋"),
            "生日" to listOf("🎂", "🎉", "🎁"),
            "禮物" to listOf("🎁"),
            "蛋糕" to listOf("🎂"),
            "派對" to listOf("🎉", "🥳"),
            "新年" to listOf("🎊", "🧧"),
            "過年" to listOf("🎊", "🧧"),
            "聖誕" to listOf("🎄", "🎅"),
            "錢" to listOf("💰", "🤑"),
            "火" to listOf("🔥"),
            "心" to listOf("❤️", "💕"),
            "花" to listOf("🌸", "💐"),
            "太陽" to listOf("☀️"),
            "月亮" to listOf("🌙"),
            "星星" to listOf("⭐", "✨"),
            "雨" to listOf("🌧️", "☔"),
            "雪" to listOf("❄️", "☃️"),
            "咖啡" to listOf("☕"),
            "茶" to listOf("🍵"),
            "啤酒" to listOf("🍺", "🍻"),
            "喝酒" to listOf("🍻", "🍺"),
            "吃飯" to listOf("🍚", "🍜"),
            "音樂" to listOf("🎵", "🎶"),
            "電話" to listOf("📞", "📱"),
            "車" to listOf("🚗"),
            "飛機" to listOf("✈️"),
            "家" to listOf("🏠"),
            "工作" to listOf("💼"),
            "書" to listOf("📚"),
            "時間" to listOf("⏰"),
            "狗" to listOf("🐶"),
            "貓" to listOf("🐱"),
            "早安" to listOf("🌅", "☀️"),
            "晚安" to listOf("🌙", "😴"),
        )
}
