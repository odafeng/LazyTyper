package com.lazytyper.ime.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.lazytyper.ime.config.AppConfig
import com.lazytyper.ime.voice.VoiceUiState

/**
 * The voice-first panel — the app's core value. The big mic button toggles continuous
 * on-device recognition (free, no cloud): tap to start, tap again to stop. While listening
 * it shows a live partial transcript; each final utterance is committed by the service.
 *
 * An "AI 自動整理" switch controls the OPTIONAL Typeless-style auto-polish (default OFF).
 * When ON (and a backend is configured) each final transcript is sent through the AI
 * refiner before being committed, at a tiny per-sentence cost; OFF keeps dictation free.
 *
 * An IME can't request a runtime permission itself, so when RECORD_AUDIO is missing we
 * show a hint pointing at the app's settings screen instead of crashing.
 */
@Composable
fun VoicePanel(
    onRefine: (onDone: () -> Unit) -> Unit,
    voiceState: VoiceUiState,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appConfig = remember { AppConfig(context) }

    val hasMicPermission =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    val listening by voiceState.listening
    val partial by voiceState.partial
    val status by voiceState.status

    var refining by remember { mutableStateOf(false) }
    var autoPolish by remember { mutableStateOf(appConfig.autoPolish) }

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

        // Optional auto-polish toggle. Default OFF = free. Persisted to AppConfig so the
        // service's commit path reads the same flag.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Switch(
                checked = autoPolish,
                onCheckedChange = {
                    autoPolish = it
                    appConfig.autoPolish = it
                },
            )
            Text(
                text =
                    if (autoPolish) {
                        "AI 自動整理：開（每句呼叫 AI、約 US$0.0003）"
                    } else {
                        "AI 自動整理：關（免費）"
                    },
                fontSize = 13.sp,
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
