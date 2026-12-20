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

    fun brightnessLabel(percent: Int): String =
        if (percent == BRIGHTNESS_FOLLOW_TV) "По умолчанию" else "${percent.coerceIn(0, 100)}%"
}
