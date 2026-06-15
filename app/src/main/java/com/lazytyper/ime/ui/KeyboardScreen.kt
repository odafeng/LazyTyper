package com.lazytyper.ime.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lazytyper.ime.engine.ImeEngine

/**
 * Root keyboard composable. Owns the interaction loop: feed keys into [engine],
 * commit selected candidates back to the target field via [onCommit], and fall back
 * to [onBackspace] for the underlying text when there is no pre-edit to delete.
 *
 * The engine is mutable and external to Compose, so [tick] is bumped after every
 * mutation to force a recomposition that re-reads engine state.
 */
@Composable
fun KeyboardScreen(
    engine: ImeEngine,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tick by remember { mutableIntStateOf(0) }

    // Reading [tick] here registers a snapshot dependency, so bumping it after an
    // engine mutation forces this composable to re-read engine.composing/candidates.
    @Suppress("UNUSED_VARIABLE")
    val recomposeKey = tick

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column {
            CandidateBar(
                composing = engine.composing,
                candidates = engine.candidates,
                onSelect = { index ->
                    val text = engine.selectCandidate(index)
                    if (text.isNotEmpty()) onCommit(text)
                    tick++
                },
            )
            BopomofoKeyboard(
                onKey = { ascii ->
                    engine.pushKey(ascii)
                    tick++
                },
                onSpace = {
                    if (engine.candidates.isNotEmpty()) {
                        val text = engine.selectCandidate(0)
                        if (text.isNotEmpty()) onCommit(text)
                    } else {
                        onCommit(" ")
                    }
                    tick++
                },
                onBackspace = {
                    if (engine.composing.isEmpty()) {
                        onBackspace()
                    } else {
                        engine.backspace()
                    }
                    tick++
                },
            )
        }
    }
}
