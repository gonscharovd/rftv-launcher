package com.rftv.launcher

/** User-selectable screensaver source and brightness policy shared by Activity and DreamService. */
internal object ScreensaverDisplayPolicy {
    const val MODE_SYSTEM = "system"
    const val MODE_LAUNCHER = "launcher"
    const val DEFAULT_MODE = MODE_LAUNCHER
    const val BRIGHTNESS_FOLLOW_TV = -1
    val BRIGHTNESS_OPTIONS = listOf(BRIGHTNESS_FOLLOW_TV, 10, 50, 100)

    fun normalizeMode(value: String?): String =
        if (value == MODE_SYSTEM) MODE_SYSTEM else MODE_LAUNCHER

    /** The system DreamService owns the session when RFTV is selected in Android settings. */
    fun shouldLaunchManualActivity(mode: String?, rftvDreamSelected: Boolean): Boolean =
        normalizeMode(mode) == MODE_LAUNCHER && !rftvDreamSelected

    fun windowBrightness(percent: Int): Float =
        if (percent == BRIGHTNESS_FOLLOW_TV) -1f else percent.coerceIn(0, 100) / 100f

    // Any OEM may ignore Window.screenBrightness. Apply a modest visual dim
    // for explicit low levels on every TV as well as asking Android for backlight.
    // Follow-TV and 100% must never add a pixel overlay; no global setting writes.
    fun dimFallbackAlpha(percent: Int): Int = when (percent) {
        10 -> 153
        50 -> 64
        else -> 0
    }

    fun brightnessLabel(percent: Int): String =
        if (percent == BRIGHTNESS_FOLLOW_TV) "Как у ТВ" else "${percent.coerceIn(0, 100)}%"
}
