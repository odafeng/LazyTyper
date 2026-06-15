package com.lazytyper.ime.emoji

/**
 * A curated, categorized set of common emoji for the tappable [EmojiPanel].
 *
 * This is intentionally NOT the whole Unicode emoji set: each category lists ~40-80 of
 * the most-used glyphs so the grid stays browsable. The [EmojiCategory.RECENT] category
 * has no static glyphs — it is filled at runtime from the recents store.
 */
enum class EmojiCategory(val label: String) {
    RECENT("最近"),
    SMILEYS("表情"),
    GESTURES("手勢"),
    ANIMALS("動物"),
    FOOD("食物"),
    ACTIVITY("活動"),
    OBJECTS("物品"),
    SYMBOLS("符號"),
}

object EmojiData {
    val smileys =
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃",
            "😉", "😊", "😇", "🥰", "😍", "🤩", "😘", "😗", "😚", "😙",
            "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🤫", "🤔",
            "🤐", "😐", "😑", "😶", "😏", "😒", "🙄", "😬", "😌", "😔",
            "😪", "🤤", "😴", "😷", "🤒", "🤕", "🥵", "🥶", "😎", "🤓",
            "🥳", "😏", "😳", "🥺", "😢", "😭", "😤", "😠", "😡", "🤬",
            "😱", "😨", "😰", "😥", "😓", "🤯", "😈", "👻", "💀", "🤡",
        )

    val gestures =
        listOf(
            "👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🤟", "🤘", "🤙",
            "👈", "👉", "👆", "👇", "☝️", "✋", "🤚", "🖐️", "🖖", "👋",
            "🤝", "🙏", "✊", "👊", "🤛", "🤜", "👏", "🙌", "👐", "🤲",
            "💪", "🦾", "👀", "👁️", "👃", "👂", "👄", "👅", "🧠", "🫶",
        )

    val animals =
        listOf(
            "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯",
            "🦁", "🐮", "🐷", "🐸", "🐵", "🙈", "🙉", "🙊", "🐒", "🐔",
            "🐧", "🐦", "🐤", "🦆", "🦅", "🦉", "🦇", "🐺", "🐗", "🐴",
            "🦄", "🐝", "🐛", "🦋", "🐌", "🐞", "🐜", "🕷️", "🐢", "🐍",
            "🦎", "🐙", "🦑", "🦐", "🦀", "🐡", "🐠", "🐟", "🐬", "🐳",
            "🐋", "🦈", "🐊", "🐅", "🐆", "🦓", "🦍", "🐘", "🦏", "🐪",
        )

    val food =
        listOf(
            "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐",
            "🍈", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅", "🍆", "🥑",
            "🥦", "🥬", "🥒", "🌶️", "🌽", "🥕", "🧄", "🧅", "🥔", "🍠",
            "🥐", "🍞", "🥖", "🧀", "🥚", "🍳", "🥞", "🧇", "🥓", "🍔",
            "🍟", "🍕", "🌭", "🥪", "🌮", "🌯", "🥗", "🍣", "🍱", "🍜",
            "🍲", "🍚", "🍛", "🍙", "🍢", "🍡", "🍦", "🍰", "🎂", "🍪",
            "🍫", "🍬", "🍭", "🍩", "☕", "🍵", "🧋", "🍺", "🍷", "🥂",
        )

    val activity =
        listOf(
            "⚽", "🏀", "🏈", "⚾", "🥎", "🎾", "🏐", "🏉", "🥏", "🎱",
            "🏓", "🏸", "🥅", "🏒", "🏑", "🥍", "🏏", "⛳", "🏹", "🎣",
            "🥊", "🥋", "🎽", "⛸️", "🥌", "🛷", "🎿", "⛷️", "🏂", "🏋️",
            "🤼", "🤸", "🤺", "🤾", "🏌️", "🏇", "🧘", "🏄", "🏊", "🚴",
            "🎮", "🎲", "🎯", "🎳", "🎼", "🎵", "🎤", "🎧", "🎸", "🎹",
        )

    val objects =
        listOf(
            "⌚", "📱", "💻", "⌨️", "🖥️", "🖨️", "🖱️", "💽", "💾", "📷",
            "📸", "📹", "🎥", "📞", "☎️", "📺", "📻", "🔋", "🔌", "💡",
            "🔦", "🕯️", "🧯", "🛢️", "💸", "💵", "💳", "🧾", "✂️", "📐",
            "📏", "📌", "📎", "🔗", "🖊️", "✏️", "📝", "📚", "📖", "🔑",
            "🔒", "🔓", "🔨", "🪓", "🔧", "🔩", "⚙️", "🧰", "🧲", "🧪",
            "🌡️", "🧹", "🧺", "🚪", "🛏️", "🛋️", "🚽", "🚿", "🛁", "⏰",
        )

    val symbols =
        listOf(
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔",
            "❣️", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "✨", "⭐",
            "🌟", "💫", "🔥", "💥", "💯", "✅", "❌", "❗", "❓", "‼️",
            "⚠️", "🚫", "♻️", "🔆", "🔱", "⚡", "☀️", "🌈", "❄️", "🎉",
            "🎊", "🎈", "🎁", "🔴", "🟠", "🟡", "🟢", "🔵", "🟣", "⚫",
            "⚪", "🔺", "🔻", "🔶", "🔷", "♠️", "♥️", "♦️", "♣️", "➕",
        )

    /** Static glyphs for a category, in display order. [EmojiCategory.RECENT] is empty. */
    fun glyphsFor(category: EmojiCategory): List<String> =
        when (category) {
            EmojiCategory.RECENT -> emptyList()
            EmojiCategory.SMILEYS -> smileys
            EmojiCategory.GESTURES -> gestures
            EmojiCategory.ANIMALS -> animals
            EmojiCategory.FOOD -> food
            EmojiCategory.ACTIVITY -> activity
            EmojiCategory.OBJECTS -> objects
            EmojiCategory.SYMBOLS -> symbols
        }
}
