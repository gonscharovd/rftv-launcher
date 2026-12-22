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

    private val DIGEST = Regex("[0-9a-f]{64}")
}
