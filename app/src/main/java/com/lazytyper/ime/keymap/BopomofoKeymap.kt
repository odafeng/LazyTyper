package com.lazytyper.ime.keymap

/** One Bopomofo symbol and the ASCII key libchewing expects for the standard layout. */
data class BopomofoKey(val symbol: String, val asciiKey: Char)

/**
 * Standard (大千) Bopomofo layout. When the user taps a symbol, the keyboard sends
 * [BopomofoKey.asciiKey] to the engine — libchewing's default keyboard type maps
 * these ASCII keys back to the phonetic symbols and drives conversion.
 *
 * Rows mirror a typical Zhuyin keyboard so [keys] can be laid out directly.
 */
object BopomofoKeymap {
    val keys: List<BopomofoKey> =
        listOf(
            // 聲母 (initials)
            BopomofoKey("ㄅ", '1'), BopomofoKey("ㄆ", 'q'), BopomofoKey("ㄇ", 'a'), BopomofoKey("ㄈ", 'z'),
            BopomofoKey("ㄉ", '2'), BopomofoKey("ㄊ", 'w'), BopomofoKey("ㄋ", 's'), BopomofoKey("ㄌ", 'x'),
            BopomofoKey("ㄍ", 'e'), BopomofoKey("ㄎ", 'd'), BopomofoKey("ㄏ", 'c'),
            BopomofoKey("ㄐ", 'r'), BopomofoKey("ㄑ", 'f'), BopomofoKey("ㄒ", 'v'),
            BopomofoKey("ㄓ", '5'), BopomofoKey("ㄔ", 't'), BopomofoKey("ㄕ", 'g'), BopomofoKey("ㄖ", 'b'),
            BopomofoKey("ㄗ", 'y'), BopomofoKey("ㄘ", 'h'), BopomofoKey("ㄙ", 'n'),
            // 介音 + 韻母 (medials + finals)
            BopomofoKey("ㄧ", 'u'), BopomofoKey("ㄨ", 'j'), BopomofoKey("ㄩ", 'm'),
            BopomofoKey("ㄚ", '8'), BopomofoKey("ㄛ", 'i'), BopomofoKey("ㄜ", 'k'), BopomofoKey("ㄝ", ','),
            BopomofoKey("ㄞ", '9'), BopomofoKey("ㄟ", 'o'), BopomofoKey("ㄠ", 'l'), BopomofoKey("ㄡ", '.'),
            BopomofoKey("ㄢ", '0'), BopomofoKey("ㄣ", 'p'), BopomofoKey("ㄤ", ';'), BopomofoKey("ㄥ", '/'),
            BopomofoKey("ㄦ", '-'),
            // 聲調 (tones) — first tone is Space, handled by the UI separately.
            BopomofoKey("ˊ", '6'), BopomofoKey("ˇ", '3'), BopomofoKey("ˋ", '4'), BopomofoKey("˙", '7'),
        )

    val asciiBySymbol: Map<String, Char> = keys.associate { it.symbol to it.asciiKey }

    val symbolByAscii: Map<Char, String> = keys.associate { it.asciiKey to it.symbol }
}
