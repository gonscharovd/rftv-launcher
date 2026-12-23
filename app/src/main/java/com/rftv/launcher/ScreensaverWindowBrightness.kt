package com.rftv.launcher

import android.view.Window

/**
 * Request a window-local brightness adjustment (the supported Android API).
 * Never writes a system setting; restores the exact original window value.
 */
internal class ScreensaverWindowBrightness {
    private var appliedWindow: Window? = null
    private var originalBrightness = -1f

    fun apply(window: Window, percent: Int) {
        if (appliedWindow !== window) {
            restore()
            originalBrightness = window.attributes.screenBrightness
            appliedWindow = window
        }
        runCatching {
            val params = window.attributes
            params.screenBrightness = ScreensaverDisplayPolicy.windowBrightness(percent)
            window.attributes = params
        }.onFailure { android.util.Log.w("RFTVBrightness", "Window brightness unavailable", it) }
    }

    fun restore() {
        val current = appliedWindow ?: return
        appliedWindow = null
        runCatching {
            val params = current.attributes
            params.screenBrightness = originalBrightness
            current.attributes = params
        }.onFailure { android.util.Log.w("RFTVBrightness", "Window brightness restore unavailable", it) }
    }
}
