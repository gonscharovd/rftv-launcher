package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensaverDisplayPolicyTest {
    @Test
    fun unknownModeFallsBackToExistingLauncherBehavior() {
        assertEquals(ScreensaverDisplayPolicy.MODE_LAUNCHER, ScreensaverDisplayPolicy.normalizeMode(null))
        assertEquals(ScreensaverDisplayPolicy.MODE_LAUNCHER, ScreensaverDisplayPolicy.normalizeMode("unknown"))
        assertEquals(ScreensaverDisplayPolicy.MODE_SYSTEM, ScreensaverDisplayPolicy.normalizeMode("system"))
    }

    @Test
    fun manualActivityOnlyRunsForLauncherModeWithoutSelectedRftvDream() {
        assertTrue(ScreensaverDisplayPolicy.shouldLaunchManualActivity("launcher", false))
        assertFalse(ScreensaverDisplayPolicy.shouldLaunchManualActivity("launcher", true))
        assertFalse(ScreensaverDisplayPolicy.shouldLaunchManualActivity("system", false))
        assertFalse(ScreensaverDisplayPolicy.shouldLaunchManualActivity("system", true))
    }

    @Test
    fun brightnessOptionsPreserveTvDefaultAndMapPercentagesToWindowValues() {
        assertEquals(listOf(-1, 10, 50, 100), ScreensaverDisplayPolicy.BRIGHTNESS_OPTIONS)
        assertEquals(-1f, ScreensaverDisplayPolicy.windowBrightness(-1), 0f)
        assertEquals(0.1f, ScreensaverDisplayPolicy.windowBrightness(10), 0.001f)
        assertEquals(0.5f, ScreensaverDisplayPolicy.windowBrightness(50), 0.001f)
        assertEquals(1f, ScreensaverDisplayPolicy.windowBrightness(100), 0f)
        assertEquals(1f, ScreensaverDisplayPolicy.windowBrightness(150), 0f)
    }

    @Test
    fun visualFallbackOnlyForAffectedFirmwareAndDimLevels() {
        assertTrue(ScreensaverDisplayPolicy.dimFallbackAlpha(10, "SaluteTV", "SaluteTV", 28) >
            ScreensaverDisplayPolicy.dimFallbackAlpha(50, "SaluteTV", "SaluteTV", 28))
        assertEquals(0, ScreensaverDisplayPolicy.dimFallbackAlpha(100, "Sber", "", 28))
        assertEquals(0, ScreensaverDisplayPolicy.dimFallbackAlpha(-1, "Sber", "", 28))
        assertEquals(0, ScreensaverDisplayPolicy.dimFallbackAlpha(10, "Sber", "", 33))
        assertEquals(0, ScreensaverDisplayPolicy.dimFallbackAlpha(10, "Other", "", 28))
    }

    @Test
    fun brightnessLabelsAreClear() {
        assertEquals("Как у ТВ", ScreensaverDisplayPolicy.brightnessLabel(-1))
        assertEquals("10%", ScreensaverDisplayPolicy.brightnessLabel(10))
    }
}
