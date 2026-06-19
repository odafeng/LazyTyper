package com.lazytyper.ime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lazytyper.ime.config.AppConfig
import com.lazytyper.ime.ui.theme.AccentTheme
import com.lazytyper.ime.ui.theme.LazyTyperTheme
import com.lazytyper.ime.voice.OnDeviceRefiner
import com.lazytyper.ime.voice.RefineEngine
import com.lazytyper.ime.voice.RefinerProvider

/**
 * Minimal launcher screen that walks the user through enabling + switching to the
 * keyboard (an IME can't do this itself) and granting the mic permission used later
 * by voice input.
 */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // Accent hoisted here so picking a colour re-themes the whole settings screen live.
            var accent by remember { mutableStateOf(AccentTheme.fromName(AppConfig(this).accentName)) }
            LazyTyperTheme(accent = accent) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SettingsScreen(currentAccent = accent, onAccentChange = { accent = it })
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    currentAccent: AccentTheme,
    onAccentChange: (AccentTheme) -> Unit,
) {
    val context = LocalContext.current
    val micLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val appConfig = remember { AppConfig(context) }
    var backendUrl by remember { mutableStateOf(appConfig.backendUrl) }
    var appToken by remember { mutableStateOf(appConfig.appToken) }
    var autoPolish by remember { mutableStateOf(appConfig.autoPolish) }
    var styleLen by remember { mutableStateOf(appConfig.voiceStyle.length) }
    var customWords by remember { mutableStateOf(appConfig.customWords) }

    // The history import runs in a separate Activity; refresh the status each time this screen
    // resumes so it flips from "尚未匯入" to the learned-profile line after a successful import.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) styleLen = appConfig.voiceStyle.length
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Resolve which engine AI 整理 would currently use (on-device probe is async).
    var engine by remember { mutableStateOf<RefineEngine?>(null) }
    LaunchedEffect(backendUrl, appToken) {
        val onDevice = OnDeviceRefiner(context)
        val available =
            try {
                onDevice.isAvailable()
            } finally {
                onDevice.close()
            }
        engine = RefinerProvider.select(available, appConfig.isConfigured)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)

        SectionCard(stringResource(R.string.settings_setup_section)) {
            Button(
                onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_enable))
            }
            Button(
                onClick = {
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showInputMethodPicker()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_switch))
            }
            Button(
                onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_mic))
            }
        }

        SectionCard(stringResource(R.string.settings_personalize_section)) {
            Text(
                text = stringResource(R.string.settings_personalize_hint),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text =
                    if (styleLen > 0) {
                        stringResource(R.string.settings_style_present, styleLen)
                    } else {
                        stringResource(R.string.settings_style_absent)
                    },
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = { context.startActivity(Intent(context, LearnImportActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_import_history))
            }
            if (styleLen > 0) {
                OutlinedButton(
                    onClick = {
                        appConfig.voiceStyle = ""
                        styleLen = 0
                        Toast.makeText(context, R.string.settings_style_cleared, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.settings_style_clear))
                }
            }
        }

        SectionCard(stringResource(R.string.settings_accent_section)) {
            Text(
                text = stringResource(R.string.settings_accent_hint),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentTheme.entries.forEach { theme ->
                    val selected = theme == currentAccent
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(theme.accent)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color =
                                        if (selected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    shape = CircleShape,
                                ).clickable {
                                    appConfig.accentName = theme.name
                                    onAccentChange(theme)
                                },
                    )
                }
            }
            Text(
                text = stringResource(R.string.settings_accent_current, currentAccent.displayName),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        SectionCard(stringResource(R.string.settings_words_section)) {
            Text(
                text = stringResource(R.string.settings_words_hint),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(
                value = customWords,
                onValueChange = { customWords = it },
                label = { Text(stringResource(R.string.settings_words_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    appConfig.customWords = customWords
                    Toast.makeText(context, R.string.settings_words_saved, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_words_save))
            }
        }

        SectionCard(stringResource(R.string.settings_ai_section)) {
            Text(
                text = stringResource(R.string.settings_ai_hint),
                style = MaterialTheme.typography.bodySmall,
            )

            val engineLabel =
                when (engine) {
                    RefineEngine.ON_DEVICE -> stringResource(R.string.settings_ai_engine_on_device)
                    RefineEngine.CLOUD -> stringResource(R.string.settings_ai_engine_cloud)
                    RefineEngine.NONE -> stringResource(R.string.settings_ai_engine_none)
                    null -> stringResource(R.string.settings_ai_engine_checking)
                }
            Text(
                text = stringResource(R.string.settings_ai_engine_status, engineLabel),
                style = MaterialTheme.typography.bodyMedium,
            )

            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                label = { Text(stringResource(R.string.settings_ai_url)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = appToken,
                onValueChange = { appToken = it },
                label = { Text(stringResource(R.string.settings_ai_token)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Switch(
                    checked = autoPolish,
                    onCheckedChange = {
                        autoPolish = it
                        appConfig.autoPolish = it
                    },
                )
                Text(text = stringResource(R.string.settings_auto_polish))
            }

            Button(
                onClick = {
                    appConfig.backendUrl = backendUrl
                    appConfig.appToken = appToken
                    Toast.makeText(context, R.string.settings_ai_saved, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_ai_save))
            }
        }
    }
}

/** A titled, padded Material card grouping one settings section. */
@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
