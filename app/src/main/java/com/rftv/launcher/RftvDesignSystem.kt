package com.rftv.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import kotlin.math.roundToInt

/**
 * Shared visual language for RFTV.
 *
 * Liquid Glass design system for Android TV. Blur is supplied by a backdrop snapshot
 * pipeline on legacy Android and native APIs where available; never blur every frame.
 */
internal object RftvDesignSystem {
    object ColorTokens {
        const val TEXT_PRIMARY = -1
        // Light-theme palette: cool porcelain glass with ink typography.
        const val LIGHT_TEXT_PRIMARY = 0xFF182330.toInt()
        const val LIGHT_TEXT_SECONDARY = 0xFF526171.toInt()
        const val LIGHT_TEXT_MUTED = 0xFF687787.toInt()
        const val LIGHT_LABEL_ON_GLASS = 0xFF526171.toInt()
        const val LIGHT_PANEL_SCRIM = 0x22FFFFFF
        const val LIGHT_PANEL_GRADIENT_START = 0xE8EEF2F6.toInt()
        const val LIGHT_PANEL_GRADIENT_END = 0xDCE2E7ED.toInt()
        const val LIGHT_PANEL_SURFACE = 0xD8E5E9EE.toInt()
        const val LIGHT_CONTROL_CENTER_SURFACE = 0xD8E5E9EE.toInt()
        const val LIGHT_GLASS_STROKE = 0x8094A5B6.toInt()
        const val LIGHT_DOCK_SURFACE = 0xA8E5E9EE.toInt()
        const val LIGHT_DOCK_STROKE = 0x8094A5B6.toInt()
        const val LIGHT_DOCK_TILE_FOCUSED = 0xFFE3E7EB.toInt()
        const val LIGHT_DOCK_TILE_FOCUSED_STROKE = 0xFF9AABBC.toInt()
        const val APP_ICON_LIGHT_FOCUS_STROKE = 0xFF303B48.toInt()
        const val FOCUS_OUTLINE_DARK = 0xFFE5EAF0.toInt()
        const val FOCUS_OUTLINE_LIGHT = 0xFF303B48.toInt()
        const val INTERACTIVE_RESTING_STROKE_DARK = 0x86FFFFFF.toInt()
        const val INTERACTIVE_RESTING_STROKE_LIGHT = 0x8094A5B6.toInt()
        const val CONTROL_CENTER_TILE_RESTING_STROKE_DARK = 0x86FFFFFF.toInt()
        const val CONTROL_CENTER_TILE_RESTING_STROKE_LIGHT = 0x8094A5B6.toInt()
        const val DOCK_TOOLTIP_DARK_FILL = 0xEB1C1E24.toInt()
        const val DOCK_TOOLTIP_DARK_STROKE = 0x2EFFFFFF
        const val DOCK_TOOLTIP_DARK_TEXT = 0xFFFFFFFF.toInt()
        const val DOCK_TOOLTIP_LIGHT_FILL = 0xF2F7FAFD.toInt()
        const val DOCK_TOOLTIP_LIGHT_STROKE = 0x668294A6
        const val DOCK_TOOLTIP_LIGHT_TEXT = 0xFF182330.toInt()
        // Home actions sit directly on photography: keep both variants translucent while
        // preserving readable text over the brightest and darkest bundled wallpapers.
        const val HOME_WEATHER_DARK_RESTING_FILL = 0xAA2B3038.toInt()
        const val HOME_WEATHER_DARK_RESTING_STROKE_ALPHA = 134
        const val HOME_WEATHER_DARK_RESTING_TEXT = 0xFFFFFFFF.toInt()
        const val HOME_WEATHER_DARK_FOCUSED_FILL = 0xC8FFFFFF.toInt()
        const val HOME_WEATHER_DARK_FOCUSED_STROKE_ALPHA = 220
        const val HOME_WEATHER_DARK_FOCUSED_TEXT = 0xFF17191F.toInt()
        const val HOME_WEATHER_LIGHT_RESTING_FILL = 0xA8E5E9EE.toInt()
        const val HOME_WEATHER_LIGHT_RESTING_STROKE_ALPHA = 128
        const val HOME_WEATHER_LIGHT_RESTING_TEXT = 0xFF182330.toInt()
        const val HOME_WEATHER_LIGHT_FOCUSED_FILL = 0xD8FFFFFF.toInt()
        const val HOME_WEATHER_LIGHT_FOCUSED_STROKE_ALPHA = 204
        const val HOME_WEATHER_LIGHT_FOCUSED_TEXT = 0xFF182330.toInt()
        const val LIGHT_SETTINGS_SHELL_START = 0xE8EEF2F6.toInt()
        const val LIGHT_SETTINGS_SHELL_END = 0xDCE2E7ED.toInt()
        const val LIGHT_SETTINGS_SIDEBAR_START = 0xD0E3E8ED.toInt()
        const val LIGHT_SETTINGS_SIDEBAR_END = 0xC2D9E0E7.toInt()
        const val LIGHT_SETTINGS_HINT_SURFACE = 0xC8E5E9EE.toInt()
        const val LIGHT_SETTINGS_HINT_STROKE = 0x668294A6
        const val LIGHT_CARD_SURFACE_START = 0xD4E7ECF1.toInt()
        const val LIGHT_CARD_SURFACE_END = 0xC8DDE4EB.toInt()
        const val LIGHT_CARD_SURFACE_STROKE = 0x668294A6
        const val LIGHT_INTERACTIVE_RESTING_TOP = 0xA8E5E9EE.toInt()
        const val LIGHT_INTERACTIVE_RESTING_BOTTOM = 0x9CD9E0E7.toInt()
        const val LIGHT_INTERACTIVE_FOCUSED_TOP = 0xFFFDFEFF.toInt()
        const val LIGHT_INTERACTIVE_FOCUSED_BOTTOM = 0xFFE8EEF4.toInt()
        const val LIGHT_CONTROL_CENTER_TILE_START = 0xA8E5E9EE.toInt()
        const val LIGHT_CONTROL_CENTER_TILE_END = 0x9CD9E0E7.toInt()
        const val LIGHT_CONTROL_CENTER_TILE_FOCUSED = 0xFFFDFEFF.toInt()
        const val LIGHT_CONTROL_CENTER_STROKE = 0x668294A6
        const val LIGHT_CONTROL_CENTER_SUBTITLE = 0xFF596A7A.toInt()
        const val LIGHT_CONTROL_CENTER_ICON = 0xFF263747.toInt()
        const val LIGHT_CONTROL_CENTER_FOCUSED_TEXT = 0xFF172330.toInt()
        const val LIGHT_FOCUSED_TEXT = 0xFF172330.toInt()
        const val TEXT_SECONDARY = -2037517
        const val TEXT_MUTED = -4473925
        const val HOME_BACKDROP = -16777216
        const val WALLPAPER_FALLBACK = 0xFF0D1118.toInt()
        const val PANEL_SCRIM = 0x78000000.toInt()
        const val PANEL_GRADIENT_START = 0xAA1C2028.toInt()
        const val PANEL_GRADIENT_END = 0x960D1118.toInt()
        const val PANEL_SURFACE = 0xA61A1D25.toInt()
        const val CONTROL_CENTER_SURFACE = 0xA81B1F28.toInt()
        const val GLASS_HIGHLIGHT_TOP = 0x48FFFFFF
        const val GLASS_HIGHLIGHT_MIDDLE = 0x20FFFFFF
        const val GLASS_HIGHLIGHT_BOTTOM = 0x00FFFFFF
        const val INTERACTIVE_FOCUSED_TOP = 0xF5FFFFFF.toInt()
        const val INTERACTIVE_FOCUSED_BOTTOM = 0xE8FFFFFF.toInt()
        const val INTERACTIVE_RESTING_TOP = 0xAA2B3038.toInt()
        const val INTERACTIVE_RESTING_BOTTOM = 0xA0242A32.toInt()
        const val DOCK_SURFACE = 0xAA2B3038.toInt()
        const val DOCK_SURFACE_STROKE = 0x86FFFFFF.toInt()
        const val DOCK_TILE_FOCUSED = 0xDDF8FAFF.toInt()
        const val DOCK_TILE_FOCUSED_STROKE = 0xF2FFFFFF.toInt()
        const val SETTINGS_NAV_FOCUSED_FILL = 0xF7FFFFFF.toInt()
        const val SETTINGS_SHELL_START = 0xB5222634.toInt()
        const val SETTINGS_SHELL_END = 0xA5161924.toInt()
        const val SETTINGS_SIDEBAR_START = 0x8012141E.toInt()
        const val SETTINGS_SIDEBAR_END = 0x6C0E1018.toInt()
        const val SETTINGS_HINT_SURFACE = 0xA816161F.toInt()
        const val SETTINGS_HINT_STROKE = 0x42FFFFFF
        const val SETTINGS_ICON_FOCUSED = 0x14000000
        const val SETTINGS_ICON_RESTING = 0x1AFFFFFF
        const val CARD_SURFACE_START = 0x9C2B3038.toInt()
        const val CARD_SURFACE_END = 0x92242A32.toInt()
        const val CARD_SURFACE_STROKE = 0x66FFFFFF
        const val RISK_CRITICAL = -41130
        const val RISK_REVIEW = -16826
        const val GLASS_STROKE = 0x30FFFFFF
        const val GLASS_FILL = 0x20FFFFFF
        const val GLASS_FOCUS = 0xE6FFFFFF
        const val OVERLAY_TOP = 0x16000000
        const val OVERLAY_BOTTOM = 0x82000000.toInt()
        const val LABEL_ON_GLASS = 0xB8FFFFFF.toInt()
        const val CONTROL_CENTER_SCRIM = 0x82000000.toInt()
        const val CONTROL_CENTER_GRADIENT_START = 0xAD1C2028.toInt()
        const val CONTROL_CENTER_GRADIENT_MID = 0xA51A1E26.toInt()
        const val CONTROL_CENTER_GRADIENT_END = 0xAA0D1118.toInt()
        const val CONTROL_CENTER_STROKE = 0x5CFFFFFF
        const val CONTROL_CENTER_TILE_START = 0xAA2B3038.toInt()
        const val CONTROL_CENTER_TILE_END = 0xA0242A32.toInt()
        const val CONTROL_CENTER_TILE_FOCUSED_START = 0xF7FFFFFF.toInt()
        const val CONTROL_CENTER_TILE_FOCUSED_END = 0xF7FFFFFF.toInt()
        const val CONTROL_CENTER_ICON = 0xFFFFFFFF.toInt()
        const val CONTROL_CENTER_SUBTITLE = 0xB8FFFFFF.toInt()
        const val CONTROL_CENTER_FOCUSED_TEXT = 0xFF17191F.toInt()
        const val SCREENSAVER_GRADIENT_START = 0xFF151A22.toInt()
        const val SCREENSAVER_GRADIENT_MID = 0xFF0F141C.toInt()
        const val SCREENSAVER_GRADIENT_END = 0xFF080B10.toInt()
        const val SCREENSAVER_TEXT_SECONDARY = -587202561
        const val SCREENSAVER_TEXT_MUTED = -1342177281
        const val SCREENSAVER_GLASS = 0x26FFFFFF
        const val SETTINGS_SHELL_TOP = 0xEE20232A.toInt()
        const val SETTINGS_SHELL_BOTTOM = 0xEE111318.toInt()
        const val SETTINGS_SIDEBAR_TOP = 0x553C414B
        const val SETTINGS_SIDEBAR_BOTTOM = 0x33272B34
        const val SETTINGS_NAV_SELECTED_TOP = 0x50FFFFFF
        const val SETTINGS_NAV_SELECTED_BOTTOM = 0x36FFFFFF
        const val SETTINGS_NAV_FOCUSED_TEXT = 0xFF111114.toInt()
        const val SETTINGS_NAV_SELECTED_TEXT = 0xFFFFFFFF.toInt()
        const val SETTINGS_NAV_ICON_RESTING_TEXT = 0xD9FFFFFF.toInt()
        const val SETTINGS_NAV_LABEL_RESTING_TEXT = 0xC2FFFFFF.toInt()
        const val HOME_EDGE_GRADIENT_TOP = 0x32000000
        const val HOME_EDGE_GRADIENT_UPPER_MID = 0x08000000
        const val HOME_EDGE_GRADIENT_LOWER_MID = 0x14000000
        const val HOME_EDGE_GRADIENT_BOTTOM = 0x78000000
        const val HOME_WEATHER_SHADOW = 0x66000000
        const val HOME_DATE_TEXT = 0xE8FFFFFF.toInt()
        const val HOME_DATE_SHADOW = 0x99000000.toInt()
        const val DOCK_BACKDROP_TINT = 0x16070B10
        const val LIGHT_DOCK_BACKDROP_TINT = 0x60D5DCE4
        const val PANEL_BACKDROP_TINT = 0x38050B16
        const val OVERLAY_BACKDROP_TINT = 0x48050B16
        const val PANEL_BACKDROP_GRADIENT_START = 0x2008101E
        const val PANEL_BACKDROP_GRADIENT_END = 0x3808101E
        const val OVERLAY_BACKDROP_FALLBACK = 0xFF10141C.toInt()
        const val CONTROL_CENTER_METRIC_PROGRESS = 0xFF63B7FF.toInt()
        const val CONTROL_CENTER_METRIC_TRACK = 0x447C8CA2
        const val SETTINGS_NAV_FOCUSED_STROKE = 0xF2FFFFFF.toInt()
        const val INTERACTIVE_FOCUSED_TEXT = 0xFF17191F.toInt()
    }

    data class DockTooltipColors(val fill: Int, val stroke: Int, val text: Int)

    fun dockTooltipColors(dark: Boolean): DockTooltipColors = if (dark) {
        DockTooltipColors(ColorTokens.DOCK_TOOLTIP_DARK_FILL, ColorTokens.DOCK_TOOLTIP_DARK_STROKE, ColorTokens.DOCK_TOOLTIP_DARK_TEXT)
    } else {
        DockTooltipColors(ColorTokens.DOCK_TOOLTIP_LIGHT_FILL, ColorTokens.DOCK_TOOLTIP_LIGHT_STROKE, ColorTokens.DOCK_TOOLTIP_LIGHT_TEXT)
    }

    data class HomeWeatherPillColors(
        val restingFill: Int,
        val restingStrokeAlpha: Int,
        val restingText: Int,
        val focusedFill: Int,
        val focusedStrokeAlpha: Int,
        val focusedText: Int
    )

    fun homeWeatherPillColors(dark: Boolean): HomeWeatherPillColors = if (dark) {
        HomeWeatherPillColors(
            ColorTokens.HOME_WEATHER_DARK_RESTING_FILL,
            ColorTokens.HOME_WEATHER_DARK_RESTING_STROKE_ALPHA,
            ColorTokens.HOME_WEATHER_DARK_RESTING_TEXT,
            ColorTokens.HOME_WEATHER_DARK_FOCUSED_FILL,
            ColorTokens.HOME_WEATHER_DARK_FOCUSED_STROKE_ALPHA,
            ColorTokens.HOME_WEATHER_DARK_FOCUSED_TEXT
        )
    } else {
        HomeWeatherPillColors(
            ColorTokens.HOME_WEATHER_LIGHT_RESTING_FILL,
            ColorTokens.HOME_WEATHER_LIGHT_RESTING_STROKE_ALPHA,
            ColorTokens.HOME_WEATHER_LIGHT_RESTING_TEXT,
            ColorTokens.HOME_WEATHER_LIGHT_FOCUSED_FILL,
            ColorTokens.HOME_WEATHER_LIGHT_FOCUSED_STROKE_ALPHA,
            ColorTokens.HOME_WEATHER_LIGHT_FOCUSED_TEXT
        )
    }

    fun homeActionSurface(context: Context, focused: Boolean, dark: Boolean): LayerDrawable {
        val colors = homeWeatherPillColors(dark)
        val fill = if (focused) colors.focusedFill else colors.restingFill
        val strokeBase = if (focused) focusOutlineColor(dark)
            else if (dark) Color.WHITE else 0xFF94A5B6.toInt()
        val strokeAlpha = if (focused) colors.focusedStrokeAlpha else colors.restingStrokeAlpha
        val stroke = Color.argb(
            strokeAlpha,
            Color.red(strokeBase),
            Color.green(strokeBase),
            Color.blue(strokeBase)
        )
        return glassSurface(
            context,
            intArrayOf(fill, fill),
            Radius.BUTTON,
            stroke,
            if (focused) Size.FOCUS_OUTLINE_STROKE else 1
        )
    }

    object Spacing {
        const val XXS = 4
        const val XS = 8
        const val SM = 12
        const val MD = 16
        const val LG = 22
        const val XL = 32
        const val XXL = 54
        const val HOME_TOP_INSET = 34
        const val HOME_TOP_HORIZONTAL_INSET = 48
        const val HOME_CLOCK_LEFT_INSET = 64
        const val HOME_CLOCK_TOP_INSET = 104
        const val HOME_CLOCK_DATE_GAP = 18
        const val HOME_DOCK_HORIZONTAL_INSET = 54
        const val HOME_ACTION_GAP = 12
        const val HOME_WALLPAPER_RIGHT_INSET = 56
        const val HOME_WALLPAPER_DOCK_GAP = 38
        const val DOCK_CONTENT_PADDING = 10
        const val DOCK_TILE_GAP = 2
        const val DOCK_EDGE_INSET = 13
        const val DOCK_CONTENT_HORIZONTAL_PADDING = 13
        const val DOCK_BOTTOM_INSET = 14
        const val DOCK_TILE_HORIZONTAL_MARGIN = 4
        const val CONTROL_PANEL_TOP = 16
        const val CONTROL_PANEL_BOTTOM = 18
        const val CARD_PADDING_HORIZONTAL = 18
        const val CARD_PADDING_VERTICAL = 14
        const val PANEL_BODY_TOP = 12
        const val PANEL_BODY_BOTTOM = 18
        const val CONTROL_CENTER_PADDING = 18
        const val CONTROL_CENTER_HEADER_BOTTOM = 12
        const val CONTROL_CENTER_TILE_HORIZONTAL = 18
        const val CONTROL_CENTER_TILE_VERTICAL = 10
        const val CONTROL_CENTER_ICON_WIDTH = 56
        const val CONTROL_CENTER_ROW_GAP = 10
        const val CONTROL_CENTER_COLUMN_GAP = 11
        const val CONTROL_CENTER_HEADER_HORIZONTAL_PADDING = 14
        const val CONTROL_CENTER_HEADER_BOTTOM_PADDING = 8
        const val CONTROL_CENTER_TILE_PADDING_START = 14
        const val CONTROL_CENTER_TILE_PADDING_END = 12
        const val CONTROL_CENTER_ICON_LABEL_GAP = 10
        const val CONTROL_CENTER_RIGHT_INSET = 22
        const val CONTROL_CENTER_TOP_INSET = 18
        const val SETTINGS_SIDEBAR_PADDING = 14
        const val SETTINGS_CONTENT_LEFT_PADDING = 18
        const val SCREENSAVER_HORIZONTAL_PADDING = 72
        const val SCREENSAVER_TOP_PADDING = 36
        const val SCREENSAVER_BOTTOM_PADDING = 44
        const val SCREENSAVER_DETAILS_TOP_PADDING = 34
        const val SCREENSAVER_DETAILS_BOTTOM_PADDING = 28
        const val SCREENSAVER_LINE_SPACING = 8
    }

    object GlassAlpha {
        const val BUTTON = 45
        const val BUTTON_FOCUSED = 120
        const val CONTROL_TILE = 38
        const val CONTROL_TILE_FOCUSED = 112
        const val CONTROL_PANEL = 232
        const val PALETTE_SELECTED = 115
        const val PALETTE_RESTING = 32
        const val PALETTE_FOCUSED = 145
        const val HOME_TEXT_SHADOW = 100
        const val HOME_DATE_TEXT = 235
        const val HOME_DATE_SHADOW = 160
        const val DOCK_TILE_RESTING = 12
        const val DOCK_TILE_FOCUSED = 118
        const val DOCK_TILE_STROKE_RESTING = 24
        const val DOCK_TILE_STROKE_FOCUSED = 190
        const val DOCK_SURFACE = 34
        const val CARD_SURFACE = 42
        const val SURFACE_STROKE = 86
        const val PANEL_STROKE = 72
        const val SELECTED_RESTING_FLOOR = 82
        const val CONTROL_CENTER_SCRIM = 45
        const val THEME_FOCUSED = 120
        const val THEME_SELECTED = 105
        const val SEARCH_FIELD = 45
        const val RISK_CARD = 36
        const val CONTROL_CENTER_TILE_RESTING = 72
        const val CONTROL_CENTER_TILE_FOCUSED = 125
    }

    object Radius {
        const val CONTROL = 18
        const val CARD = 20
        const val BUTTON = 28
        const val DOCK = 30
        const val DOCK_SURFACE = 23
        const val DOCK_PILL = 76
        const val DOCK_TILE = 13
        const val APP_ICON = 13
        const val CONTROL_CENTER_PANEL = 26
        const val CONTROL_CENTER_TILE = 28
        const val SCREENSAVER_DETAILS = 24
        const val SETTINGS_SHELL = 26
        const val SETTINGS_SIDEBAR = 18
        const val SETTINGS_NAV = 12
        const val SETTINGS_HINT = 12
        const val SETTINGS_NAV_ICON = 7
    }

    object Elevation {
        const val DOCK_DP = 16
        const val PANEL_DP = 24
        const val FOCUSED_TILE_DP = 12
        const val CONTROL_CENTER_DP = 28
    }

    object Grid {
        const val APP_CATALOG_COLUMNS = 4
    }

    object Size {
        const val DOCK_ICON = 26
        const val APP_ICON_FRAME_INSET = 3
        const val APP_ICON_FOCUS_STROKE = 2
        const val FOCUS_OUTLINE_STROKE = 2
        const val DOCK_TILE_SIZE = 56
        const val DOCK_TILE_WIDTH = 82
        const val DOCK_TILE_HEIGHT = 66
        const val DOCK_FOCUS_SCALE = 1.16f
        const val DATE_SHADOW_RADIUS = 10f
        const val DATE_SHADOW_DY = 2f
        const val DOCK_TILE_PADDING_HORIZONTAL = 7
        const val DOCK_TILE_PADDING_TOP = 5
        const val DOCK_TILE_PADDING_BOTTOM = 4
        const val EMPTY_DOCK_TEXT_SP = 14f
        const val EMPTY_DOCK_HEIGHT = 66
        const val HOME_DATE_LEFT_PADDING = 4
        const val TOOLTIP_TEXT_SP = 12.5f
        const val DOCK_ACTION_GLYPH_TEXT_SP = 25f
        const val WEATHER_DETAIL_TITLE_SP = 25f
        const val DIAGNOSTICS_RECORD_TITLE_SP = 22f
        const val DIAGNOSTICS_BODY_SP = 18f
        const val OTA_STATUS_SP = 14f
        const val SETTINGS_NAV_GLYPH_SP = 19f
        const val SETTINGS_NAV_LABEL_SP = 19f
        const val CATALOG_APP_LABEL_SP = 12f
        const val CATALOG_APP_ICON = 56
        const val CATALOG_APP_TILE_HEIGHT = 100
        const val CATALOG_PANEL_HEIGHT_FRACTION = 0.94f
        const val CATALOG_PANEL_WIDTH_FRACTION = 0.52f
        const val WALLPAPER_CHIP_LABEL_SP = 12f
        const val WALLPAPER_INDEX_SP = 12f
        const val APP_SEARCH_TEXT_SP = 16f
        const val TV_PACKAGE_TITLE_SP = 16f
        const val TV_PACKAGE_DETAIL_SP = 12f
        const val CLOCK_TEXT_SP = 88f
        const val DATE_TEXT_SP = 18f
        const val HOME_CLOCK_TEXT_SP = 42f
        const val HOME_DATE_TEXT_SP = 16f
        const val HOME_TOP_WIDGET_HEIGHT = 66
        const val HOME_WEATHER_TEXT_SP = 19f
        const val PAGE_TITLE_SP = 29f
        const val CONTROL_CENTER_TITLE_SP = 21f
        const val CARD_TITLE_SP = 19f
        const val CARD_LABEL_SP = 13f
        const val CARD_BODY_SP = 15f
        const val SECTION_TITLE_SP = 16f
        const val CONTROL_TITLE_SP = 18f
        const val CONTROL_SUBTITLE_SP = 15f
        const val BUTTON_TEXT_SP = 17f
        const val FOCUS_SCALE = 1.06f
        const val TOP_ACTION_HEIGHT = HOME_TOP_WIDGET_HEIGHT
        const val TOP_SETTINGS_WIDTH = HOME_TOP_WIDGET_HEIGHT
        const val HOME_WALLPAPER_BUTTON_HEIGHT = 42
        const val PANEL_HEADER_HEIGHT = 56
        const val PANEL_CLOSE_HEIGHT = 48
        const val PANEL_WIDTH_FRACTION = 0.88f
        const val SETTINGS_NAV_ITEM_HEIGHT = 62
        const val SETTINGS_SIDEBAR_MIN_WIDTH = 300
        const val SETTINGS_SIDEBAR_MAX_WIDTH = 360
        const val SETTINGS_SIDEBAR_WIDTH_FRACTION = 0.30f
        const val SETTINGS_PANEL_WIDTH_FRACTION = 0.92f
        const val SETTINGS_PANEL_HEIGHT_FRACTION = 0.88f
        const val CONTROL_CENTER_WIDTH_FRACTION = 0.36f
        const val CONTROL_CENTER_PANEL_WIDTH = 293
        const val CONTROL_CENTER_MAX_WIDTH = 400
        const val CONTROL_CENTER_HEIGHT_FRACTION = 0.91f
        const val CONTROL_CENTER_HEADER_TEXT_SP = 23f
        const val CONTROL_CENTER_ICON_TEXT_SP = 29f
        const val CONTROL_CENTER_TITLE_TEXT_SP = 18f
        const val CONTROL_CENTER_SUBTITLE_TEXT_SP = 14f
        const val CONTROL_CENTER_TILE_HEIGHT = 66
        const val CONTROL_CENTER_COMPACT_TILE_HEIGHT = HOME_TOP_WIDGET_HEIGHT
        const val CONTROL_CENTER_HEADER_HEIGHT = 42
        const val CONTROL_CENTER_HEADER_TEXT_SIZE_SP = 18f
        const val CONTROL_CENTER_TILE_ICON_SIZE = 28
        const val CONTROL_CENTER_TILE_TITLE_SP = 15f
        const val CONTROL_CENTER_TILE_SUBTITLE_SP = 13f
        const val CONTROL_CENTER_TILE_BOTTOM_GAP = 8
        const val CONTROL_CENTER_FOCUS_SCALE = 1.07f
        const val SETTINGS_BRAND_TEXT_SP = 23f
        const val SETTINGS_CAPTION_TEXT_SP = 12f
        const val SETTINGS_HEADER_TEXT_SP = 24f
        const val SCREENSAVER_CLOCK_TEXT_SP = 64f
        const val SCREENSAVER_DATE_TEXT_SP = 23f
        const val SCREENSAVER_DETAILS_TEXT_SP = 19f
        const val SCREENSAVER_HINT_TEXT_SP = 14f
    }

    object Motion {
        const val FOCUS_DURATION_MS = 140L
        const val HOME_FADE_DURATION_MS = 220L
        const val SURFACE_FADE_DURATION_MS = 180L
        const val DOCK_REVEAL_DURATION_MS = 180L
        const val DOCK_FOCUS_DURATION_MS = 190L
        const val SECONDARY_REVEAL_DURATION_MS = 220L
        const val CONTROL_CENTER_REVEAL_DURATION_MS = 220L
        const val SCREENSAVER_REVEAL_DURATION_MS = 280L
    }

    /** Pixels per design unit on the donor's 960x540 reference grid. */
    fun designScalePx(widthPx: Int, heightPx: Int): Float {
        val width = maxOf(widthPx, heightPx).coerceAtLeast(1)
        val height = minOf(widthPx, heightPx).coerceAtLeast(1)
        return minOf(width / 960f, height / 540f)
    }

    fun designScalePx(context: Context): Float =
        designScalePx(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels)

    fun designScreenWidthUnits(widthPx: Int, heightPx: Int): Int {
        val width = maxOf(widthPx, heightPx).coerceAtLeast(1)
        return (width / designScalePx(widthPx, heightPx)).roundToInt()
    }

    fun designScreenWidthUnits(context: Context): Int =
        designScreenWidthUnits(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels)

    fun designScreenHeightUnits(context: Context): Int {
        val metrics = context.resources.displayMetrics
        val height = minOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1)
        return (height / designScalePx(context)).roundToInt()
    }

    @Volatile private var launcherScalePercent: Int = 100

    fun setLauncherScalePercent(percent: Int) {
        launcherScalePercent = percent.coerceIn(90, 110)
    }

    fun launcherScalePercent(): Int = launcherScalePercent

    fun launcherScaleFactor(percent: Int): Float =
        percent.coerceIn(90, 110) / 100f

    fun scaledSp(value: Float, scalePx: Float, density: Float): Float =
        value * scalePx / density.coerceAtLeast(0.1f)

    fun sp(context: Context, value: Float): Float =
        scaledSp(value, designScalePx(context), context.resources.displayMetrics.density) *
            launcherScaleFactor(launcherScalePercent)

    fun px(context: Context, value: Int): Int = dp(context, value)

    fun settingsNavigationTextColor(dark: Boolean, focused: Boolean, selected: Boolean, icon: Boolean): Int = when {
        focused -> ColorTokens.SETTINGS_NAV_FOCUSED_TEXT
        !dark -> secondaryText(false)
        selected -> ColorTokens.SETTINGS_NAV_SELECTED_TEXT
        icon -> ColorTokens.SETTINGS_NAV_ICON_RESTING_TEXT
        else -> ColorTokens.SETTINGS_NAV_LABEL_RESTING_TEXT
    }

    fun searchFieldFill(dark: Boolean): Int =
        if (dark) 0x30FFFFFF else 0xB8FFFFFF.toInt()

    fun focusOutlineColor(dark: Boolean): Int = if (dark) ColorTokens.FOCUS_OUTLINE_DARK else ColorTokens.FOCUS_OUTLINE_LIGHT

    fun primaryText(dark: Boolean): Int = if (dark) ColorTokens.TEXT_PRIMARY else ColorTokens.LIGHT_TEXT_PRIMARY
    fun secondaryText(dark: Boolean): Int = if (dark) ColorTokens.TEXT_SECONDARY else ColorTokens.LIGHT_TEXT_SECONDARY
    fun mutedText(dark: Boolean): Int = if (dark) ColorTokens.TEXT_MUTED else ColorTokens.LIGHT_TEXT_MUTED
    fun labelOnGlass(dark: Boolean): Int = if (dark) ColorTokens.LABEL_ON_GLASS else ColorTokens.LIGHT_LABEL_ON_GLASS
    fun focusedText(dark: Boolean): Int = if (dark) ColorTokens.INTERACTIVE_FOCUSED_TEXT else ColorTokens.LIGHT_FOCUSED_TEXT
    fun controlCenterFocusedText(dark: Boolean): Int = if (dark) ColorTokens.CONTROL_CENTER_FOCUSED_TEXT else ColorTokens.LIGHT_CONTROL_CENTER_FOCUSED_TEXT

    fun controlCenterWidthDp(screenWidthDp: Int): Int {
        val desiredWidth = (screenWidthDp.coerceAtLeast(1) * Size.CONTROL_CENTER_WIDTH_FRACTION).toInt()
        return desiredWidth.coerceIn(Size.CONTROL_CENTER_PANEL_WIDTH, Size.CONTROL_CENTER_MAX_WIDTH)
    }

    fun settingsSidebarWidthDp(screenWidthDp: Int): Int {
        val desiredWidth = (screenWidthDp.coerceAtLeast(1) * Size.SETTINGS_SIDEBAR_WIDTH_FRACTION).toInt()
        return desiredWidth.coerceIn(Size.SETTINGS_SIDEBAR_MIN_WIDTH, Size.SETTINGS_SIDEBAR_MAX_WIDTH)
    }

    fun surface(
        context: Context,
        fillColor: Int,
        radiusDp: Int,
        strokeAlpha: Int = GlassAlpha.SURFACE_STROKE
    ): GradientDrawable = GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = dp(context, radiusDp).toFloat()
        setStroke(dp(context, 1), Color.argb(strokeAlpha, 255, 255, 255))
    }

    fun gradientSurface(
        context: Context,
        colors: IntArray,
        radiusDp: Int,
        strokeColor: Int,
        strokeWidthDp: Int = 1
    ): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        colors
    ).apply {
        cornerRadius = dp(context, radiusDp).toFloat()
        if (strokeWidthDp > 0) setStroke(dp(context, strokeWidthDp), strokeColor)
    }

    /**
     * Lightweight shared glass material: translucent gradient base plus a restrained
     * top specular wash. It uses drawable layers only; no blur, bitmap or per-frame work.
     */
    fun glassSurface(
        context: Context,
        colors: IntArray,
        radiusDp: Int,
        strokeColor: Int,
        strokeWidthDp: Int = 1
    ): LayerDrawable {
        val base = gradientSurface(context, colors, radiusDp, strokeColor, strokeWidthDp)
        val highlight = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorTokens.GLASS_HIGHLIGHT_TOP,
                ColorTokens.GLASS_HIGHLIGHT_MIDDLE,
                ColorTokens.GLASS_HIGHLIGHT_BOTTOM
            )
        ).apply {
            cornerRadius = dp(context, (radiusDp - 1).coerceAtLeast(0)).toFloat()
        }
        val inset = dp(context, 1)
        return LayerDrawable(arrayOf(base, highlight)).apply {
            setLayerInset(1, inset, inset, inset, inset)
        }
    }

    fun interactiveSurface(context: Context, focused: Boolean, radiusDp: Int, dark: Boolean = true): LayerDrawable = glassSurface(
        context,
        when {
            dark && focused -> intArrayOf(ColorTokens.INTERACTIVE_FOCUSED_TOP, ColorTokens.INTERACTIVE_FOCUSED_BOTTOM)
            dark -> intArrayOf(ColorTokens.INTERACTIVE_RESTING_TOP, ColorTokens.INTERACTIVE_RESTING_BOTTOM)
            focused -> intArrayOf(ColorTokens.LIGHT_INTERACTIVE_FOCUSED_TOP, ColorTokens.LIGHT_INTERACTIVE_FOCUSED_BOTTOM)
            else -> intArrayOf(ColorTokens.LIGHT_INTERACTIVE_RESTING_TOP, ColorTokens.LIGHT_INTERACTIVE_RESTING_BOTTOM)
        },
        radiusDp,
        if (focused) focusOutlineColor(dark) else if (dark) ColorTokens.INTERACTIVE_RESTING_STROKE_DARK else ColorTokens.INTERACTIVE_RESTING_STROKE_LIGHT,
        if (focused) Size.FOCUS_OUTLINE_STROKE else 1
    )

    /** Transparent outline keeps clipping geometry without painting a second Dock fill. */
    fun dockOutlineSurface(context: Context, dark: Boolean = true): GradientDrawable = GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        cornerRadius = dp(context, Radius.DOCK_SURFACE).toFloat()
        setStroke(
            dp(context, 1),
            if (dark) ColorTokens.DOCK_SURFACE_STROKE else ColorTokens.LIGHT_DOCK_STROKE
        )
    }

    fun dockSurface(context: Context, dark: Boolean = true): LayerDrawable = glassSurface(
        context,
        if (dark) intArrayOf(ColorTokens.DOCK_SURFACE, ColorTokens.DOCK_SURFACE)
        else intArrayOf(ColorTokens.LIGHT_DOCK_SURFACE, ColorTokens.LIGHT_DOCK_SURFACE),
        Radius.DOCK_SURFACE,
        if (dark) ColorTokens.DOCK_SURFACE_STROKE else ColorTokens.LIGHT_DOCK_STROKE
    )

    fun dockTileSurface(context: Context, focused: Boolean, dark: Boolean = true): GradientDrawable =
        GradientDrawable().apply {
            setColor(if (!focused) Color.TRANSPARENT else if (dark) ColorTokens.DOCK_TILE_FOCUSED else ColorTokens.LIGHT_DOCK_TILE_FOCUSED)
            cornerRadius = dp(context, Radius.DOCK_TILE).toFloat()
            if (focused) setStroke(dp(context, 2), if (dark) ColorTokens.DOCK_TILE_FOCUSED_STROKE else ColorTokens.LIGHT_DOCK_TILE_FOCUSED_STROKE)
        }

    fun controlCenterSurface(context: Context, dark: Boolean = true): LayerDrawable =
        glassSurface(context, if (dark) intArrayOf(ColorTokens.CONTROL_CENTER_SURFACE, ColorTokens.CONTROL_CENTER_SURFACE) else intArrayOf(ColorTokens.LIGHT_CONTROL_CENTER_SURFACE, ColorTokens.LIGHT_CONTROL_CENTER_SURFACE), Radius.BUTTON, if (dark) Color.argb(GlassAlpha.PANEL_STROKE, 255, 255, 255) else ColorTokens.LIGHT_GLASS_STROKE)

    fun settingsShellSurface(context: Context, dark: Boolean = true): LayerDrawable = glassSurface(
        context,
        if (dark) intArrayOf(ColorTokens.SETTINGS_SHELL_START, ColorTokens.SETTINGS_SHELL_END) else intArrayOf(ColorTokens.LIGHT_SETTINGS_SHELL_START, ColorTokens.LIGHT_SETTINGS_SHELL_END),
        Radius.SETTINGS_SHELL,
        if (dark) ColorTokens.CONTROL_CENTER_STROKE else ColorTokens.LIGHT_GLASS_STROKE
    )

    fun settingsSidebarSurface(context: Context, dark: Boolean = true): LayerDrawable = glassSurface(
        context,
        if (dark) intArrayOf(ColorTokens.SETTINGS_SIDEBAR_START, ColorTokens.SETTINGS_SIDEBAR_END) else intArrayOf(ColorTokens.LIGHT_SETTINGS_SIDEBAR_START, ColorTokens.LIGHT_SETTINGS_SIDEBAR_END),
        Radius.SETTINGS_SIDEBAR,
        if (dark) Color.argb(GlassAlpha.SURFACE_STROKE, 255, 255, 255) else ColorTokens.LIGHT_GLASS_STROKE
    )

    fun settingsNavigationSurface(context: Context, focused: Boolean, selected: Boolean, dark: Boolean = true): LayerDrawable {
        val colors = when {
            focused -> if (dark) intArrayOf(ColorTokens.SETTINGS_NAV_FOCUSED_FILL, ColorTokens.SETTINGS_NAV_FOCUSED_FILL) else intArrayOf(ColorTokens.LIGHT_INTERACTIVE_FOCUSED_TOP, ColorTokens.LIGHT_INTERACTIVE_FOCUSED_BOTTOM)
            selected -> if (dark) intArrayOf(ColorTokens.SETTINGS_NAV_SELECTED_TOP, ColorTokens.SETTINGS_NAV_SELECTED_BOTTOM) else intArrayOf(0x26334B63, 0x1C334B63)
            else -> intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        return glassSurface(
            context,
            colors,
            Radius.SETTINGS_NAV,
            if (focused) focusOutlineColor(dark) else if (dark) ColorTokens.INTERACTIVE_RESTING_STROKE_DARK else ColorTokens.INTERACTIVE_RESTING_STROKE_LIGHT,
            if (focused) Size.FOCUS_OUTLINE_STROKE else 1
        )
    }

    fun settingsHintSurface(context: Context, dark: Boolean = true): LayerDrawable = glassSurface(
        context,
        if (dark) intArrayOf(ColorTokens.SETTINGS_HINT_SURFACE, ColorTokens.SETTINGS_HINT_SURFACE) else intArrayOf(ColorTokens.LIGHT_SETTINGS_HINT_SURFACE, ColorTokens.LIGHT_SETTINGS_HINT_SURFACE),
        Radius.SETTINGS_HINT,
        if (dark) ColorTokens.SETTINGS_HINT_STROKE else ColorTokens.LIGHT_SETTINGS_HINT_STROKE
    )

    fun settingsNavIconSurface(context: Context, focused: Boolean, dark: Boolean = true): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(context, Radius.SETTINGS_NAV_ICON).toFloat()
        setColor(if (dark) { if (focused) ColorTokens.SETTINGS_ICON_FOCUSED else ColorTokens.SETTINGS_ICON_RESTING } else if (focused) 0x18334B63 else 0x14334B63)
    }

    fun panelSurface(context: Context, dark: Boolean = true): LayerDrawable =
        glassSurface(context, if (dark) intArrayOf(ColorTokens.PANEL_SURFACE, ColorTokens.PANEL_SURFACE) else intArrayOf(ColorTokens.LIGHT_PANEL_SURFACE, ColorTokens.LIGHT_PANEL_SURFACE), Radius.DOCK, if (dark) Color.argb(GlassAlpha.PANEL_STROKE, 255, 255, 255) else ColorTokens.LIGHT_GLASS_STROKE)

    fun cardSurface(context: Context, dark: Boolean = true): LayerDrawable =
        glassSurface(context, if (dark) intArrayOf(ColorTokens.CARD_SURFACE_START, ColorTokens.CARD_SURFACE_END) else intArrayOf(ColorTokens.LIGHT_CARD_SURFACE_START, ColorTokens.LIGHT_CARD_SURFACE_END), Radius.CARD, if (dark) ColorTokens.CARD_SURFACE_STROKE else ColorTokens.LIGHT_CARD_SURFACE_STROKE)

    fun focusSurface(
        context: Context,
        focused: Boolean,
        radiusDp: Int,
        restingAlpha: Int = 38,
        focusedAlpha: Int = 120,
        selected: Boolean = false
    ): GradientDrawable = surface(
        context,
        Color.argb(
            if (focused) focusedAlpha else if (selected) maxOf(restingAlpha, GlassAlpha.SELECTED_RESTING_FLOOR) else restingAlpha,
            255, 255, 255
        ),
        radiusDp
    )

    fun applyFocusScale(view: View, focused: Boolean, scale: Float = Size.FOCUS_SCALE) {
        view.animate().scaleX(if (focused) scale else 1f)
            .scaleY(if (focused) scale else 1f)
            .setDuration(Motion.FOCUS_DURATION_MS)
            .start()
    }

    private fun dp(context: Context, value: Int): Int =
        (value * designScalePx(context) * launcherScaleFactor(launcherScalePercent)).roundToInt()
}
