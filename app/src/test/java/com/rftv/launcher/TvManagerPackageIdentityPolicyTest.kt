package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvManagerPackageIdentityPolicyTest {
    private val digest = "a".repeat(64)

    @Test
    fun sameInstallAndSignerCanRestoreAcrossAppUpdates() {
        assertTrue(TvManagerPackageIdentityPolicy.matches(100L, digest, 100L, digest))
    }

    @Test
    fun reinstallOrSignerChangeBlocksRestore() {
        assertFalse(TvManagerPackageIdentityPolicy.matches(100L, digest, 200L, digest))
        assertFalse(TvManagerPackageIdentityPolicy.matches(100L, digest, 100L, "b".repeat(64)))
        assertFalse(TvManagerPackageIdentityPolicy.matches(0L, "", 100L, digest))
    }

    @Test
    fun legacyRestoreRequiresSameFirmwareAndRftvDisabledState() {
        assertTrue(TvManagerPackageIdentityPolicy.canRestoreLegacy(true, 3, true))
        assertFalse(TvManagerPackageIdentityPolicy.canRestoreLegacy(false, 3, true))
        assertFalse(TvManagerPackageIdentityPolicy.canRestoreLegacy(true, 0, true))
        assertFalse(TvManagerPackageIdentityPolicy.canRestoreLegacy(true, 3, false))
        assertTrue(TvManagerPackageIdentityPolicy.canCloseLegacySnapshot(true, 0, 0))
        assertFalse(TvManagerPackageIdentityPolicy.canCloseLegacySnapshot(false, 0, 0))
        assertFalse(TvManagerPackageIdentityPolicy.canCloseLegacySnapshot(true, 3, 0))
    }
}
