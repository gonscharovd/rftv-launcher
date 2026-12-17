package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RftvDialogThemePolicyTest {
    @Test
    fun darkModeUsesExistingDarkGlassDialogTheme() {
        assertEquals(R.style.RftvDialogTheme, RftvDialogThemePolicy.styleFor(dark = true))
    }

    @Test
    fun lightModeUsesPorcelainGlassDialogTheme() {
        assertEquals(R.style.RftvDialogThemeLight, RftvDialogThemePolicy.styleFor(dark = false))
    }

    @Test
    fun lightAndDarkModesResolveToDifferentStyles() {
        assertNotEquals(
            RftvDialogThemePolicy.styleFor(dark = true),
            RftvDialogThemePolicy.styleFor(dark = false)
        )
    }
}
