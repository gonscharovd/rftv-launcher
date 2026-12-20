package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvManagerBinderFailureRollbackTest {
    @Test
    fun binderExceptionAfterRemoteStateChangeImmediatelyRestoresSnapshot() {
        val original = 0
        var actualState = PackageState.DISABLED_USER
        var restoreCalls = 0
        var failureRecorded = false
        var rollbackRecorded: Boolean? = null
        var restoredRecorded = false

        val outcome = TvManagerBinderFailureRollback.execute(
            originalEnabledSetting = original,
            readCurrentState = { actualState },
            restore = {
                restoreCalls++
                actualState = original
                actualState == original
            },
            recordFailure = { failureRecorded = true },
            recordRollback = { observed, restored ->
                assertEquals(PackageState.DISABLED_USER, observed)
                rollbackRecorded = restored
            },
            recordRestored = { restoredRecorded = true }
        )

        assertTrue(outcome.rollbackAttempted)
        assertTrue(outcome.restored)
        assertEquals(1, restoreCalls)
        assertEquals(original, actualState)
        assertFalse(failureRecorded)
        assertEquals(true, rollbackRecorded)
        assertTrue(restoredRecorded)
    }

    @Test
    fun binderExceptionWithoutStateChangeRecordsFailureWithoutRollback() {
        var restoreCalls = 0
        var failureRecorded = false
        var rollbackRecorded = false
        val outcome = TvManagerBinderFailureRollback.execute(
            originalEnabledSetting = PackageState.DEFAULT,
            readCurrentState = { PackageState.DEFAULT },
            restore = { restoreCalls++; true },
            recordFailure = { failureRecorded = true },
            recordRollback = { _, _ -> rollbackRecorded = true },
            recordRestored = {}
        )

        assertFalse(outcome.rollbackAttempted)
        assertFalse(outcome.restored)
        assertEquals(0, restoreCalls)
        assertTrue(failureRecorded)
        assertFalse(rollbackRecorded)
    }

    @Test
    fun failedImmediateRollbackIsRecordedWithoutClosingSnapshot() {
        var rollbackRecorded: Boolean? = null
        var restoredRecorded = false
        val outcome = TvManagerBinderFailureRollback.execute(
            originalEnabledSetting = PackageState.DEFAULT,
            readCurrentState = { PackageState.DISABLED_USER },
            restore = { false },
            recordFailure = {},
            recordRollback = { observed, restored ->
                assertEquals(PackageState.DISABLED_USER, observed)
                rollbackRecorded = restored
            },
            recordRestored = { restoredRecorded = true }
        )

        assertTrue(outcome.rollbackAttempted)
        assertFalse(outcome.restored)
        assertEquals(false, rollbackRecorded)
        assertFalse(restoredRecorded)
    }

    @Test
    fun unreadableStateStillAttemptsConservativeRollback() {
        var restoreCalls = 0
        val outcome = TvManagerBinderFailureRollback.execute(
            originalEnabledSetting = PackageState.DEFAULT,
            readCurrentState = { Int.MIN_VALUE },
            restore = { restoreCalls++; true },
            recordFailure = {},
            recordRollback = { _, _ -> },
            recordRestored = {}
        )

        assertTrue(outcome.rollbackAttempted)
        assertTrue(outcome.restored)
        assertEquals(1, restoreCalls)
    }

    private object PackageState {
        const val DEFAULT = 0
        const val DISABLED_USER = 3
    }
}
