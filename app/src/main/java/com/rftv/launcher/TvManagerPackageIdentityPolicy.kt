package com.rftv.launcher

/** Conservative package identity checks used before restoring saved PackageManager state. */
internal object TvManagerPackageIdentityPolicy {
    fun matches(
        savedFirstInstallTime: Long,
        savedSigningCertificateSha256: String,
        currentFirstInstallTime: Long,
        currentSigningCertificateSha256: String
    ): Boolean =
        savedFirstInstallTime > 0L &&
            savedFirstInstallTime == currentFirstInstallTime &&
            DIGEST.matches(savedSigningCertificateSha256) &&
            savedSigningCertificateSha256 == currentSigningCertificateSha256

    fun canRestoreLegacy(
        deviceFingerprintMatches: Boolean,
        currentEnabledSetting: Int,
        journalHasDisableEvidence: Boolean
    ): Boolean =
        deviceFingerprintMatches &&
            currentEnabledSetting == PackageOperationPolicy.EnabledSetting.DISABLED_USER.value &&
            journalHasDisableEvidence

    fun canCloseLegacySnapshot(
        snapshotWasRecorded: Boolean,
        currentEnabledSetting: Int,
        originalEnabledSetting: Int
    ): Boolean =
        snapshotWasRecorded && currentEnabledSetting == originalEnabledSetting

    /** Settings-only recovery of a previously enabled package, not permission to disable it. */
    data class OwnedRestoreProof(
        val authenticatedDisable: Boolean,
        val sameFirmware: Boolean,
        val identityMatches: Boolean,
        val primaryUser: Boolean,
        val originalEnabledSetting: Int,
        val originallyEnabled: Boolean,
        val originallyHidden: Boolean,
        val enableRollback: Boolean,
        val currentEnabledSetting: Int,
        val currentlyEnabled: Boolean,
        val suspended: Boolean,
        val protectedOrUnverifiedRole: Boolean,
        val soleUidOwner: Boolean
    )

    fun canRestoreAfterCatalogueChange(proof: OwnedRestoreProof): Boolean =
        proof.authenticatedDisable && proof.sameFirmware && proof.identityMatches &&
            proof.primaryUser && proof.originalEnabledSetting in 0..1 &&
            proof.originallyEnabled && !proof.originallyHidden && !proof.enableRollback &&
            proof.currentEnabledSetting == PackageOperationPolicy.EnabledSetting.DISABLED_USER.value &&
            !proof.currentlyEnabled && !proof.suspended && !proof.protectedOrUnverifiedRole &&
            proof.soleUidOwner

    private val DIGEST = Regex("[0-9a-f]{64}")
}
