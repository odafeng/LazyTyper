package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The standard 37-symbol Bopomofo (注音) grid plus tone keys (ˊˇˋ˙) and a function row
 * mirroring [PinyinKeyboard]'s (空格／選字, ⌫ with long-press delete-line, 換行, and the
 * ，。、 punctuation). Each symbol/tone tap is reported as a Char via [onSymbol]; the
 * caller (the Zhuyin panel) keeps the Bopomofo buffer and drives the pinyin engine.
 *
 * Rows follow the standard 大千 (DaChen) layout — the symbols sit at the same positions
 * as on every mainstream Taiwan phone keyboard (iOS / Gboard), i.e. their QWERTY key
 * positions, with the four tone marks (ˇˋˊ˙) on the top row.
 */
private val ZhuyinRows: List<List<Char>> =
    listOf(
        "ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦ".toList(),
        "ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ".toList(),
        "ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄥ".toList(),
        "ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄤ".toList(),
    )

@Composable
fun ZhuyinKeyboard(
    onSymbol: (Char) -> Unit,
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ZhuyinRows.forEach { row ->
            SymbolRow(row = row, onSymbol = onSymbol)
        }
        FunctionRow(
            onPunctuation = onPunctuation,
            onSpace = onSpace,
            onBackspace = onBackspace,
            onBackspaceLong = onBackspaceLong,
            onEnter = onEnter,
            onEmoji = onEmoji,
            onPunctuationPanel = onPunctuationPanel,
        )
    }
}

@Composable
private fun SymbolRow(
    row: List<Char>,
    onSymbol: (Char) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        row.forEach { symbol ->
            SymbolKey(symbol = symbol, onSymbol = onSymbol)
        }
    }
}

@Composable
private fun RowScope.SymbolKey(
    symbol: Char,
    onSymbol: (Char) -> Unit,
) {
    KeyCap(onClick = { onSymbol(symbol) }) {
        Text(text = symbol.toString(), fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun FunctionRow(
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EmojiKey(onEmoji = onEmoji, weight = 1.0f)
        SymbolKey(onPunctuationPanel = onPunctuationPanel, weight = 1.0f)
        PunctuationKey(primary = "，", secondary = "？", onPunctuation = onPunctuation, modifier = Modifier.weight(1.0f))
        KeyCap(onClick = onSpace, weight = 2.0f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "空格", fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        PunctuationKey(primary = "。", secondary = "！", onPunctuation = onPunctuation, modifier = Modifier.weight(1.0f))
        PunctuationKey(primary = "、", secondary = ".", onPunctuation = onPunctuation, modifier = Modifier.weight(1.0f))
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1.2f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        KeyCap(onClick = onEnter, weight = 1.4f, height = 52.dp, tone = KeyTone.ACTION) {
            Text(text = "換行", fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/** Tap inserts [primary]; long-press inserts [secondary] (shown as a small hint). */
@Composable
private fun PunctuationKey(
    primary: String,
    secondary: String,
    onPunctuation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LongPressKey(
        onClick = { onPunctuation(primary) },
        onLongClick = { onPunctuation(secondary) },
        modifier = modifier,
    ) {
        Text(text = primary, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = secondary,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = 3.dp),
        )
    }
}
