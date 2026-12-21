package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedThemeInteractionTest {
    @Test
    fun focusedHomeActionsKeepTheirThemeSurfaceAndText() {
        val dark = RftvDesignSystem.homeWeatherPillColors(true)
        val light = RftvDesignSystem.homeWeatherPillColors(false)
        assertEquals(dark.restingFill, dark.focusedFill)
        assertEquals(dark.restingText, dark.focusedText)
        assertEquals(light.restingFill, light.focusedFill)
        assertEquals(light.restingText, light.focusedText)
        assertTrue(dark.focusedStrokeAlpha > dark.restingStrokeAlpha)
        assertTrue(light.focusedStrokeAlpha > light.restingStrokeAlpha)
    }

    @Test
    fun focusOutlineUsesThemeInkAndLightValues() {
        assertEquals(0xFFE5EAF0.toInt(), RftvDesignSystem.focusOutlineColor(true))
        assertEquals(0xFF303B48.toInt(), RftvDesignSystem.focusOutlineColor(false))
        assertEquals(0xFFFFFFFF.toInt(), RftvDesignSystem.primaryText(true))
        assertEquals(0xFF182330.toInt(), RftvDesignSystem.primaryText(false))
    }
}
