package com.rftv.launcher

import android.content.Context
import android.graphics.Canvas
import android.view.View

/** Native, bundled vectors: no icon font, runtime SVG parser, or additional dependency. */
internal open class RftvGlyphView(
    context: Context,
    initialResource: Int,
    initialTint: Int,
    private val maxGlyphPixels: Int = 0
) : View(context) {
    internal var glyphResource = initialResource
        private set
    internal var glyphTint = initialTint
        private set
    private var glyph = loadGlyph(initialResource)

    private fun loadGlyph(resource: Int) = requireNotNull(context.getDrawable(resource)).mutate().apply {
        setTint(glyphTint)
    }

    protected fun setGlyphResource(resource: Int) {
        if (glyphResource == resource) return
        glyphResource = resource
        glyph = loadGlyph(resource)
        invalidate()
    }

    fun setTint(color: Int) {
        if (glyphTint == color) return
        glyphTint = color
        glyph.setTint(color)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val available = minOf(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom)
        val size = if (maxGlyphPixels > 0) minOf(available, maxGlyphPixels) else available
        if (size <= 0) return
        val left = paddingLeft + (width - paddingLeft - paddingRight - size) / 2
        val top = paddingTop + (height - paddingTop - paddingBottom - size) / 2
        glyph.setBounds(left, top, left + size, top + size)
        glyph.draw(canvas)
    }
}

internal object RftvIconResources {
    fun control(kind: String): Int = when (kind) {
        "wifi" -> R.drawable.lucide_wifi
        "bluetooth" -> R.drawable.lucide_bluetooth
        "theme" -> R.drawable.lucide_contrast
        "memory" -> R.drawable.lucide_memory_stick
        "clock" -> R.drawable.lucide_clock
        "settings" -> R.drawable.lucide_settings
        "tv" -> R.drawable.lucide_tv_minimal
        "input" -> R.drawable.lucide_log_in
        "weather" -> R.drawable.lucide_cloud_sun
        "apps" -> R.drawable.lucide_layout_grid
        "plus" -> R.drawable.rftv_dock_plus
        else -> R.drawable.lucide_info
    }

    fun weather(code: Int?): Int = when (code) {
        null -> R.drawable.lucide_cloud_sun // generic forecast entry, not a claimed observation
        0, 1 -> R.drawable.lucide_sun
        2 -> R.drawable.lucide_cloud_sun
        45, 48 -> R.drawable.lucide_cloud_fog
        in 51..57 -> R.drawable.lucide_cloud_drizzle
        in 61..67, in 80..82 -> R.drawable.lucide_cloud_rain
        in 71..77, in 85..86 -> R.drawable.lucide_cloud_snow
        in 95..99 -> R.drawable.lucide_cloud_lightning
        else -> R.drawable.lucide_cloud
    }
}

/** Shared Lucide icons for controls, settings, and the all-apps Dock tile. */
internal class RftvControlIconView(context: Context, kind: String, maxGlyphPixels: Int = 0) :
    RftvGlyphView(context, RftvIconResources.control(kind),
        RftvDesignSystem.ColorTokens.CONTROL_CENTER_ICON, maxGlyphPixels)
