package com.lazytyper.ime.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.lazytyper.ime.voice.VoiceUiState

/**
 * The voice-first panel — the app's core value. The big mic button toggles continuous
 * on-device recognition (free, no cloud): tap to start, tap again to stop. While listening
 * it shows a live partial transcript; each final utterance is committed by the service.
 *
 * A row of always-tappable punctuation keys (，。！？…) plus 換行/空格/⌫ editing keys let the
 * user fix text without leaving the voice screen.
 *
 * AI auto-clean is always on (Typeless-style): the service routes every final transcript through
 * the cloud refiner — there is no toggle. This panel only shows that it's enabled.
 *
 * An IME can't request a runtime permission itself, so when RECORD_AUDIO is missing we
 * show a hint pointing at the app's settings screen instead of crashing.
 */
@Composable
fun VoicePanel(
    onCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEnter: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
    voiceState: VoiceUiState,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val hasMicPermission =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    val listening by voiceState.listening
    val partial by voiceState.partial
    val status by voiceState.status

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        if (!hasMicPermission) {
            Text(
                text = "請先到 LazyTyper App 設定頁授權麥克風權限",
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            MicButton(
                listening = listening,
                onClick = { if (listening) onStopListening() else onStartListening() },
            )

            Text(
                text = partial.ifEmpty { status },
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Frequently-used emoji, one tap to send.
        TapRow(items = listOf("😂", "☺️", "😏", "🤭"), fontSize = 24.sp, onCommit = onCommit)

        // Always-available punctuation, committed straight into the field.
        TapRow(items = listOf("，", "。", "！", "？", "…"), fontSize = 22.sp, onCommit = onCommit)

        // Basic editing keys + the 😀 / 符 keys (emoji panel / full punctuation grid), so voice
        // dictation can reach the same emoji/punctuation panels as the other keyboards.
        VoiceActionRow(
            onSpace = { onCommit(" ") },
            onEnter = onEnter,
            onBackspace = onBackspace,
            onDeleteLine = onDeleteLine,
            onEmoji = onEmoji,
            onPunctuationPanel = onPunctuationPanel,
        )
    }
}

@Composable
private fun TapRow(
    items: List<String>,
    fontSize: androidx.compose.ui.unit.TextUnit,
    onCommit: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (item in items) {
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onCommit(item) }
                        .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item,
                    fontSize = fontSize,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun VoiceActionRow(
    onSpace: () -> Unit,
    onEnter: () -> Unit,
    onBackspace: () -> Unit,
    onDeleteLine: () -> Unit,
    onEmoji: () -> Unit,
    onPunctuationPanel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EmojiKey(onEmoji = onEmoji, weight = 1.2f)
        SymbolKey(onPunctuationPanel = onPunctuationPanel, weight = 1.2f)
        // Slim contentPadding + no wrapping: the row gained keys, and the Button default 24.dp
        // side padding was squeezing "換行" onto two lines.
        Button(
            onClick = onEnter,
            modifier = Modifier.weight(2f).height(48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            Text(text = "換行", fontSize = 16.sp, maxLines = 1, softWrap = false)
        }
        Button(
            onClick = onSpace,
            modifier = Modifier.weight(3f).height(48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            Text(text = "空格", fontSize = 16.sp, maxLines = 1, softWrap = false)
        }
        // Long-press ⌫ deletes the whole line, matching the other panels.
        LongPressKey(
            onClick = onBackspace,
            onLongClick = onDeleteLine,
            filled = true,
            modifier = Modifier.weight(1f),
        ) {
            Text(text = "⌫", fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun MicButton(
    listening: Boolean,
    onClick: () -> Unit,
) {
    // While recording, pulse the button red (no "recording" text — this is the only cue).
    val pulse = rememberInfiniteTransition(label = "mic")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "alpha",
    )
    val background =
        if (listening) {
            MaterialTheme.colorScheme.error.copy(alpha = alpha)
        } else {
            MaterialTheme.colorScheme.tertiary
        }
    val iconColor =
        if (listening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onTertiary
    Box(
        modifier =
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(background)
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MicGlyph(color = iconColor, modifier = Modifier.size(42.dp))
    }
}

/** A clean vector microphone (capsule body + cradle arc + stem + base), drawn instead of an emoji. */
@Composable
private fun MicGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val stroke = w * 0.085f

        // Mic body — a filled capsule near the top.
        val bodyW = w * 0.34f
        val bodyH = h * 0.46f
        val bodyTop = h * 0.08f
        drawRoundRect(
            color = color,
            topLeft = Offset(cx - bodyW / 2f, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(bodyW / 2f, bodyW / 2f),
        )

        // Cradle — a U-shaped arc hugging the lower half of the body.
        val r = w * 0.26f
        val cradleCy = bodyTop + bodyH * 0.6f
        drawArc(
            color = color,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(cx - r, cradleCy - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        // Stem + base.
        val baseY = h * 0.9f
        drawLine(color, Offset(cx, cradleCy + r), Offset(cx, baseY), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(
            color,
            Offset(cx - w * 0.17f, baseY),
            Offset(cx + w * 0.17f, baseY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
