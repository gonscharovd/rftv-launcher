package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RftvDesignSystemTest {

    @Test
    fun layoutTokensStayWithinUsableTvRanges() {
        assertTrue(RftvDesignSystem.Spacing.XXS > 0)
        assertTrue(RftvDesignSystem.Spacing.XXL > RftvDesignSystem.Spacing.XL)
        assertTrue(RftvDesignSystem.Radius.CONTROL > 0)
        assertTrue(RftvDesignSystem.Radius.DOCK > RftvDesignSystem.Radius.CARD)
        assertTrue(RftvDesignSystem.Size.HOME_CLOCK_TEXT_SP in 38f..48f)
        assertTrue(RftvDesignSystem.Size.HOME_DATE_TEXT_SP in 14f..18f)
        assertTrue(RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT in 60..72)
        assertEquals(4, RftvDesignSystem.Grid.APP_CATALOG_COLUMNS)
        assertEquals(56, RftvDesignSystem.Size.CATALOG_APP_ICON)
        assertEquals(RftvDesignSystem.Radius.DOCK_TILE, RftvDesignSystem.Radius.APP_ICON)
        assertEquals(3, RftvDesignSystem.Size.APP_ICON_FRAME_INSET)
        assertEquals(2, RftvDesignSystem.Size.APP_ICON_FOCUS_STROKE)
        assertEquals(0xFF303B48.toInt(), RftvDesignSystem.ColorTokens.APP_ICON_LIGHT_FOCUS_STROKE)
        assertEquals(0xFFE5EAF0.toInt(), RftvDesignSystem.focusOutlineColor(true))
        assertEquals(0xFF303B48.toInt(), RftvDesignSystem.focusOutlineColor(false))
        assertEquals(2, RftvDesignSystem.Size.FOCUS_OUTLINE_STROKE)
        assertEquals(100, RftvDesignSystem.Size.CATALOG_APP_TILE_HEIGHT)
        assertEquals(12f, RftvDesignSystem.Size.CATALOG_APP_LABEL_SP, 0f)
        assertTrue(RftvDesignSystem.Size.CATALOG_PANEL_HEIGHT_FRACTION in 0.92f..0.96f)
        assertTrue(RftvDesignSystem.Size.CATALOG_PANEL_WIDTH_FRACTION in 0.48f..0.56f)
        assertEquals(0, RftvDesignSystem.Spacing.DOCK_TILE_GAP)
        assertTrue(RftvDesignSystem.Spacing.HOME_CLOCK_DATE_GAP in 12..24)
        assertTrue(RftvDesignSystem.Size.DOCK_ICON < RftvDesignSystem.Size.DOCK_TILE_WIDTH)
        assertTrue(RftvDesignSystem.Spacing.HOME_DOCK_HORIZONTAL_INSET > RftvDesignSystem.Spacing.HOME_ACTION_GAP)
        assertTrue(RftvDesignSystem.Size.HOME_WALLPAPER_BUTTON_HEIGHT in 40..56)
        assertTrue(RftvDesignSystem.Size.DOCK_TILE_PADDING_HORIZONTAL > 0)
        assertTrue(RftvDesignSystem.Size.DOCK_TILE_PADDING_TOP > 0)
        assertTrue(RftvDesignSystem.Size.DOCK_TILE_PADDING_BOTTOM > 0)
        assertTrue(RftvDesignSystem.Size.EMPTY_DOCK_HEIGHT > RftvDesignSystem.Size.DOCK_TILE_HEIGHT / 2)
        assertTrue(RftvDesignSystem.Size.EMPTY_DOCK_TEXT_SP in 12f..18f)
        assertTrue(RftvDesignSystem.Size.HOME_DATE_LEFT_PADDING >= 0)
        assertTrue(RftvDesignSystem.Spacing.DOCK_TILE_HORIZONTAL_MARGIN in 0..8)
        assertTrue(RftvDesignSystem.Size.PANEL_WIDTH_FRACTION in 0.84f..0.92f)
        assertTrue(RftvDesignSystem.Size.SETTINGS_SIDEBAR_WIDTH_FRACTION in 0.20f..0.32f)
        assertTrue(RftvDesignSystem.Size.SETTINGS_PANEL_WIDTH_FRACTION in 0.88f..0.96f)
        assertTrue(RftvDesignSystem.Size.SETTINGS_PANEL_HEIGHT_FRACTION in 0.82f..0.94f)
        assertEquals(62, RftvDesignSystem.Size.SETTINGS_NAV_ITEM_HEIGHT)
        assertEquals(300, RftvDesignSystem.settingsSidebarWidthDp(853))
        assertEquals(353, RftvDesignSystem.settingsSidebarWidthDp(1177))
        assertEquals(360, RftvDesignSystem.settingsSidebarWidthDp(1920))
        assertEquals(300, RftvDesignSystem.settingsSidebarWidthDp(960, 50))
        assertEquals(300, RftvDesignSystem.settingsSidebarWidthDp(960, 75))
        assertEquals(300, RftvDesignSystem.settingsSidebarWidthDp(960, 100))
        assertEquals(240, RftvDesignSystem.settingsSidebarWidthDp(960, 125))
        assertEquals(288, RftvDesignSystem.settingsSidebarWidthDp(1920, 125))
        assertEquals(32, RftvDesignSystem.settingsNavigationChromeDp(40, 125))
        assertEquals(40, RftvDesignSystem.settingsNavigationChromeDp(40, 50))
    }

    @Test
    fun focusAndSurfaceMotionAreBounded() {
        assertTrue(RftvDesignSystem.Size.FOCUS_SCALE > 1f)
        assertTrue(RftvDesignSystem.Size.FOCUS_SCALE <= 1.1f)
        assertTrue(RftvDesignSystem.Size.DOCK_FOCUS_SCALE > 1f)
        assertTrue(RftvDesignSystem.Size.DOCK_FOCUS_SCALE <= 1.18f)
        assertTrue(RftvDesignSystem.Radius.DOCK_TILE > 0)
        assertTrue(RftvDesignSystem.GlassAlpha.DOCK_TILE_RESTING < RftvDesignSystem.GlassAlpha.DOCK_TILE_FOCUSED)
        assertTrue(RftvDesignSystem.GlassAlpha.DOCK_TILE_FOCUSED <= 255)
        assertTrue(RftvDesignSystem.GlassAlpha.DOCK_SURFACE in 0..255)
        assertTrue(RftvDesignSystem.GlassAlpha.CARD_SURFACE in 0..255)
        assertTrue(RftvDesignSystem.GlassAlpha.DOCK_SURFACE < RftvDesignSystem.GlassAlpha.CARD_SURFACE)
        assertTrue(RftvDesignSystem.GlassAlpha.SURFACE_STROKE in 0..255)
        assertTrue(RftvDesignSystem.GlassAlpha.PANEL_STROKE in 0..255)
        assertTrue(RftvDesignSystem.GlassAlpha.SELECTED_RESTING_FLOOR in 0..255)
        assertTrue(RftvDesignSystem.Motion.FOCUS_DURATION_MS in 80L..250L)
        assertTrue(RftvDesignSystem.Motion.HOME_FADE_DURATION_MS > 0L)
        assertTrue(RftvDesignSystem.Motion.DOCK_REVEAL_DURATION_MS in 100L..250L)
        assertTrue(RftvDesignSystem.Motion.SECONDARY_REVEAL_DURATION_MS in 100L..300L)
    }

    @Test
    fun controlCenterAndScreensaverTokensStayWithinTvFriendlyRanges() {
        assertTrue(RftvDesignSystem.Radius.CONTROL_CENTER_PANEL >= 24)
        assertEquals(56, RftvDesignSystem.Size.DOCK_TILE_SIZE)
        assertEquals(68, RftvDesignSystem.Size.DOCK_TILE_WIDTH)
        assertEquals(26, RftvDesignSystem.Size.DOCK_ICON)
        assertEquals(293, RftvDesignSystem.Size.CONTROL_CENTER_PANEL_WIDTH)
        assertTrue(RftvDesignSystem.Size.CONTROL_CENTER_TILE_TITLE_SP >= 14f)
        assertTrue(RftvDesignSystem.Size.CONTROL_CENTER_TILE_SUBTITLE_SP >= 12f)
        assertTrue(RftvDesignSystem.Size.CARD_BODY_SP >= 14f)
        assertEquals(307, RftvDesignSystem.controlCenterWidthDp(853))
        assertEquals(293, RftvDesignSystem.controlCenterWidthDp(720))
        assertEquals(400, RftvDesignSystem.controlCenterWidthDp(1920))
        assertTrue(RftvDesignSystem.Radius.CONTROL_CENTER_TILE >= 24)
        assertTrue(RftvDesignSystem.Size.CONTROL_CENTER_WIDTH_FRACTION in 0.34f..0.42f)
        assertTrue(RftvDesignSystem.Size.CONTROL_CENTER_HEIGHT_FRACTION in 0.85f..0.96f)
        assertTrue(RftvDesignSystem.Size.CONTROL_CENTER_TILE_HEIGHT in 64..88)
        assertEquals(293, RftvDesignSystem.Size.CONTROL_CENTER_PANEL_WIDTH)
        assertEquals(11, RftvDesignSystem.Spacing.CONTROL_CENTER_COLUMN_GAP)
        assertEquals(66, RftvDesignSystem.Size.CONTROL_CENTER_COMPACT_TILE_HEIGHT)
        assertEquals(28, RftvDesignSystem.Size.CONTROL_CENTER_TILE_ICON_SIZE)
        assertEquals(8, RftvDesignSystem.Size.CONTROL_CENTER_TILE_BOTTOM_GAP)
        assertTrue(RftvDesignSystem.Size.CONTROL_CENTER_FOCUS_SCALE > 1f)
        assertTrue(RftvDesignSystem.Motion.CONTROL_CENTER_REVEAL_DURATION_MS in 120L..300L)
        assertTrue(RftvDesignSystem.GlassAlpha.CONTROL_CENTER_TILE_RESTING in 0..255)
        assertTrue(RftvDesignSystem.GlassAlpha.CONTROL_CENTER_TILE_FOCUSED in 0..255)
        assertTrue(RftvDesignSystem.Size.SCREENSAVER_CLOCK_TEXT_SP in 52f..72f)
        assertTrue(RftvDesignSystem.Size.SCREENSAVER_HINT_TEXT_SP in 12f..18f)
    }

    @Test
    fun sharedGlassMaterialsUseCentralizedBoundedTokens() {
        val restingDock = RftvDesignSystem.ColorTokens.DOCK_SURFACE
        val focusedDock = RftvDesignSystem.ColorTokens.DOCK_TILE_FOCUSED
        val restingInteractive = RftvDesignSystem.ColorTokens.INTERACTIVE_RESTING_TOP
        val focusedInteractive = RftvDesignSystem.ColorTokens.INTERACTIVE_FOCUSED_TOP

        assertEquals(0xAA, restingDock ushr 24 and 0xFF)
        assertTrue((focusedDock ushr 24 and 0xFF) > (restingDock ushr 24 and 0xFF))
        assertTrue((restingInteractive ushr 24 and 0xFF) < (focusedInteractive ushr 24 and 0xFF))
        assertEquals(23, RftvDesignSystem.Radius.DOCK_SURFACE)
        assertEquals(7, RftvDesignSystem.Radius.SETTINGS_NAV_ICON)
        assertEquals(0x86, RftvDesignSystem.ColorTokens.DOCK_SURFACE_STROKE ushr 24 and 0xFF)
        assertEquals(0x86, RftvDesignSystem.ColorTokens.INTERACTIVE_RESTING_STROKE_DARK ushr 24 and 0xFF)
        assertEquals(0x80, RftvDesignSystem.ColorTokens.INTERACTIVE_RESTING_STROKE_LIGHT ushr 24 and 0xFF)
        assertEquals(0x86, RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_RESTING_STROKE_DARK ushr 24 and 0xFF)
        assertEquals(0x80, RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_RESTING_STROKE_LIGHT ushr 24 and 0xFF)
        assertEquals(0x48, RftvDesignSystem.ColorTokens.GLASS_HIGHLIGHT_TOP ushr 24 and 0xFF)
        assertEquals(RftvDesignSystem.GlassAlpha.OPACITY_DIVISOR, 4)
        assertEquals(0x12, RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.GLASS_HIGHLIGHT_TOP) ushr 24 and 0xFF)
        assertEquals(0x08, RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.GLASS_HIGHLIGHT_MIDDLE) ushr 24 and 0xFF)
        assertEquals(0x20, RftvDesignSystem.ColorTokens.GLASS_HIGHLIGHT_MIDDLE ushr 24 and 0xFF)
        assertTrue((RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.PANEL_SURFACE) ushr 24 and 0xFF) in 40..45)
        assertTrue((RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.SETTINGS_SHELL_START) ushr 24 and 0xFF) in 44..47)
        assertTrue((RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.CONTROL_CENTER_GRADIENT_START) ushr 24 and 0xFF) in 42..45)
        assertEquals(0x00, RftvDesignSystem.ColorTokens.GLASS_HIGHLIGHT_BOTTOM ushr 24 and 0xFF)
    }

    @Test
    fun tvDesignGridKeepsProportionsAcrossDisplayResolutionsAndDensities() {
        assertEquals(2f, RftvDesignSystem.designScalePx(1920, 1080), 0.001f)
        assertEquals(1280f / 960f, RftvDesignSystem.designScalePx(1280, 720), 0.001f)
        assertEquals(4f, RftvDesignSystem.designScalePx(3840, 2160), 0.001f)
        assertEquals(960, RftvDesignSystem.designScreenWidthUnits(1920, 1080))
        assertEquals(540, (720 / RftvDesignSystem.designScalePx(1280, 720)).toInt())
        assertEquals(16f, RftvDesignSystem.scaledSp(16f, 2f, 2f), 0.001f)
        assertEquals(32f, RftvDesignSystem.scaledSp(16f, 2f, 1f), 0.001f)
    }

    @Test
    fun selectedStateUsesSubtleFillInsteadOfFocusOutline() {
        assertEquals(0x3A, RftvDesignSystem.selectedSurfaceFill(true) ushr 24 and 0xFF)
        assertEquals(0x28, RftvDesignSystem.selectedSurfaceFill(false) ushr 24 and 0xFF)
        assertEquals(0x0E, RftvDesignSystem.reduceAlpha(RftvDesignSystem.selectedSurfaceFill(true)) ushr 24 and 0xFF)
        assertEquals(0x0A, RftvDesignSystem.reduceAlpha(RftvDesignSystem.selectedSurfaceFill(false)) ushr 24 and 0xFF)
    }

    @Test
    fun navigationAndBackdropColorsUseSemanticRoles() {
        assertEquals(RftvDesignSystem.primaryText(true),
            RftvDesignSystem.settingsNavigationTextColor(true, true, false, icon = true))
        assertEquals(RftvDesignSystem.ColorTokens.SETTINGS_NAV_SELECTED_TEXT,
            RftvDesignSystem.settingsNavigationTextColor(true, false, true, icon = false))
        assertEquals(RftvDesignSystem.ColorTokens.SETTINGS_NAV_LABEL_RESTING_TEXT,
            RftvDesignSystem.settingsNavigationTextColor(true, false, false, icon = false))
        assertEquals(RftvDesignSystem.primaryText(false),
            RftvDesignSystem.settingsNavigationTextColor(false, false, false, icon = true))
        assertEquals(RftvDesignSystem.primaryText(false),
            RftvDesignSystem.settingsNavigationTextColor(false, false, true, icon = false))
    }

    @Test
    fun semanticRiskColorsRemainDistinct() {
        assertTrue(RftvDesignSystem.ColorTokens.RISK_CRITICAL != RftvDesignSystem.ColorTokens.RISK_REVIEW)
        assertEquals(-1, RftvDesignSystem.ColorTokens.TEXT_PRIMARY)
    }
    @Test
    fun typographyUsesCentralizedTvReadableTokens() {
        val sizes = listOf(
            RftvDesignSystem.Size.TOOLTIP_TEXT_SP,
            RftvDesignSystem.Size.DOCK_ACTION_GLYPH_TEXT_SP,
            RftvDesignSystem.Size.WEATHER_DETAIL_TITLE_SP,
            RftvDesignSystem.Size.DIAGNOSTICS_RECORD_TITLE_SP,
            RftvDesignSystem.Size.DIAGNOSTICS_BODY_SP,
            RftvDesignSystem.Size.OTA_STATUS_SP,
            RftvDesignSystem.Size.SETTINGS_NAV_LABEL_SP,
            RftvDesignSystem.Size.CATALOG_APP_LABEL_SP,
            RftvDesignSystem.Size.WALLPAPER_CHIP_LABEL_SP,
            RftvDesignSystem.Size.WALLPAPER_INDEX_SP,
            RftvDesignSystem.Size.APP_SEARCH_TEXT_SP,
            RftvDesignSystem.Size.TV_PACKAGE_TITLE_SP,
            RftvDesignSystem.Size.TV_PACKAGE_DETAIL_SP
        )
        assertTrue(sizes.all { it in 10f..26f })
        assertEquals(12.5f, RftvDesignSystem.Size.TOOLTIP_TEXT_SP, 0f)
        assertEquals(25f, RftvDesignSystem.Size.WEATHER_DETAIL_TITLE_SP, 0f)
    }

    @Test
    fun sharedGlassPaletteAndWidgetGeometryStayConsistentAcrossThemes() {
        assertEquals(
            RftvDesignSystem.ColorTokens.DOCK_SURFACE,
            RftvDesignSystem.ColorTokens.HOME_WEATHER_DARK_RESTING_FILL
        )
        assertEquals(
            RftvDesignSystem.ColorTokens.LIGHT_DOCK_SURFACE,
            RftvDesignSystem.ColorTokens.HOME_WEATHER_LIGHT_RESTING_FILL
        )
        assertEquals(
            RftvDesignSystem.ColorTokens.DOCK_SURFACE ushr 24 and 0xFF,
            RftvDesignSystem.ColorTokens.CONTROL_CENTER_TILE_START ushr 24 and 0xFF
        )
        assertEquals(
            RftvDesignSystem.ColorTokens.LIGHT_DOCK_SURFACE ushr 24 and 0xFF,
            RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_TILE_START ushr 24 and 0xFF
        )
        assertEquals(
            RftvDesignSystem.ColorTokens.DOCK_SURFACE_STROKE ushr 24 and 0xFF,
            RftvDesignSystem.ColorTokens.HOME_WEATHER_DARK_RESTING_STROKE_ALPHA
        )
        assertEquals(
            RftvDesignSystem.ColorTokens.LIGHT_DOCK_STROKE ushr 24 and 0xFF,
            RftvDesignSystem.ColorTokens.HOME_WEATHER_LIGHT_RESTING_STROKE_ALPHA
        )
        assertEquals(
            RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT,
            RftvDesignSystem.Size.CONTROL_CENTER_COMPACT_TILE_HEIGHT
        )
        assertEquals(66, RftvDesignSystem.Size.HOME_TOP_WIDGET_HEIGHT)
        assertEquals(0xA8, RftvDesignSystem.ColorTokens.LIGHT_DOCK_SURFACE ushr 24 and 0xFF)
        assertTrue(
            (RftvDesignSystem.ColorTokens.DOCK_SURFACE ushr 24 and 0xFF) in 150..190
        )
    }

    @Test
    fun launcherScaleIsBoundedAndUsesPercentageSteps() {
        assertEquals(listOf(50, 75, 100, 125), RftvDesignSystem.LAUNCHER_SCALE_OPTIONS)
        for (percent in RftvDesignSystem.LAUNCHER_SCALE_OPTIONS) {
            assertEquals(percent / 100f, RftvDesignSystem.launcherScaleFactor(percent), 0.001f)
        }
        for (legacy in listOf(90, 95, 100, 105, 110)) {
            assertEquals(100, RftvDesignSystem.normalizeLauncherScalePercent(legacy))
        }
        assertEquals(75, RftvDesignSystem.normalizeLauncherScalePercent(80))
        assertEquals(50, RftvDesignSystem.normalizeLauncherScalePercent(Int.MIN_VALUE))
        assertEquals(125, RftvDesignSystem.normalizeLauncherScalePercent(Int.MAX_VALUE))
        RftvDesignSystem.setLauncherScalePercent(200)
        assertEquals(125, RftvDesignSystem.launcherScalePercent())
        RftvDesignSystem.setLauncherScalePercent(0)
        assertEquals(50, RftvDesignSystem.launcherScalePercent())
        RftvDesignSystem.setLauncherScalePercent(100)
    }

    @Test
    fun scaledDockWidthCannotOverflowAt125PercentEvenWithManyFavorites() {
        for ((width, height) in listOf(1920 to 1080, 1280 to 720)) {
            for (percent in RftvDesignSystem.LAUNCHER_SCALE_OPTIONS) {
                val available = RftvDesignSystem.scaledScreenWidthUnits(width, height, percent)
                val dockWidth = DockWidthPolicy.widthDp(50, available, 100)
                val actual = dockWidth * RftvDesignSystem.designScalePx(width, height) *
                    RftvDesignSystem.launcherScaleFactor(percent)
                assertTrue("Dock width $actual must fit in $width at $percent%", actual < width)
            }
        }
    }

    @Test
    fun readableLightTextPanelsRetainContrastOnEvenABlackWallpaper() {
        fun channel(color: Int, shift: Int) = color ushr shift and 0xFF
        fun relativeLuminance(color: Int): Double {
            fun linear(value: Int): Double {
                val srgb = value / 255.0
                return if (srgb <= 0.04045) srgb / 12.92
                    else Math.pow((srgb + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * linear(channel(color, 16)) +
                0.7152 * linear(channel(color, 8)) + 0.0722 * linear(channel(color, 0))
        }
        fun overBlack(color: Int): Int {
            val a = channel(color, 24)
            fun composite(shift: Int) = (channel(color, shift) * a + 127) / 255
            return (0xFF shl 24) or (composite(16) shl 16) or (composite(8) shl 8) or composite(0)
        }
        val tokens = RftvDesignSystem.ColorTokens
        val lightFills = listOf(tokens.LIGHT_SETTINGS_SHELL_START, tokens.LIGHT_SETTINGS_SHELL_END,
            tokens.LIGHT_PANEL_SURFACE, RftvDesignSystem.readableDockFill(false), tokens.LIGHT_PANEL_GRADIENT_START)
        for (raw in lightFills) {
            val fill = RftvDesignSystem.glassFillColor(raw, tokens.LIGHT_READABLE_PANEL_ALPHA)
            assertTrue(channel(fill, 24) in 200..254)
            for (text in listOf(RftvDesignSystem.primaryText(false), RftvDesignSystem.secondaryText(false))) {
                val contrast = (relativeLuminance(overBlack(fill)) + 0.05) / (relativeLuminance(text) + 0.05)
                assertTrue("Text-heavy light panel must retain at least 4.5:1 contrast over black: $contrast", contrast >= 4.5)
            }
        }
        assertEquals(RftvDesignSystem.reduceAlpha(tokens.SETTINGS_SHELL_START),
            RftvDesignSystem.glassFillColor(tokens.SETTINGS_SHELL_START))
        assertEquals(RftvDesignSystem.reduceAlpha(tokens.LIGHT_DOCK_SURFACE),
            RftvDesignSystem.glassFillColor(tokens.LIGHT_DOCK_SURFACE))
        val dock = RftvDesignSystem.glassFillColor(RftvDesignSystem.readableDockFill(false), RftvDesignSystem.dockReadableAlpha(false))
        assertTrue(channel(dock, 24) >= 200)
        assertEquals(0xAA, RftvDesignSystem.dockReadableAlpha(true))
        assertEquals(0, channel(RftvDesignSystem.glassFillColor(0, tokens.LIGHT_READABLE_PANEL_ALPHA), 24))
    }

    @Test
    fun darkTextPanelsKeepContrastOverWhiteWallpaperAndSpecularHighlight() {
        fun channel(color: Int, shift: Int) = color ushr shift and 0xFF
        fun over(foreground: Int, background: Int): Int {
            val a = channel(foreground, 24)
            fun composite(shift: Int) =
                (channel(foreground, shift) * a + channel(background, shift) * (255 - a) + 127) / 255
            return (0xFF shl 24) or (composite(16) shl 16) or (composite(8) shl 8) or composite(0)
        }
        fun luminance(color: Int): Double {
            fun linear(value: Int): Double {
                val srgb = value / 255.0
                return if (srgb <= 0.04045) srgb / 12.92 else Math.pow((srgb + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * linear(channel(color, 16)) + 0.7152 * linear(channel(color, 8)) +
                0.0722 * linear(channel(color, 0))
        }
        val c = RftvDesignSystem.ColorTokens
        val cases = listOf(
            c.PANEL_SURFACE to c.PANEL_BACKDROP_TINT,
            c.SETTINGS_SHELL_START to c.OVERLAY_BACKDROP_TINT,
            c.SETTINGS_SHELL_END to c.OVERLAY_BACKDROP_TINT,
            c.CONTROL_CENTER_GRADIENT_START to c.OVERLAY_BACKDROP_TINT,
            c.CONTROL_CENTER_GRADIENT_MID to c.OVERLAY_BACKDROP_TINT,
            c.CONTROL_CENTER_GRADIENT_END to c.OVERLAY_BACKDROP_TINT
        )
        for ((token, tint) in cases) {
            val fill = RftvDesignSystem.glassFillColor(token, RftvDesignSystem.readablePanelAlpha(true))
            assertTrue(channel(fill, 24) in 160..220)
            val backdrop = over(tint, -1) // white is the brightest possible RGB input
            val surface = over(RftvDesignSystem.reduceAlpha(c.GLASS_HIGHLIGHT_TOP), over(fill, backdrop))
            for (text in listOf(RftvDesignSystem.primaryText(true), RftvDesignSystem.secondaryText(true))) {
                val contrast = (luminance(text) + 0.05) / (luminance(surface) + 0.05)
                assertTrue("Dark panel text over white wallpaper: $contrast", contrast >= 4.5)
            }
        }
        assertEquals(c.LIGHT_READABLE_PANEL_ALPHA, RftvDesignSystem.readablePanelAlpha(false))
    }

    @Test
    fun lightPaletteProvidesInkTypographyAndPorcelainGlassSurfaces() {
        assertEquals(0xFF182330.toInt(), RftvDesignSystem.primaryText(false))
        assertEquals(0xFF344354.toInt(), RftvDesignSystem.secondaryText(false))
        assertEquals(0xFF344354.toInt(), RftvDesignSystem.labelOnGlass(false))
        assertNotEquals(RftvDesignSystem.ColorTokens.LIGHT_TEXT_PRIMARY, RftvDesignSystem.ColorTokens.LIGHT_PANEL_SURFACE)
        assertTrue((RftvDesignSystem.reduceAlpha(RftvDesignSystem.ColorTokens.LIGHT_PANEL_SURFACE) ushr 24 and 0xFF) in 52..56)
        assertTrue((RftvDesignSystem.ColorTokens.LIGHT_DOCK_SURFACE ushr 24 and 0xFF) >= 150)
        assertTrue(RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_TILE_FOCUSED != RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_TILE_START)
        assertTrue((RftvDesignSystem.ColorTokens.LIGHT_GLASS_STROKE ushr 24 and 0xFF) >= 80)
        assertNotEquals(RftvDesignSystem.primaryText(true), RftvDesignSystem.primaryText(false))
        assertEquals(RftvDesignSystem.primaryText(false), RftvDesignSystem.focusedText(false))
        assertEquals(RftvDesignSystem.primaryText(false), RftvDesignSystem.controlCenterFocusedText(false))
        assertEquals(RftvDesignSystem.primaryText(true), RftvDesignSystem.focusedText(true))
    }

}
