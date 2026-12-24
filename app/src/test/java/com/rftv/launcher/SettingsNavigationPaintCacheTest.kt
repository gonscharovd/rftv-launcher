package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class SettingsNavigationPaintCacheTest {
    @Test fun focusOnlyRepaintsRowsWhoseVisualStateChanged() {
        val cache = SettingsNavigationPaintCache()
        fun render(focus: Int, selected: Int, dark: Boolean = true, scale: Int = 100) =
            (0 until 5).filter { cache.shouldPaint(it, focus == it, selected == it, dark, scale) }
        assertEquals(listOf(0, 1, 2, 3, 4), render(0, 0))
        assertEquals(emptyList<Int>(), render(0, 0))
        assertEquals(listOf(0), render(-1, 0))
        assertEquals(listOf(0, 1), render(1, 1))
        assertEquals(emptyList<Int>(), render(1, 1))
        assertEquals(listOf(0, 1, 2, 3, 4), render(1, 1, dark = false))
        assertEquals(listOf(0, 1, 2, 3, 4), render(1, 1, dark = false, scale = 125))
    }
}