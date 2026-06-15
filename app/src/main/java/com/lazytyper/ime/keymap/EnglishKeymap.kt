package com.lazytyper.ime.keymap

/**
 * Standard QWERTY layout for direct English input. Unlike [PinyinKeymap], EN mode commits
 * letters straight to the editor (no engine), so this object also owns the pure
 * shift/case logic the keyboard UI applies to each tapped key.
 */
object EnglishKeymap {
    val rows: List<List<Char>> =
        listOf(
            "qwertyuiop".toList(),
            "asdfghjkl".toList(),
            "zxcvbnm".toList(),
        )

    /** All letters, flattened — useful for validation/tests. */
    val letters: List<Char> = rows.flatten()

    /** Apply the current [shifted] state to a base (lowercase) [letter]. */
    fun applyShift(
        letter: Char,
        shifted: Boolean,
    ): Char = if (shifted) letter.uppercaseChar() else letter.lowercaseChar()
}
