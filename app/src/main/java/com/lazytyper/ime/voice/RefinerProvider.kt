package com.lazytyper.ime.voice

/**
 * Which AI engine actually backs "AI 整理" on this device/config.
 */
enum class RefineEngine {
    /** Free, offline on-device GenAI (Gemini Nano via ML Kit). */
    ON_DEVICE,

    /** User's configured cloud backend (paid, online). */
    CLOUD,

    /** Neither available — surface "此裝置無法使用 AI 整理". */
    NONE,
}

/**
 * Picks the text-refinement engine and exposes it as the existing [TextRefiner] seam.
 *
 * Selection rule (on-device FIRST, free):
 *   1. on-device GenAI available        → [RefineEngine.ON_DEVICE]
 *   2. else cloud backend configured    → [RefineEngine.CLOUD]
 *   3. else                              → [RefineEngine.NONE]
 *
 * The pure [select] function is unit-tested; [refiner]/[describe] adapt it to live objects.
 * The on-device availability probe is a suspend lambda so the caller can resolve it off the
 * main thread without this class touching ML Kit directly (keeps it test-friendly).
 */
class RefinerProvider(
    private val onDevice: OnDeviceRefiner?,
    private val cloud: TextRefiner?,
    private val cloudConfigured: Boolean,
) {
    /**
     * Resolves the engine for this call (probing on-device availability once) and returns
     * the matching [TextRefiner]. Returns null when no engine is usable — callers should
     * surface the "device unsupported / not configured" state.
     */
    suspend fun resolve(): Pair<RefineEngine, TextRefiner>? {
        val onDeviceAvailable = onDevice?.isAvailable() ?: false
        return when (select(onDeviceAvailable, cloudConfigured)) {
            RefineEngine.ON_DEVICE -> RefineEngine.ON_DEVICE to onDevice!!
            RefineEngine.CLOUD -> cloud?.let { RefineEngine.CLOUD to it }
            RefineEngine.NONE -> null
        }
    }

    companion object {
        /**
         * Pure engine-selection logic — on-device first, then cloud-if-configured, else none.
         *
         * @param onDeviceAvailable on-device GenAI usable on this device for the content.
         * @param cloudConfigured the user's cloud backend URL + token are both filled in.
         */
        fun select(
            onDeviceAvailable: Boolean,
            cloudConfigured: Boolean,
        ): RefineEngine =
            when {
                onDeviceAvailable -> RefineEngine.ON_DEVICE
                cloudConfigured -> RefineEngine.CLOUD
                else -> RefineEngine.NONE
            }
    }
}
