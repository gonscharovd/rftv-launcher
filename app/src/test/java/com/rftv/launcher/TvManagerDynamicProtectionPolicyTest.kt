package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvManagerDynamicProtectionPolicyTest {
    @Test
    fun unknownLookupIsProtected() {
        assertTrue(TvManagerDynamicProtectionPolicy.isProtected("com.vendor.package", null))
    }

    @Test
    fun discoveredCriticalPackagesAreProtected() {
        assertTrue(TvManagerDynamicProtectionPolicy.isProtected(
            "com.android.settings", setOf("com.android.settings", "com.android.systemui")
        ))
        assertFalse(TvManagerDynamicProtectionPolicy.isProtected(
            "com.vendor.optional", setOf("com.android.settings", "com.android.systemui")
        ))
    }
}
