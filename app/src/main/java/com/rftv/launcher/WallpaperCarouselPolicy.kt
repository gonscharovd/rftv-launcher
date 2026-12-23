package com.rftv.launcher

/** Pure selection rules for the user-configurable wallpaper carousel. */
internal object WallpaperCarouselPolicy {
    val INTERVAL_OPTIONS_MINUTES = listOf(1, 5, 10, 30, 60)

    fun nextEnabledIndex(current: Int, enabled: Set<Int>, itemCount: Int): Int {
        if (itemCount <= 0 || enabled.isEmpty()) return current.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        for (step in 1..itemCount) {
            val candidate = (current + step) % itemCount
            if (candidate in enabled) return candidate
        }
        return current.coerceIn(0, itemCount - 1)
    }

    fun toggleEnabled(current: Set<Int>, index: Int, itemCount: Int): Set<Int> {
        if (index !in 0 until itemCount) return current.toSet()
        val updated = current.toMutableSet()
        if (index in updated) {
            if (updated.size > 1) updated.remove(index)
        } else {
            updated.add(index)
        }
        return updated.filter { it in 0 until itemCount }.toSet()
    }

    /** Preserve explicit memberships from previous versions. A previously static
     * wallpaper with no stored set migrates to a one-photo carousel, not all ten. */
    fun initialEnabledIndices(raw: Set<String>?, previouslyRunning: Boolean, selected: Int, itemCount: Int): Set<Int> {
        val explicit = raw?.mapNotNull { it.toIntOrNull()?.takeIf { index -> index in 0 until itemCount } }?.toSet()
        if (!explicit.isNullOrEmpty()) return explicit
        if (itemCount <= 0) return emptySet()
        return if (previouslyRunning) (0 until itemCount).toSet()
            else setOf(selected.coerceIn(0, itemCount - 1))
    }

    fun parseEnabledIndices(raw: Set<String>?, itemCount: Int): Set<Int> {
        val parsed = raw?.mapNotNull { it.toIntOrNull()?.takeIf { index -> index in 0 until itemCount } }?.toSet()
        return parsed?.takeIf { it.isNotEmpty() } ?: (0 until itemCount).toSet()
    }
}
