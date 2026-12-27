package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class PackageOperationPolicyTest {
    private val safeCandidate = PackageOperationPolicy.Candidate(
        packageName = "com.vendor.optional.demo",
        isOwnPackage = false,
        isProtected = false,
        exactDeviceProfileMatch = true,
        explicitlyVerifiedOptional = true,
        confidence = PackageOperationPolicy.Confidence.HIGH,
        dependenciesChecked = true,
        hasUnresolvedDependencies = false,
        currentlyEnabled = true,
        hasOriginalState = true
    )

    private val adbAccess = PackageOperationPolicy.Access(
        mode = PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL,
        packageStateChange = true,
        hidePackage = false,
        verified = true
    )

    @Test
    fun allowsOnlyFullyVerifiedOptionalPackageWithPrivilegedAccess() {
        val result = PackageOperationPolicy.canDisable(safeCandidate, adbAccess)
        assertTrue(result.allowed)
    }

    @Test
    fun deniesWhenTransportSourceIsUnknownEvenIfCapabilityFlagsAreSet() {
        val unknownSource = PackageOperationPolicy.Access(
            PackageOperationPolicy.AccessMode.NONE,
            packageStateChange = true,
            hidePackage = false,
            verified = true
        )
        assertFalse(PackageOperationPolicy.canDisable(safeCandidate, unknownSource).allowed)
        assertFalse(PackageOperationPolicy.canRestore(
            safeCandidate.packageName, false, false, true, true, unknownSource
        ).allowed)
    }

    @Test
    fun deniesWhenAccessIsOnlyOrdinaryApplication() {
        val access = PackageOperationPolicy.Access(
            PackageOperationPolicy.AccessMode.NONE,
            packageStateChange = false,
            hidePackage = false,
            verified = false
        )
        assertFalse(PackageOperationPolicy.canDisable(safeCandidate, access).allowed)
    }

    @Test
    fun deniesCriticalUnknownLowConfidenceAndUnmatchedPackages() {
        val critical = safeCandidate.copy(isProtected = true)
        val unknown = safeCandidate.copy(explicitlyVerifiedOptional = false)
        val lowConfidence = safeCandidate.copy(confidence = PackageOperationPolicy.Confidence.LOW)
        val unmatched = safeCandidate.copy(exactDeviceProfileMatch = false)

        assertFalse(PackageOperationPolicy.canDisable(critical, adbAccess).allowed)
        assertFalse(PackageOperationPolicy.canDisable(unknown, adbAccess).allowed)
        assertFalse(PackageOperationPolicy.canDisable(lowConfidence, adbAccess).allowed)
        assertFalse(PackageOperationPolicy.canDisable(unmatched, adbAccess).allowed)
    }

    @Test
    fun deniesUnresolvedDependenciesAlreadyDisabledAndMissingSnapshot() {
        assertFalse(PackageOperationPolicy.canDisable(
            safeCandidate.copy(hasUnresolvedDependencies = true), adbAccess
        ).allowed)
        assertFalse(PackageOperationPolicy.canDisable(
            safeCandidate.copy(currentlyEnabled = false), adbAccess
        ).allowed)
        assertFalse(PackageOperationPolicy.canDisable(
            safeCandidate.copy(hasOriginalState = false), adbAccess
        ).allowed)
    }

    @Test
    fun restoreRequiresRftvOwnershipAndOriginalSnapshot() {
        assertTrue(PackageOperationPolicy.canRestore(
            safeCandidate.packageName, false, false, safeCandidate.hasOriginalState, true, adbAccess
        ).allowed)
        assertFalse(PackageOperationPolicy.canRestore(
            safeCandidate.packageName, false, false, safeCandidate.hasOriginalState, false, adbAccess
        ).allowed)
        assertFalse(PackageOperationPolicy.canRestore(
            safeCandidate.packageName, false, false, false, true, adbAccess
        ).allowed)
    }

    @Test
    fun manualModeStillConfirmsReviewedPackagesWithoutFalseUnknownWarning() {
        val reviewed = PackageOperationPolicy.canDisable(
            safeCandidate, adbAccess, PackageOperationPolicy.Mode.MANUAL
        )
        assertTrue(reviewed.allowed)
        assertTrue(reviewed.reason.contains("прошёл проверку профиля"))
    }

    @Test
    fun manualModeRejectsUnknownLowConfidencePackagesAndKeepsHardProtection() {
        val unknown = safeCandidate.copy(
            exactDeviceProfileMatch = false,
            explicitlyVerifiedOptional = false,
            confidence = PackageOperationPolicy.Confidence.LOW,
            dependenciesChecked = false,
            hasUnresolvedDependencies = true
        )
        val manual = PackageOperationPolicy.canDisable(
            unknown, adbAccess, PackageOperationPolicy.Mode.MANUAL
        )
        assertFalse(manual.allowed)
        assertTrue(manual.reason.contains("низкой уверенностью"))

        val automatic = PackageOperationPolicy.canDisable(
            unknown, adbAccess, PackageOperationPolicy.Mode.AUTOMATIC
        )
        assertFalse(automatic.allowed)

        val protected = PackageOperationPolicy.canDisable(
            unknown.copy(isProtected = true), adbAccess, PackageOperationPolicy.Mode.MANUAL
        )
        assertFalse(protected.allowed)
    }

    @Test
    fun mediumConfidenceStillRequiresAnExactVerifiedProfileAndCheckedDependencies() {
        val candidate = safeCandidate.copy(confidence = PackageOperationPolicy.Confidence.MEDIUM)
        assertFalse(PackageOperationPolicy.canDisable(candidate, adbAccess).allowed)
        assertTrue(PackageOperationPolicy.canDisable(candidate, adbAccess, PackageOperationPolicy.Mode.MANUAL).allowed)
        assertFalse(PackageOperationPolicy.canDisable(candidate.copy(dependenciesChecked = false),
            adbAccess, PackageOperationPolicy.Mode.MANUAL).allowed)
    }

    @Test
    fun manualModeRejectsEachMissingProfileGuarantee() {
        for (candidate in listOf(
            safeCandidate.copy(explicitlyVerifiedOptional = false),
            safeCandidate.copy(dependenciesChecked = false),
            safeCandidate.copy(hasUnresolvedDependencies = true)
        )) {
            assertFalse(PackageOperationPolicy.canDisable(
                candidate, adbAccess, PackageOperationPolicy.Mode.MANUAL
            ).allowed)
        }
    }

    @Test
    fun corroboratedYellowRequiresManualConfirmationAccessAndIntactGuards() {
        val candidate = safeCandidate.copy(exactDeviceProfileMatch = false, explicitlyVerifiedOptional = false,
            confidence = PackageOperationPolicy.Confidence.MEDIUM, corroboratedManualObservation = true)
        fun manual(value: PackageOperationPolicy.Candidate) =
            PackageOperationPolicy.canDisable(value, adbAccess, PackageOperationPolicy.Mode.MANUAL)
        assertTrue(manual(candidate).allowed)
        assertTrue(manual(candidate).reason.contains("подтверждением"))
        assertFalse(PackageOperationPolicy.canDisable(candidate, adbAccess).allowed)
        assertFalse(PackageOperationPolicy.canDisable(candidate, adbAccess.copy(verified = false),
            PackageOperationPolicy.Mode.MANUAL).allowed)
        for (blocked in listOf(
            candidate.copy(isProtected = true), candidate.copy(isOwnPackage = true),
            candidate.copy(corroboratedManualObservation = false), candidate.copy(hasOriginalState = false),
            candidate.copy(dependenciesChecked = false), candidate.copy(hasUnresolvedDependencies = true),
            candidate.copy(currentlyEnabled = false), candidate.copy(confidence = PackageOperationPolicy.Confidence.LOW)
        )) assertFalse(manual(blocked).allowed)
    }

    @Test
    fun missingProfileAndMissingReportsBlockBothModesEvenWithHighConfidence() {
        val unmatched = safeCandidate.copy(exactDeviceProfileMatch = false)
        for (mode in PackageOperationPolicy.Mode.entries) {
            val decision = PackageOperationPolicy.canDisable(unmatched, adbAccess, mode)
            assertFalse(decision.allowed)
            assertTrue(decision.reason.contains("только анализ"))
        }
    }

    @Test
    fun manualToggleOnlyDisablesEnabledSafePackagesOrRestoresRftvOwnedSnapshots() {
        assertFalse(ManualPackageTogglePolicy.isEnabled(
            channelReady = true,
            currentlyDisabled = true,
            hasRftvSnapshot = false,
            canDisable = true
        ))
        assertTrue(ManualPackageTogglePolicy.action(true, false) == ManualPackageTogglePolicy.Action.NONE)

        assertTrue(ManualPackageTogglePolicy.isEnabled(
            channelReady = true,
            currentlyDisabled = true,
            hasRftvSnapshot = true,
            canDisable = false
        ))
        assertTrue(ManualPackageTogglePolicy.action(true, true) == ManualPackageTogglePolicy.Action.RESTORE)

        assertTrue(ManualPackageTogglePolicy.isEnabled(
            channelReady = true,
            currentlyDisabled = false,
            hasRftvSnapshot = false,
            canDisable = true
        ))
        assertTrue(ManualPackageTogglePolicy.action(false, false) == ManualPackageTogglePolicy.Action.DISABLE)

        assertFalse(ManualPackageTogglePolicy.isEnabled(
            channelReady = true,
            currentlyDisabled = false,
            hasRftvSnapshot = false,
            canDisable = false
        ))
        assertFalse(ManualPackageTogglePolicy.isEnabled(
            channelReady = true,
            currentlyDisabled = false,
            hasRftvSnapshot = true,
            canDisable = true
        ))
        assertFalse(ManualPackageTogglePolicy.isEnabled(
            channelReady = false,
            currentlyDisabled = true,
            hasRftvSnapshot = true,
            canDisable = false
        ))
    }

    @Test
    fun automaticBatchRequiresExactlyTheConfirmedCandidateSet() {
        assertTrue(PackageOperationPolicy.matchesConfirmedBatch(listOf("a", "b"), listOf("b", "a")))
        assertFalse(PackageOperationPolicy.matchesConfirmedBatch(listOf("a"), listOf("a", "b")))
        assertFalse(PackageOperationPolicy.matchesConfirmedBatch(listOf("a", "b"), listOf("a")))
        assertFalse(PackageOperationPolicy.matchesConfirmedBatch(listOf("a"), listOf("b")))
        assertFalse(PackageOperationPolicy.matchesConfirmedBatch(emptyList(), emptyList()))
        assertFalse(PackageOperationPolicy.matchesConfirmedBatch(listOf("a", "a"), listOf("a")))
        assertFalse(PackageOperationPolicy.matchesConfirmedBatch(listOf("a"), listOf("a", "a")))
    }

    @Test
    fun actualBatchRollbackRestoresFailedActiveSnapshotFirstThenReversesEarlierChanges() {
        assertEquals(emptyList<String>(), PackageOperationPolicy.rollbackTargets(emptyList(), null))
        assertEquals(listOf("failed"), PackageOperationPolicy.rollbackTargets(emptyList(), "failed"))
        assertEquals(listOf("c", "b", "a"), PackageOperationPolicy.rollbackTargets(listOf("a", "b", "c"), null))
        assertEquals(listOf("failed", "c", "b", "a"),
            PackageOperationPolicy.rollbackTargets(listOf("a", "b", "c"), "failed"))
        assertEquals(listOf("b", "a"), PackageOperationPolicy.rollbackTargets(listOf("a", "b"), "b"))
    }

    @Test
    fun enabledSettingRoundTripsKnownAndroidStates() {
        PackageOperationPolicy.EnabledSetting.entries.forEach {
            assertTrue(PackageOperationPolicy.EnabledSetting.from(it.value) == it)
        }
        assertTrue(PackageOperationPolicy.EnabledSetting.from(99) == null)
    }
    @Test
    fun platformRedRulesCannotBeSelectedInManualOrAutomaticMode() {
        val protectedMetadata = listOf(
            Triple("android.uid.system", false, false),
            Triple(null, true, false),
            Triple(null, false, true)
        )
        protectedMetadata.forEach { (sharedUid, persistent, tvInput) ->
            val hardProtected = PackageAnalysisPolicy.isHardProtectedMetadata(
                sharedUserId = sharedUid,
                isPersistent = persistent,
                providesTvInputService = tvInput
            )
            assertTrue(hardProtected)
            val candidate = safeCandidate.copy(isProtected = hardProtected)
            assertFalse(PackageOperationPolicy.canDisable(
                candidate, adbAccess, PackageOperationPolicy.Mode.MANUAL
            ).allowed)
            assertFalse(PackageOperationPolicy.canDisable(
                candidate, adbAccess, PackageOperationPolicy.Mode.AUTOMATIC
            ).allowed)
        }
    }


    @Test
    fun individualOptionalFeatureNeverAllowsAutomaticOrExactProfile() {
        val donor = safeCandidate.copy(
            exactDeviceProfileMatch = false, explicitlyVerifiedOptional = false,
            confidence = PackageOperationPolicy.Confidence.MEDIUM,
            corroboratedManualObservation = true, individualWarningOnly = true
        )
        assertTrue(PackageOperationPolicy.canDisable(donor, adbAccess, PackageOperationPolicy.Mode.MANUAL).allowed)
        assertFalse(PackageOperationPolicy.canDisable(donor, adbAccess, PackageOperationPolicy.Mode.AUTOMATIC).allowed)
        assertFalse(PackageOperationPolicy.canDisable(donor.copy(isProtected = true), adbAccess, PackageOperationPolicy.Mode.MANUAL).allowed)
        assertFalse(PackageOperationPolicy.canDisable(donor.copy(hasUnresolvedDependencies = true), adbAccess, PackageOperationPolicy.Mode.MANUAL).allowed)
        assertFalse(PackageOperationPolicy.canDisable(safeCandidate.copy(individualWarningOnly = true), adbAccess, PackageOperationPolicy.Mode.AUTOMATIC).allowed)
        assertFalse(PackageOperationPolicy.canDisable(safeCandidate.copy(individualWarningOnly = true), adbAccess, PackageOperationPolicy.Mode.MANUAL).allowed)
    }
}
