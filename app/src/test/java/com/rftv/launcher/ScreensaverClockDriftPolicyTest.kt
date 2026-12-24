package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ScreensaverClockDriftPolicyTest {
    @Test fun firstRenderAndResumeSnapWithoutStartingFrameAnimation() {
        val update = requireNotNull(ScreensaverClockDriftPolicy.update(-1, 17))
        assertEquals(1, update.phase)
        assertEquals(ScreensaverClockDriftPolicy.Position(5, 0), update.position)
        assertFalse(update.animate)
        assertNull(ScreensaverClockDriftPolicy.update(update.phase, 29))
    }

    @Test fun driftStillChangesQuarterHourlyWithShortBoundedTransition() {
        val offsets = listOf(0, 15, 30, 45).map { ScreensaverClockDriftPolicy.phase(it) }
            .map(ScreensaverClockDriftPolicy::position)
        assertEquals(4, offsets.toSet().size)
        val update = requireNotNull(ScreensaverClockDriftPolicy.update(1, 30))
        assertTrue(update.animate)
        assertEquals(2, update.phase)
        assertTrue(ScreensaverClockDriftPolicy.TRANSITION_MS in 1..500)
        for (minute in 30..44) assertNull(ScreensaverClockDriftPolicy.update(2, minute))
        assertEquals(0, ScreensaverClockDriftPolicy.update(3, 0)?.phase)
    }
}