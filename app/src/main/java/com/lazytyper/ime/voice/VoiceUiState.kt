package com.lazytyper.ime.voice

import androidx.compose.runtime.MutableState

/**
 * Compose-observable view of the on-device voice session, owned by the IME service and
 * read by [com.lazytyper.ime.ui.VoicePanel]. Backed by Compose [MutableState] so the panel
 * recomposes when the (main-thread) recogniser callbacks update it.
 */
class VoiceUiState(
    val listening: MutableState<Boolean>,
    val partial: MutableState<String>,
    val status: MutableState<String>,
)
