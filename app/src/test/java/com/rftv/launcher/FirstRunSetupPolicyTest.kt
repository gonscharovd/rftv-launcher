package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class FirstRunSetupPolicyTest {
    @Test fun onlyFreshInstallWithEmptyPreferencesStartsSetup() {
        assertTrue(FirstRunSetupPolicy.shouldShow(null, false, 100, 100))
        assertFalse(FirstRunSetupPolicy.shouldShow(null, true, 100, 100))
        assertFalse(FirstRunSetupPolicy.shouldShow(null, false, 100, 200))
        assertFalse(FirstRunSetupPolicy.shouldShow(null, false, 0, 0))
        assertFalse(FirstRunSetupPolicy.shouldShow(null, false, 0, -1))
    }

    @Test fun interruptedSetupCanResumeButCompletionNeverRepeats() {
        assertTrue(FirstRunSetupPolicy.shouldShow(FirstRunSetupPolicy.PENDING, true, 100, 100))
        assertFalse(FirstRunSetupPolicy.shouldShow(FirstRunSetupPolicy.DONE, false, 100, 100))
        assertFalse(FirstRunSetupPolicy.shouldShow("unknown", false, 100, 100))
    }
}
