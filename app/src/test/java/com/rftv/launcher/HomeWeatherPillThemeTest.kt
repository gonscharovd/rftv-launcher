package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWeatherPillThemeTest {

    @Test
    fun lightAndDarkThemesResolveToDistinctPhotoOverlayTokens() {
        val dark = RftvDesignSystem.homeWeatherPillColors(dark = true)
        val light = RftvDesignSystem.homeWeatherPillColors(dark = false)

        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_DARK_RESTING_FILL, dark.restingFill)
        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_DARK_RESTING_TEXT, dark.restingText)
        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_DARK_FOCUSED_FILL, dark.focusedFill)
        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_DARK_FOCUSED_TEXT, dark.focusedText)
        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_LIGHT_RESTING_FILL, light.restingFill)
        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_LIGHT_RESTING_TEXT, light.restingText)
        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_LIGHT_FOCUSED_FILL, light.focusedFill)
        assertEquals(RftvDesignSystem.ColorTokens.HOME_WEATHER_LIGHT_FOCUSED_TEXT, light.focusedText)

        assertNotEquals(dark.restingFill, light.restingFill)
        assertNotEquals(dark.restingText, light.restingText)
    }

    @Test
    fun restingAndFocusedTextMeetWcagAaOverBrightAndDarkPhotoBackdrops() {
        val backdrops = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())

        listOf(true, false).forEach { dark ->
            val colors = RftvDesignSystem.homeWeatherPillColors(dark)
            assertTrue("resting fill must remain translucent", alpha(colors.restingFill) in 160..240)
            assertTrue("focused fill must remain translucent", alpha(colors.focusedFill) in 160..240)
            assertTrue(colors.restingStrokeAlpha in 0..255)
            assertTrue(colors.focusedStrokeAlpha in 0..255)

            backdrops.forEach { backdrop ->
                // Audit the actual glass layer, not the unreduced token. The home widget
                // uses this minimum because it sits directly on unrestricted photography.
                val resting = RftvDesignSystem.glassFillColor(colors.restingFill, alpha(colors.restingFill))
                val focused = RftvDesignSystem.glassFillColor(colors.focusedFill, alpha(colors.focusedFill))
                assertContrast(colors.restingText, composite(resting, backdrop), dark, "resting")
                assertContrast(colors.focusedText, composite(focused, backdrop), dark, "focused")
            }
        }
    }

    private fun assertContrast(text: Int, surface: Int, dark: Boolean, state: String) {
        val ratio = contrastRatio(text, surface)
        assertTrue(
            "dark=$dark state=$state surface=0x${Integer.toHexString(surface)} contrast=$ratio",
            ratio >= 4.5
        )
    }

    private fun alpha(color: Int): Int = color ushr 24 and 0xFF

    private fun composite(foreground: Int, background: Int): Int {
        val alpha = alpha(foreground) / 255.0
        fun channel(shift: Int): Int {
            val foregroundChannel = foreground ushr shift and 0xFF
            val backgroundChannel = background ushr shift and 0xFF
            return (foregroundChannel * alpha + backgroundChannel * (1.0 - alpha)).toInt()
        }
        return 0xFF000000.toInt() or
            (channel(16) shl 16) or
            (channel(8) shl 8) or
            channel(0)
    }

    private fun contrastRatio(first: Int, second: Int): Double {
        val firstLuminance = luminance(first)
        val secondLuminance = luminance(second)
        return (maxOf(firstLuminance, secondLuminance) + 0.05) /
            (minOf(firstLuminance, secondLuminance) + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun linear(channel: Int): Double {
            val value = channel / 255.0
            return if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        val red = linear(color ushr 16 and 0xFF)
        val green = linear(color ushr 8 and 0xFF)
        val blue = linear(color and 0xFF)
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }
}
