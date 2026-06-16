package com.lazytyper.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Engine-selection rule: on-device first (free), else cloud-if-configured, else none.
 */
class RefinerProviderTest {
    @Test
    fun `on-device available wins even when cloud is configured`() {
        assertEquals(
            RefineEngine.ON_DEVICE,
            RefinerProvider.select(onDeviceAvailable = true, cloudConfigured = true),
        )
    }

    @Test
    fun `on-device available wins when cloud is not configured`() {
        assertEquals(
            RefineEngine.ON_DEVICE,
            RefinerProvider.select(onDeviceAvailable = true, cloudConfigured = false),
        )
    }

    @Test
    fun `falls back to cloud when on-device unavailable but cloud configured`() {
        assertEquals(
            RefineEngine.CLOUD,
            RefinerProvider.select(onDeviceAvailable = false, cloudConfigured = true),
        )
    }

    @Test
    fun `none when neither on-device nor cloud is available`() {
        assertEquals(
            RefineEngine.NONE,
            RefinerProvider.select(onDeviceAvailable = false, cloudConfigured = false),
        )
    }
}
