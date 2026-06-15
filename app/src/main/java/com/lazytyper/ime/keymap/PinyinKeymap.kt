package com.lazytyper.ime.keymap

/**
 * Standard QWERTY letter layout for Hanyu Pinyin input. Each tapped letter is sent to
 * the engine as its ASCII code; libchewing (with KB_HANYU_PINYIN) maps the latin
 * letters to Bopomofo and drives conversion. The stub engine just buffers the letters.
 *
 * Rows mirror a phone QWERTY keyboard so [rows] can be laid out directly.
 */
object PinyinKeymap {
    val rows: List<List<Char>> =
        listOf(
            "qwertyuiop".toList(),
            "asdfghjkl".toList(),
            "zxcvbnm".toList(),
        )

    /** All letters, flattened — useful for validation/tests. */
    val letters: List<Char> = rows.flatten()
}
