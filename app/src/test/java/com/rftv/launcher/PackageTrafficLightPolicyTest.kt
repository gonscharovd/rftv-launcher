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
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(exactModelFirmwareProfileMatched = false)
            )
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(packageInExactProfile = false)
            )
        )
    }

    @Test
    fun exactProfileStillNeedsIndependentOptionalityConfidenceAndDependencyChecks() {
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(verifiedOptional = false)
            )
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(confidenceHigh = false)
            )
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(
                independentlyVerifiedExactProfilePackage.copy(dependenciesVerified = false)
            )
        )
    }

    @Test
    fun packageObservedOnOtherModelsIsYellowAndNeverGreenByThatObservation() {
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(
                PackageTrafficLightPolicy.Facts(knownOnOtherModels = true)
            )
        )
    }

    @Test
    fun unknownPackageIsYellow() {
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(PackageTrafficLightPolicy.Facts())
        )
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
}
