package com.lazytyper.ime.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.lazytyper.ime.handwriting.HandwritingRecognizer
import com.lazytyper.ime.handwriting.ModelState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CANVAS_HEIGHT_DP = 200
private const val STROKE_WIDTH_PX = 7f
private const val RECOGNIZE_DEBOUNCE_MS = 600L

/**
 * Handwriting input surface (reached by long-pressing the Chinese mode segment). The user writes a
 * character on the [Canvas]; each finished stroke schedules a debounced on-device recognition and the
 * results fill a reused [CandidateBar]. Tapping a candidate commits it and clears the canvas for the
 * next character. Reuses [PanelActionRow] for 換行 / 空格 / ⌫ / 返回, plus a 清除 button for the canvas.
 */
@Composable
fun HandwritingPanel(
    recognizer: HandwritingRecognizer,
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val state by recognizer.state.collectAsState()

    // Completed strokes plus the in-progress one, each a list of screen-space points — the same data
    // drives both the Canvas rendering and the Ink handed to the recogniser.
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var recognizeJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) { recognizer.prepare() }

    fun clearInk() {
        recognizeJob?.cancel()
        strokes.clear()
        current = emptyList()
        candidates = emptyList()
    }

    fun scheduleRecognition() {
        recognizeJob?.cancel()
        recognizeJob =
            scope.launch {
                delay(RECOGNIZE_DEBOUNCE_MS)
                candidates = recognizer.recognize(buildInk(strokes.toList()))
            }
    }

    val inkColor = MaterialTheme.colorScheme.onSurface

    Column(modifier = modifier.fillMaxWidth()) {
        CandidateBar(
            composing = "",
            candidates = candidates,
            onSelect = { index ->
                candidates.getOrNull(index)?.let(onCommit)
                clearInk()
            },
        )
        if (state != ModelState.READY) {
            Text(
                text =
                    if (state == ModelState.DOWNLOADING) {
                        "手寫模型下載中…（首次需連網，之後離線可用）"
                    } else {
                        "手寫模型無法使用，請確認網路後重開手寫"
                    },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(CANVAS_HEIGHT_DP.dp)
                    .padding(6.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            recognizeJob?.cancel()
                            var points = listOf(down.position)
                            current = points
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                points = points + change.position
                                current = points
                                change.consume()
                            }
                            strokes.add(points)
                            current = emptyList()
                            scheduleRecognition()
                        }
                    },
        ) {
            (strokes.toList() + listOf(current)).forEach { stroke ->
                when {
                    stroke.size == 1 ->
                        drawCircle(inkColor, radius = STROKE_WIDTH_PX / 2f, center = stroke.first())
                    stroke.size > 1 -> {
                        val path =
                            Path().apply {
                                moveTo(stroke.first().x, stroke.first().y)
                                for (i in 1 until stroke.size) lineTo(stroke[i].x, stroke[i].y)
                            }
                        drawPath(
                            path,
                            inkColor,
                            style = Stroke(width = STROKE_WIDTH_PX, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = { clearInk() }) {
                Text(text = "清除", fontSize = 14.sp)
            }
        }
        PanelActionRow(
            onBackspace = onBackspace,
            onBackspaceLong = onDeleteLine,
            onEnter = onEnter,
            onClose = onClose,
            onSpace = { onCommit(" ") },
        )
    }
}

/** Assemble the captured strokes into an ML Kit [Ink] (timestamps omitted — accuracy is unaffected). */
private fun buildInk(strokes: List<List<Offset>>): Ink {
    val builder = Ink.builder()
    strokes.filter { it.isNotEmpty() }.forEach { stroke ->
        val strokeBuilder = Ink.Stroke.builder()
        stroke.forEach { strokeBuilder.addPoint(Ink.Point.create(it.x, it.y)) }
        builder.addStroke(strokeBuilder.build())
    }
    return builder.build()
}
