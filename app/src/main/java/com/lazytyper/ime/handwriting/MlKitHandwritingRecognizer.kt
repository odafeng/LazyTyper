package com.lazytyper.ime.handwriting

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * ML Kit Digital Ink implementation. [prepare] resolves the Traditional-Chinese (Taiwan) model and
 * downloads it on first use via [RemoteModelManager]; recognition then runs entirely on-device. The
 * constructor is cheap and does no network work, so building the recogniser eagerly costs nothing
 * until the user actually opens the handwriting panel.
 */
class MlKitHandwritingRecognizer : HandwritingRecognizer {
    private val _state = MutableStateFlow(ModelState.DOWNLOADING)
    override val state: StateFlow<ModelState> = _state.asStateFlow()

    private var recognizer: DigitalInkRecognizer? = null
    private var prepared = false

    override fun prepare() {
        if (prepared) return
        prepared = true
        val identifier = resolveIdentifier()
        if (identifier == null) {
            _state.value = ModelState.UNAVAILABLE
            return
        }
        val model = DigitalInkRecognitionModel.builder(identifier).build()
        recognizer = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build())
        val manager = RemoteModelManager.getInstance()
        manager.isModelDownloaded(model)
            .addOnSuccessListener { downloaded ->
                if (downloaded) _state.value = ModelState.READY else downloadModel(manager, model)
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "handwriting model check failed", e)
                _state.value = ModelState.UNAVAILABLE
            }
    }

    private fun downloadModel(
        manager: RemoteModelManager,
        model: DigitalInkRecognitionModel,
    ) {
        manager.download(model, DownloadConditions.Builder().build())
            .addOnSuccessListener { _state.value = ModelState.READY }
            .addOnFailureListener { e ->
                Log.w(TAG, "handwriting model download failed", e)
                _state.value = ModelState.UNAVAILABLE
            }
    }

    override suspend fun recognize(
        ink: Ink,
        limit: Int,
    ): List<String> {
        val r = recognizer
        if (r == null || _state.value != ModelState.READY) return emptyList()
        val result = runCatching { r.recognize(ink).await() }.getOrNull() ?: return emptyList()
        return HandwritingCandidates.clean(result.candidates.map { it.text }, limit)
    }

    override fun close() {
        recognizer?.close()
        recognizer = null
    }

    /** First recognisable Traditional-Chinese tag: Taiwan Han, then generic Traditional Han, then HK. */
    private fun resolveIdentifier(): DigitalInkRecognitionModelIdentifier? {
        for (tag in TRADITIONAL_TAGS) {
            try {
                DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag)?.let { return it }
            } catch (e: MlKitException) {
                Log.d(TAG, "handwriting tag $tag unavailable", e)
            }
        }
        return null
    }

    private companion object {
        const val TAG = "HandwritingRecognizer"
        val TRADITIONAL_TAGS = listOf("zh-Hani-TW", "zh-Hani", "zh-Hani-HK")
    }
}

/** Await a GMS [Task] without pulling in kotlinx-coroutines-play-services. */
private suspend fun <T> Task<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }
