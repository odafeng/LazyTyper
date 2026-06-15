package com.lazytyper.ime.voice

/**
 * Pure decision for what to do with a FINAL on-device transcript: commit the raw text as
 * is (free, zero cloud cost), or route it through the AI refiner first (Typeless-style
 * cleanup that costs a tiny per-sentence API call).
 *
 * Kept side-effect-free so the cost-safety rule — "polish only when the user opted in AND
 * a backend exists" — is unit-testable without a recogniser or a network.
 */
object AutoPolishDecision {
    /**
     * @param autoPolish user toggle from [com.lazytyper.ime.config.AppConfig.autoPolish].
     * @param backendConfigured [com.lazytyper.ime.config.AppConfig.isConfigured].
     * @return true only when BOTH are set — otherwise the raw transcript is committed.
     */
    fun shouldPolish(
        autoPolish: Boolean,
        backendConfigured: Boolean,
    ): Boolean = autoPolish && backendConfigured
}
