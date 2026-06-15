package com.lazytyper.ime.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPolishDecisionTest {
    @Test
    fun `polishes only when toggle on and backend configured`() {
        assertTrue(AutoPolishDecision.shouldPolish(autoPolish = true, backendConfigured = true))
    }

    @Test
    fun `default off commits raw even with a backend`() {
        assertFalse(AutoPolishDecision.shouldPolish(autoPolish = false, backendConfigured = true))
    }

    @Test
    fun `toggle on but no backend stays free`() {
        assertFalse(AutoPolishDecision.shouldPolish(autoPolish = true, backendConfigured = false))
    }

    @Test
    fun `off and unconfigured commits raw`() {
        assertFalse(AutoPolishDecision.shouldPolish(autoPolish = false, backendConfigured = false))
    }
}
