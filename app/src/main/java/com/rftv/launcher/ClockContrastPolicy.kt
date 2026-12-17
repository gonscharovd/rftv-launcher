package com.rftv.launcher

import android.graphics.Bitmap

/**
 * Chooses the clock foreground for photographic wallpapers from the area directly
 * behind the centered clock. Sampling is capped to a tiny region and performed by
 * the wallpaper worker, never on every clock tick or during drawing.
 */
internal object ClockContrastPolicy {
    fun shouldUseDarkText(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
        val sampleWidth = (bitmap.width * 0.42f).toInt().coerceIn(1, 160)
        val sampleHeight = (bitmap.height * 0.18f).toInt().coerceIn(1, 72)
        val left = (bitmap.width - sampleWidth) / 2
        val top = (bitmap.height - sampleHeight) / 2
        val pixels = IntArray(sampleWidth * sampleHeight)
        bitmap.getPixels(pixels, 0, sampleWidth, left, top, sampleWidth, sampleHeight)
        return shouldUseDarkText(pixels)
    }

    internal fun shouldUseDarkText(pixels: IntArray): Boolean {
        if (pixels.isEmpty()) return false
        var totalLuminance = 0.0
        var brightPixels = 0
        pixels.forEach { color ->
            val red = (color ushr 16) and 0xFF
            val green = (color ushr 8) and 0xFF
            val blue = color and 0xFF
            val luminance = (0.2126 * red + 0.7152 * green + 0.0722 * blue) / 255.0
            totalLuminance += luminance
            if (luminance >= 0.58) brightPixels++
        }
        val averageLuminance = totalLuminance / pixels.size
        val brightRatio = brightPixels.toDouble() / pixels.size
        return averageLuminance >= 0.58 && brightRatio >= 0.50
    }
}
