package com.rftv.launcher

/** Burn-in mitigation uses small quarter-hour offsets, not a continuous idle animation. */
internal object ScreensaverClockDriftPolicy {
    const val TRANSITION_MS = 350L
    data class Position(val xDp: Int, val yDp: Int)
    data class Update(val phase: Int, val position: Position, val animate: Boolean)

    fun phase(minute: Int): Int = (minute.coerceIn(0, 59) / 15) % 4
    fun position(phase: Int): Position = when (phase) {
        1 -> Position(5, 0)
        2 -> Position(5, 4)
        3 -> Position(0, 4)
        else -> Position(0, 0)
    }

    fun update(previousPhase: Int, minute: Int): Update? {
        val next = phase(minute)
        if (next == previousPhase) return null
        return Update(next, position(next), animate = previousPhase in 0..3)
    }
}