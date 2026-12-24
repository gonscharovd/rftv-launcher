package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class PackageTrafficLightPolicyTest {
    private val independentlyVerifiedExactProfilePackage = PackageTrafficLightPolicy.Facts(
        exactModelFirmwareProfileMatched = true,
        packageInExactProfile = true,
        verifiedOptional = true,
        confidenceHigh = true,
        dependenciesVerified = true
    )

    @Test
    fun unknownRemainsVisibleInLockedGroup() {
        val policy = PackageTrafficLightPolicy
        val rows = listOf(
            policy.inventoryStatus(true, PackageTrafficLightPolicy.Status.GREEN),
            policy.inventoryStatus(false, null),
            policy.inventoryStatus(false, PackageTrafficLightPolicy.Status.GREEN),
            policy.inventoryStatus(true, null)
        ).sortedBy(policy::sortOrder)
        assertEquals(listOf("Зелёный", "Красный", "Красный", "Красный"), rows.map(policy::label))
    }

    @Test
    fun everyCriticalSignalIsRedEvenWhenExactProfileMarksPackageGreen() {
        val critical = listOf(
            independentlyVerifiedExactProfilePackage.copy(isRftv = true),
            independentlyVerifiedExactProfilePackage.copy(isHomeLauncher = true),
            independentlyVerifiedExactProfilePackage.copy(isSystemUi = true),
            independentlyVerifiedExactProfilePackage.copy(isSettings = true),
            independentlyVerifiedExactProfilePackage.copy(isPackageInstallerOrManager = true),
            independentlyVerifiedExactProfilePackage.copy(isNetworkOrConnectivity = true),
            independentlyVerifiedExactProfilePackage.copy(isBluetooth = true),
            independentlyVerifiedExactProfilePackage.copy(isRemoteOrInput = true),
            independentlyVerifiedExactProfilePackage.copy(isInputMethod = true),
            independentlyVerifiedExactProfilePackage.copy(providesTvInputService = true),
            independentlyVerifiedExactProfilePackage.copy(sharedUserId = "android.uid.system"),
            independentlyVerifiedExactProfilePackage.copy(isPersistent = true),
            independentlyVerifiedExactProfilePackage.copy(isActiveScreensaver = true),
            independentlyVerifiedExactProfilePackage.copy(isCriticalOemOrSoc = true),
            independentlyVerifiedExactProfilePackage.copy(hardProtectedByPlatformPolicy = true)
        )

        critical.forEach { facts ->
            assertEquals(PackageTrafficLightPolicy.Status.RED, PackageTrafficLightPolicy.classify(facts))
        }
    }

    @Test
    fun exactModelFirmwareAndPackageMembershipAreRequiredForGreen() {
        assertEquals(
            PackageTrafficLightPolicy.Status.GREEN,
            PackageTrafficLightPolicy.classify(independentlyVerifiedExactProfilePackage)
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.RED,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(exactModelFirmwareProfileMatched = false)
            )
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.RED,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(packageInExactProfile = false)
            )
        )
    }

    @Test
    fun exactProfileStillNeedsIndependentOptionalityConfidenceAndDependencyChecks() {
        assertEquals(
            PackageTrafficLightPolicy.Status.RED,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(verifiedOptional = false)
            )
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.RED,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(confidenceHigh = false)
            )
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.RED,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(dependenciesVerified = false)
            )
        )
    }

    @Test
    fun onlyCorroboratedDonorWithLocalVerificationIsYellow() {
        val policy = PackageTrafficLightPolicy
        val donor = PackageTrafficLightPolicy.Facts(corroboratedManualObservation = true, dependenciesVerified = true)
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, policy.classify(donor))
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, policy.classify(donor.copy(dependenciesVerified = false)))
        val conflicting = donor.copy(conflictingEvidence = true)
        assertEquals(PackageTrafficLightPolicy.Status.RED, policy.classify(conflicting))
        assertEquals(false, policy.isProtected(conflicting))
        val captivePortal = donor.copy(isNetworkOrConnectivity = true)
        assertEquals(PackageTrafficLightPolicy.Status.RED, policy.classify(captivePortal))
        assertEquals(true, policy.isProtected(captivePortal))
        assertEquals(PackageTrafficLightPolicy.Status.RED, policy.classify(PackageTrafficLightPolicy.Facts()))
    }

    @Test
    fun systemUidIsRedButOtherSharedUidAloneDoesNotChangeClassification() {
        assertEquals(
            PackageTrafficLightPolicy.Status.RED,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(sharedUserId = "ANDROID.UID.SYSTEM")
            )
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.GREEN,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(sharedUserId = "com.vendor.shared")
            )
        )
    }

    @Test
    fun labelUsesExpectedRussianNames() {
        assertEquals("Красный", PackageTrafficLightPolicy.label(PackageTrafficLightPolicy.Status.RED))
        assertEquals("Жёлтый", PackageTrafficLightPolicy.label(PackageTrafficLightPolicy.Status.YELLOW))
        assertEquals("Зелёный", PackageTrafficLightPolicy.label(PackageTrafficLightPolicy.Status.GREEN))
    }
    @Test
    fun generatedProfileRequiresExactManufacturerModelFirmwareAndKnownBoard() {
        val profile = CleanYourTvReferenceDatabase.ProfileReference(
            id = "test-tv",
            title = "Test TV",
            manufacturer = "Acme",
            model = "Model X",
            board = "board-x",
            firmware = "FW-2026.12",
            android = "Android TV 14",
            source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/test-tv",
            packages = emptyList()
        )

        assertEquals(
            true,
            profile.matchesDevice(
                deviceManufacturer = "Acme",
                deviceModel = "Model X",
                deviceBoard = "board-x",
                firmwareCandidates = listOf("FW-2026.12 release-keys")
            )
        )
        assertEquals(
            false,
            profile.matchesDevice(
                deviceManufacturer = "Acme",
                deviceModel = "Model Y",
                deviceBoard = "board-x",
                firmwareCandidates = listOf("FW-2026.12")
            )
        )
        assertEquals(
            false,
            profile.matchesDevice(
                deviceManufacturer = "Acme",
                deviceModel = "Model X",
                deviceBoard = "board-x",
                firmwareCandidates = listOf("FW-2026.11")
            )
        )
        assertEquals(
            false,
            profile.matchesDevice(
                deviceManufacturer = "Acme",
                deviceModel = "Model X",
                deviceBoard = "board-other",
                firmwareCandidates = listOf("FW-2026.12")
            )
        )
    }

    @Test
    fun generatedProfileWithMissingFirmwareCannotMatch() {
        val profile = CleanYourTvReferenceDatabase.ProfileReference(
            id = "incomplete",
            title = "Incomplete",
            manufacturer = "Acme",
            model = "Model X",
            board = null,
            firmware = null,
            android = "Android TV 14",
            source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/incomplete",
            packages = emptyList()
        )

        assertEquals(
            false,
            profile.matchesDevice(
                deviceManufacturer = "Acme",
                deviceModel = "Model X",
                deviceBoard = "board-x",
                firmwareCandidates = listOf("FW-2026.12")
            )
        )
    }


    @Test fun displayRetainsEvidenceColorIndependentOfAuthorization() {
        val yellow = PackageTrafficLightPolicy.Status.YELLOW
        val green = PackageTrafficLightPolicy.Status.GREEN
        val red = PackageTrafficLightPolicy.Status.RED
        assertEquals(yellow, PackageTrafficLightPolicy.displayStatus(yellow, true, false, false))
        assertEquals(green, PackageTrafficLightPolicy.displayStatus(green, true, false, false))
        assertEquals(yellow, PackageTrafficLightPolicy.displayStatus(yellow, false, false, false))
        assertEquals(green, PackageTrafficLightPolicy.displayStatus(green, false, true, false))
        assertEquals(yellow, PackageTrafficLightPolicy.displayStatus(yellow, true, true, true))
        assertEquals(yellow, PackageTrafficLightPolicy.displayStatus(yellow, true, true, false))
        assertEquals(red, PackageTrafficLightPolicy.displayStatus(red, false, true, false))
    }
}