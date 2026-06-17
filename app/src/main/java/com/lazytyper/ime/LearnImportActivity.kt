package com.lazytyper.ime

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.lazytyper.ime.config.AppConfig
import com.lazytyper.ime.engine.EngineFactory
import com.lazytyper.ime.learn.StyleProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Imports a block of the user's own past writing (exported chat history, shared or picked as a .txt)
 * and learns from it on-device, in two ways:
 *  1. folds the words + word-pairings into the pinyin engine's [com.lazytyper.ime.engine.UserLexicon]
 *     so typing candidates adapt to the user's vocabulary; and
 *  2. distils a [StyleProfile] saved to [AppConfig.voiceStyle], sent with each voice-refine request
 *     so the cloud model corrects transcripts in the user's own tone.
 *
 * Nothing leaves the device here — the text is read, learned from, and discarded. Launched either by
 * sharing a text file/clip to the app (ACTION_SEND / ACTION_VIEW) or from Settings (file picker).
 */
class LearnImportActivity : ComponentActivity() {
    private val picker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) finish() else importFrom { readUri(uri) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = sharedSource()
        if (source != null) importFrom(source) else picker.launch(arrayOf("text/plain"))
    }

    /** A reader for whatever text the launching intent carried, or null to fall back to the picker. */
    private fun sharedSource(): (() -> String?)? {
        if (intent?.action == android.content.Intent.ACTION_SEND) {
            intent.getStringExtra(android.content.Intent.EXTRA_TEXT)?.let { shared -> return { shared } }
        }
        val uri =
            when (intent?.action) {
                android.content.Intent.ACTION_VIEW -> intent.data
                android.content.Intent.ACTION_SEND ->
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<Uri>(android.content.Intent.EXTRA_STREAM)
                else -> null
            } ?: return null
        return { readUri(uri) }
    }

    private fun readUri(uri: Uri): String? {
        return contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }

    private fun importFrom(read: () -> String?) {
        lifecycleScope.launch {
            val learned =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val text = read()?.take(MAX_CHARS).orEmpty()
                        if (text.isBlank()) return@runCatching 0
                        EngineFactory.create(this@LearnImportActivity).learnText(text)
                        EngineFactory.loadDictionary(this@LearnImportActivity)?.let { dict ->
                            AppConfig(this@LearnImportActivity).voiceStyle = StyleProfile.build(text, dict)
                        }
                        text.length
                    }.getOrDefault(0)
                }
            val msg = if (learned > 0) "已從 $learned 字學習你的用語與語氣 ✅" else "沒有讀到可學習的文字"
            Toast.makeText(this@LearnImportActivity, msg, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private companion object {
        const val MAX_CHARS = 500_000 // cap so a huge export can't OOM the import
    }
}
