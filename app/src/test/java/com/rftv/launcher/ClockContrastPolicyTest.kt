package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockContrastPolicyTest {
    @Test
    fun brightPhotoRegionUsesDarkGlassClock() {
        val bright = IntArray(120) { 0xFFFFFFFF.toInt() }
        assertTrue(ClockContrastPolicy.shouldUseDarkText(bright))
    }

    @Test
    fun darkPhotoRegionKeepsLightGlassClock() {
        val dark = IntArray(120) { 0xFF101820.toInt() }
        assertFalse(ClockContrastPolicy.shouldUseDarkText(dark))
    }

    @Test
    fun mixedPhotoRegionDoesNotSwitchOnAverageAlone() {
        val mixed = IntArray(100) { index ->
            if (index < 50) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        }
        assertFalse(ClockContrastPolicy.shouldUseDarkText(mixed))
    }

    @Test
    fun emptySampleFallsBackToLightGlassClock() {
        assertFalse(ClockContrastPolicy.shouldUseDarkText(intArrayOf()))
    }
}
