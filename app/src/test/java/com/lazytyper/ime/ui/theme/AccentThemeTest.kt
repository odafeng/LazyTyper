package com.lazytyper.ime.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class AccentThemeTest {
    @Test
    fun `fromName round-trips a stored preset`() {
        for (theme in AccentTheme.entries) {
            assertEquals(theme, AccentTheme.fromName(theme.name))
        }
    }

    @Test
    fun `fromName falls back to gold for empty or unknown names`() {
        assertEquals(AccentTheme.GOLD, AccentTheme.fromName(""))
        assertEquals(AccentTheme.GOLD, AccentTheme.fromName(null))
        assertEquals(AccentTheme.GOLD, AccentTheme.fromName("NOT_A_THEME"))
    }
}
