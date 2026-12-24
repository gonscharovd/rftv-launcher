package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvManagerPackageIdentityPolicyTest {
    private val digest = "a".repeat(64)

    @Test
    fun catalogueIndependentRecoveryRequiresEveryPieceOfPositiveProof() {
        val proof = TvManagerPackageIdentityPolicy.OwnedRestoreProof(
            true, true, true, true, 0, true, false, false, 3, false, false, false, true)
        val allows = TvManagerPackageIdentityPolicy::canRestoreAfterCatalogueChange
        assertTrue(allows(proof))
        assertTrue(allows(proof.copy(originalEnabledSetting = 1)))
        listOf(
            proof.copy(authenticatedDisable = false),
            proof.copy(sameFirmware = false),
            proof.copy(identityMatches = false),
            proof.copy(primaryUser = false),
            proof.copy(originalEnabledSetting = 2),
            proof.copy(originalEnabledSetting = 3),
            proof.copy(originalEnabledSetting = 4),
            proof.copy(originallyEnabled = false),
            proof.copy(originallyHidden = true),
            proof.copy(enableRollback = true),
            proof.copy(currentEnabledSetting = 2),
            proof.copy(currentEnabledSetting = 4),
            proof.copy(currentEnabledSetting = 1),
            proof.copy(currentlyEnabled = true),
            proof.copy(suspended = true),
            proof.copy(protectedOrUnverifiedRole = true),
            proof.copy(soleUidOwner = false)
        ).forEach { assertFalse(it.toString(), allows(it)) }
    }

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
