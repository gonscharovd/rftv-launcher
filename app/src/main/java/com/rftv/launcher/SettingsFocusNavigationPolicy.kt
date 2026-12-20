package com.rftv.launcher

internal data class FocusBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val width: Int get() = (right - left).coerceAtLeast(1)
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

internal enum class SettingsFocusDirection { LEFT, RIGHT, UP, DOWN }

/** Selects a deterministic nearest target without letting horizontal rows steal vertical focus. */
internal object SettingsFocusNavigationPolicy {
    fun nearestIndex(
        currentIndex: Int,
        bounds: List<FocusBounds>,
        direction: SettingsFocusDirection
    ): Int? {
        val current = bounds.getOrNull(currentIndex) ?: return null
        val candidates = bounds.indices.asSequence()
            .filter { it != currentIndex }
            .mapNotNull { index ->
                val candidate = bounds[index]
                val dx = candidate.centerX - current.centerX
                val dy = candidate.centerY - current.centerY
                val mainDistance = when (direction) {
                    SettingsFocusDirection.LEFT -> -dx
                    SettingsFocusDirection.RIGHT -> dx
                    SettingsFocusDirection.UP -> -dy
                    SettingsFocusDirection.DOWN -> dy
                }
                if (mainDistance <= 0) return@mapNotNull null
                val crossDistance = if (direction == SettingsFocusDirection.LEFT ||
                    direction == SettingsFocusDirection.RIGHT
                ) kotlin.math.abs(dy) else kotlin.math.abs(dx)
                if ((direction == SettingsFocusDirection.LEFT || direction == SettingsFocusDirection.RIGHT) &&
                    crossDistance.toFloat() > maxOf(current.height, candidate.height) * 0.75f
                ) return@mapNotNull null
                Triple(index, mainDistance, crossDistance)
            }
        return candidates.minWithOrNull(
            compareBy<Triple<Int, Int, Int>> { it.second }.thenBy { it.third }
        )?.first
    }
}
