package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperRetryPolicyTest {
    @Test
    fun retriesRespectCooldownAndStopAfterThreeRetries() {
        val policy = WallpaperRetryPolicy()
        assertTrue(policy.canAttempt("day", 0))
        policy.recordFailure("day", 0)
        assertFalse(policy.canAttempt("day", 29_999))
        assertTrue(policy.canAttempt("day", 30_000))
        policy.recordFailure("day", 30_000)
        assertFalse(policy.canAttempt("day", 149_999))
        assertTrue(policy.canAttempt("day", 150_000))
        policy.recordFailure("day", 150_000)
        assertFalse(policy.canAttempt("day", 449_999))
        assertTrue(policy.canAttempt("day", 450_000))
        policy.recordFailure("day", 450_000)
        assertTrue(policy.isExhausted("day"))
        assertFalse(policy.canAttempt("day", Long.MAX_VALUE))
    }

    @Test
    fun successAndExplicitSelectionResetOnlyTheAffectedKey() {
        val policy = WallpaperRetryPolicy()
        policy.recordFailure("day", 0)
        policy.recordFailure("night", 0)
        policy.recordSuccess("day")
        assertTrue(policy.canAttempt("day", 1))
        assertFalse(policy.canAttempt("night", 1))
        policy.reset("night")
        assertTrue(policy.canAttempt("night", 1))
    }
}
