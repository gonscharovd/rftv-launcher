package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class PreExistingEnableTest {
    @Test fun familyRecoveryScopeExcludesPreviouslyDisabledPackages() {
        for (missing in listOf(null, "", " ")) {
            assertFalse(PackageOperationPolicy.matchesRestoreScope(true, missing))
            assertTrue(PackageOperationPolicy.matchesRestoreScope(false, missing))
        }
        assertTrue(PackageOperationPolicy.matchesRestoreScope(true, "verified-operation"))
        assertTrue(PackageOperationPolicy.matchesRestoreScope(false, "verified-operation"))
    }

    @Test fun onlyVerifiedGreenOrYellowAndExplicitDisabledStatesAreEligible() {
        fun allowed(color: PackageTrafficLightPolicy.Status, state: Int, suspended: Boolean = false,
                    checked: Boolean = true, access: Boolean = true, pending: Boolean = false) =
            PackageOperationPolicy.canEnablePreExisting(color, state, false, suspended, checked, access, pending)
        val yellow = PackageTrafficLightPolicy.Status.YELLOW
        assertTrue(allowed(yellow, 3))
        assertTrue(allowed(PackageTrafficLightPolicy.Status.GREEN, 2))
        assertFalse(allowed(PackageTrafficLightPolicy.Status.RED, 3))
        for (state in listOf(0, 1, 4, -1)) assertFalse(allowed(yellow, state))
        assertFalse(allowed(yellow, 3, suspended = true))
        assertFalse(allowed(yellow, 3, checked = false))
        assertFalse(allowed(yellow, 3, access = false))
        assertFalse(allowed(yellow, 3, pending = true))
    }

    @Test fun responseFailureAndJournalFailureRollBackToExactDisabledState() {
        for (binderFailed in listOf(true, false)) {
            var state = 3
            var closed: Boolean? = null
            val outcome = PreExistingEnableTransaction.execute(3, {
                state = 1
                if (binderFailed) error("Binder disconnected after writing")
                true
            }, { state }, { state = 3; true }, { enabled ->
                if (enabled) false else { closed = false; true }
            })
            assertEquals(PreExistingEnableTransaction.Result.ROLLED_BACK, outcome)
            assertEquals(3, state)
            assertEquals(false, closed)
        }
    }

    @Test fun failedRollbackRetainsRecordAndLeavesUnexpectedStateAlone() {
        for (observed in listOf(1, 4)) {
            var rollbackCalls = 0
            val outcome = PreExistingEnableTransaction.execute(2, { false }, { observed },
                { rollbackCalls++; false }, { fail("Must retain rollback record"); false })
            assertEquals(PreExistingEnableTransaction.Result.RECOVERY_REQUIRED, outcome)
            assertEquals(if (observed == 1) 1 else 0, rollbackCalls)
        }
    }
}
