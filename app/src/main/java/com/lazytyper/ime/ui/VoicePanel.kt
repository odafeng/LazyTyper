package com.lazytyper.ime.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.lazytyper.ime.voice.VoicePipeline
import kotlinx.coroutines.launch

/**
 * The voice-first panel — the app's core value. A big mic button toggles a "listening"
 * UI state and runs the [VoicePipeline]; any refined transcript is committed via
 * [onCommit]. The pipeline is NoOp today (capture → ASR → refine are placeholders), so
 * this path compiles and is wired but produces no text until a cloud-voice agent plugs
 * in real seams.
 *
 * An IME can't request a runtime permission itself, so when RECORD_AUDIO is missing we
 * show a hint pointing at the app's settings screen instead of crashing.
 */
@Composable
fun VoicePanel(
    onCommit: (String) -> Unit,
    onRefine: (onDone: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    pipeline: VoicePipeline = remember { VoicePipeline() },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val hasMicPermission =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    var listening by remember { mutableStateOf(false) }
    var refining by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("點擊麥克風開始說話") }

    Column(
        modifier = modifier.fillMaxWidth().height(200.dp).padding(16.dp),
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
                onClick = {
                    if (listening) return@MicButton
                    listening = true
                    status = "聆聽中…"
                    scope.launch {
                        val text = pipeline.listen()
                        listening = false
                        if (text.isNotEmpty()) {
                            onCommit(text)
                            status = "已輸入"
                        } else {
                            // NoOp pipeline: cloud voice 尚未設定。
                            status = "語音辨識尚未設定"
                        }
                    }
                },
            )

            Text(
                text = status,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // AI 潤飾 works on whatever is already in the field, so it stays available even
        // without the mic permission.
        Button(
            onClick = {
                if (refining) return@Button
                refining = true
                onRefine { refining = false }
            },
        ) {
            Text(
                text = if (refining) "整理中…" else "✨ AI 潤飾",
                fontSize = 16.sp,
            )
        }
    }
}

@Composable
private fun MicButton(
    listening: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(
                    if (listening) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                ).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "🎤", fontSize = 40.sp)
    }
}
