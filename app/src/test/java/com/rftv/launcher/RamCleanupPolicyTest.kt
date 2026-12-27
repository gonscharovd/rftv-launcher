package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class RamCleanupPolicyTest {
    @Test fun reportsMeasuredMemoryAfterOneSuccessfulCleanup() {
        val samples = listOf(RamCleanupPolicy.Memory(1000, 200), RamCleanupPolicy.Memory(1000, 375)).iterator()
        var calls = 0
        var settled = false
        val result = RamCleanupPolicy.run({ samples.next() }, { calls++; RamCleanupPolicy.Outcome.COMPLETED }) { settled = true }
        assertEquals(1, calls)
        assertTrue(settled)
        assertEquals(80, result.before!!.usedPercent)
        assertEquals(62, result.after!!.usedPercent)
        assertEquals(175L, result.deltaBytes)
    }

    @Test fun neverClaimsMemoryGainOnMissingAccessOrFailedCommand() {
        for (outcome in listOf(RamCleanupPolicy.Outcome.NO_ACCESS, RamCleanupPolicy.Outcome.FAILED)) {
            val result = RamCleanupPolicy.run({ RamCleanupPolicy.Memory(1000, 500) }, { outcome }) { fail("Must not settle after failure") }
            assertEquals(outcome, result.outcome)
            assertNull(result.deltaBytes)
        }
        assertEquals(RamCleanupPolicy.Outcome.FAILED,
            RamCleanupPolicy.run({ error("unavailable") }, { error("failed") }, {}).outcome)
    }

    @Test fun reportsZeroOrNegativeChangeAndRejectsBadMemoryReadings() {
        val outcome = RamCleanupPolicy.Outcome.COMPLETED
        val before = RamCleanupPolicy.Memory(1000, 500)
        assertEquals(0L, RamCleanupPolicy.Result(outcome, before, before).deltaBytes)
        assertEquals(-100L, RamCleanupPolicy.Result(outcome, before, RamCleanupPolicy.Memory(1000, 400)).deltaBytes)
        assertNull(RamCleanupPolicy.Result(outcome, before, null).deltaBytes)
        assertNull(RamCleanupPolicy.Result(outcome, before, RamCleanupPolicy.Memory(999, 500)).deltaBytes)
        assertNull(RamCleanupPolicy.Result(outcome, before, RamCleanupPolicy.Memory(1000, 1001)).deltaBytes)
        assertFalse(RamCleanupPolicy.Memory(0, 0).hasValidMeasurement)
        assertFalse(RamCleanupPolicy.Memory(1000, -1).hasValidMeasurement)
        assertFalse(RamCleanupPolicy.Memory(1000, 1001).hasValidMeasurement)
        assertTrue(RamCleanupPolicy.Memory(1000, 0).hasValidMeasurement)
        assertTrue(RamCleanupPolicy.Memory(1000, 1000).hasValidMeasurement)
        assertEquals(0, RamCleanupPolicy.Memory(0, 0).usedPercent)
        assertEquals(0, RamCleanupPolicy.Memory(1000, 1001).usedPercent)
    }
}
