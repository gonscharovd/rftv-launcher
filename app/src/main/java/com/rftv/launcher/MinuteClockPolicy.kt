package com.rftv.launcher

/** All visible clocks show HH:mm. Align callbacks to the wall-clock minute, not a periodic drift. */
internal object MinuteClockPolicy {
    private const val MINUTE_MS = 60_000L
    private const val DASHBOARD_MS = 15 * MINUTE_MS
    fun nextDelay(wallMillis: Long): Long {
        val withinMinute = ((wallMillis % MINUTE_MS) + MINUTE_MS) % MINUTE_MS
        return (MINUTE_MS - withinMinute + 25L).coerceAtLeast(50L)
    }

    /** Network refresh is elapsed time; wall clock/timezone corrections must not postpone it. */
    fun dashboardDue(lastRefreshElapsed: Long, nowElapsed: Long): Boolean =
        lastRefreshElapsed < 0L || nowElapsed < lastRefreshElapsed ||
            nowElapsed - lastRefreshElapsed >= DASHBOARD_MS
}
