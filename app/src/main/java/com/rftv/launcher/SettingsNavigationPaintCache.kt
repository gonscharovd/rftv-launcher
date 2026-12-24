package com.rftv.launcher

/** Per-settings-surface cache; unchanged rows need no new drawable or text paint. */
internal class SettingsNavigationPaintCache {
    private data class Visual(val focused: Boolean, val selected: Boolean, val dark: Boolean, val scale: Int)
    private val previous = mutableMapOf<Int, Visual>()

    fun shouldPaint(index: Int, focused: Boolean, selected: Boolean, dark: Boolean, scale: Int): Boolean {
        val current = Visual(focused, selected, dark, scale)
        return previous.put(index, current) != current
    }
}