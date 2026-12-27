package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RftvControlIconTintPolicyTest {
    @Test
    fun controlCenterAndSettingsUseDistinctNativeIcons() {
        val kinds = listOf("wifi", "bluetooth", "theme", "memory", "clock", "settings",
            "tv", "input", "weather", "apps", "info")
        assertEquals(kinds.size, kinds.map(RftvIconResources::control).toSet().size)
        assertEquals(R.drawable.lucide_settings, RftvIconResources.control("settings"))
        assertEquals(R.drawable.lucide_layout_grid, RftvIconResources.control("apps"))
        assertEquals(R.drawable.lucide_info, RftvIconResources.control("info"))
        assertEquals(RftvDesignSystem.primaryText(true), RftvDesignSystem.controlCenterFocusedText(true))
        assertEquals(RftvDesignSystem.primaryText(false), RftvDesignSystem.controlCenterFocusedText(false))
    }

    @Test
    fun weatherUsesTheCorrectWmoGlyphAndNoObservationFallback() {
        val groups = mapOf(
            R.drawable.lucide_sun to listOf(0, 1),
            R.drawable.lucide_cloud_sun to listOf(null, 2),
            R.drawable.lucide_cloud to listOf(3, -1, 999),
            R.drawable.lucide_cloud_fog to listOf(45, 48),
            R.drawable.lucide_cloud_drizzle to listOf(51, 53, 55, 56, 57),
            R.drawable.lucide_cloud_rain to listOf(61, 63, 65, 66, 67, 80, 81, 82),
            R.drawable.lucide_cloud_snow to listOf(71, 73, 75, 77, 85, 86),
            R.drawable.lucide_cloud_lightning to listOf(95, 96, 99)
        )
        assertEquals(8, groups.size)
        groups.forEach { (expected, codes) ->
            codes.forEach { assertEquals("WMO $it", expected, RftvIconResources.weather(it)) }
        }
        assertNotEquals(RftvIconResources.weather(0), RftvIconResources.weather(63))
    }
}
