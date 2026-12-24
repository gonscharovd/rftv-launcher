package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class TvManagerReconnectPolicyTest {
    @Test fun onlyPreviouslyAuthorizedIdentityCanTriggerOneAttempt() {
        val policy = TvManagerReconnectPolicy()
        assertFalse(policy.claim(false, true, false, false))
        assertFalse(policy.claim(true, false, false, false))
        assertFalse(policy.claim(true, true, true, false))
        assertFalse(policy.claim(true, true, false, true))
        assertTrue(policy.claim(true, true, false, false))
        assertFalse(policy.claim(true, true, false, false))
    }
    @Test fun explicitAttemptSuppressesAutomaticRetryEvenAfterFailure() {
        val policy = TvManagerReconnectPolicy()
        policy.markExplicitAttempt()
        assertFalse(policy.claim(true, true, false, false))
    }
}