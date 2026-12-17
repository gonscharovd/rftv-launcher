package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockTooltipThemeTest {

    @Test
    fun lightAndDarkThemesResolveToSemanticTooltipColors() {
        val dark = RftvDesignSystem.dockTooltipColors(dark = true)
        val light = RftvDesignSystem.dockTooltipColors(dark = false)

        assertEquals(RftvDesignSystem.ColorTokens.DOCK_TOOLTIP_DARK_FILL, dark.fill)
        assertEquals(RftvDesignSystem.ColorTokens.DOCK_TOOLTIP_DARK_STROKE, dark.stroke)
        assertEquals(RftvDesignSystem.ColorTokens.DOCK_TOOLTIP_DARK_TEXT, dark.text)
        assertEquals(RftvDesignSystem.ColorTokens.DOCK_TOOLTIP_LIGHT_FILL, light.fill)
        assertEquals(RftvDesignSystem.ColorTokens.DOCK_TOOLTIP_LIGHT_STROKE, light.stroke)
        assertEquals(RftvDesignSystem.ColorTokens.DOCK_TOOLTIP_LIGHT_TEXT, light.text)

        assertNotEquals(dark.fill, light.fill)
        assertNotEquals(dark.stroke, light.stroke)
        assertNotEquals(dark.text, light.text)
    }

    @Test
    fun tooltipTextContrastExceedsWcagAaOnExtremeBackdropColors() {
        val backdrops = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())

        listOf(true, false).forEach { dark ->
            val colors = RftvDesignSystem.dockTooltipColors(dark)
            assertEquals("Tooltip text must be opaque", 255, colors.text ushr 24 and 0xFF)

            backdrops.forEach { backdrop ->
                val compositedFill = composite(colors.fill, backdrop)
                val ratio = contrastRatio(colors.text, compositedFill)
                assertTrue(
                    "dark=$dark backdrop=0x${backdrop.toUInt().toString(16)} contrast=$ratio",
                    ratio > 4.5
                )
            }
        }
    }

    private fun composite(foreground: Int, background: Int): Int {
        val alpha = (foreground ushr 24 and 0xFF) / 255.0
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
