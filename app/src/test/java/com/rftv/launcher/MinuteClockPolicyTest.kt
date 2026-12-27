package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class MinuteClockPolicyTest {
    @Test fun clockTicksJustAfterTheNextMinuteBoundaryWithoutDrift() {
        assertEquals(60_025L, MinuteClockPolicy.nextDelay(0L))
        assertEquals(30_025L, MinuteClockPolicy.nextDelay(30_000L))
        assertEquals(50L, MinuteClockPolicy.nextDelay(59_999L))
        assertEquals(50L, MinuteClockPolicy.nextDelay(-1L))
        for (start in listOf(0L, 15_000L, 30_999L, 59_999L)) {
            var current = start
            var count = 0
            while (current < start + 3_600_000L) {
                val next = current + MinuteClockPolicy.nextDelay(current)
                assertTrue(next / 60_000L > current / 60_000L)
                assertTrue(next % 60_000L in 25L..49L)
                current = next
                count++
            }
            assertTrue(count in 60..61)
        }
    }

    @Test fun dashboardUsesElapsedTimeAndNeverStarvesAfterClockCorrection() {
        assertTrue(MinuteClockPolicy.dashboardDue(-1L, 0L))
        assertFalse(MinuteClockPolicy.dashboardDue(0L, 899_999L))
        assertTrue(MinuteClockPolicy.dashboardDue(0L, 900_000L))
        assertFalse(MinuteClockPolicy.dashboardDue(1_000_000L, 1_899_999L))
        assertTrue(MinuteClockPolicy.dashboardDue(1_000_000L, 1_900_000L))
        assertTrue(MinuteClockPolicy.dashboardDue(1_000_000L, 0L))
    }
}
