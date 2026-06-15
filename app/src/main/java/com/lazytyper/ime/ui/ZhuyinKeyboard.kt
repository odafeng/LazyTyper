package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
 * Rows are laid out in 注音 dictionary order so the 21 initials, 3 medials and 13 finals
 * read top-to-bottom like a traditional 注音 keyboard. Tone marks share the last symbol
 * row. Keys reuse the dark theme surface/onSurface colours so glyphs stay clearly visible.
 */
private val ZhuyinRows: List<List<Char>> =
    listOf(
        "ㄅㄆㄇㄈㄉㄊㄋㄌ".toList(),
        "ㄍㄎㄏㄐㄑㄒㄓㄔ".toList(),
        "ㄕㄖㄗㄘㄙㄧㄨㄩ".toList(),
        "ㄚㄛㄜㄝㄞㄟㄠㄡ".toList(),
        "ㄢㄣㄤㄥㄦˊˇˋ˙".toList(),
    )

@Composable
fun ZhuyinKeyboard(
    onSymbol: (Char) -> Unit,
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
    OutlinedButton(
        onClick = { onSymbol(symbol) },
        modifier = Modifier.weight(1f).height(44.dp),
        contentPadding = PaddingValues(0.dp),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
        Text(text = symbol.toString(), fontSize = 18.sp)
    }
}

@Composable
private fun FunctionRow(
    onPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
    onEnter: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PunctuationKey(primary = "，", secondary = "？", onPunctuation = onPunctuation, modifier = Modifier.weight(1.1f))
        Button(
            onClick = onSpace,
            modifier = Modifier.weight(2.5f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(text = "空格／選字", fontSize = 14.sp)
        }
        PunctuationKey(primary = "。", secondary = "！", onPunctuation = onPunctuation, modifier = Modifier.weight(1.1f))
        PunctuationKey(primary = "、", secondary = ".", onPunctuation = onPunctuation, modifier = Modifier.weight(1.1f))
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onBackspaceLong,
            filled = true,
            modifier = Modifier.weight(1.2f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        Button(
            onClick = onEnter,
            modifier = Modifier.weight(1.4f).height(48.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(text = "換行", fontSize = 14.sp)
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
