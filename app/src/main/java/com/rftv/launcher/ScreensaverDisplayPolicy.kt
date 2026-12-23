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

    // Sber's Android 9/10 TV firmware may ignore Window.screenBrightness.
    // A pixel-only fallback keeps the selected low levels visually meaningful
    // without writing the global brightness setting or pretending to verify backlight.
    fun dimFallbackAlpha(percent: Int, manufacturer: String, brand: String, sdk: Int): Int {
        val affectedTv = sdk <= 29 && listOf(manufacturer, brand).any {
            it.contains("sber", ignoreCase = true) || it.contains("salute", ignoreCase = true)
        }
        if (!affectedTv) return 0
        return when (percent) {
            10 -> 153
            50 -> 64
            else -> 0
        }
    }

    fun brightnessLabel(percent: Int): String =
        if (percent == BRIGHTNESS_FOLLOW_TV) "Как у ТВ" else "${percent.coerceIn(0, 100)}%"
}
