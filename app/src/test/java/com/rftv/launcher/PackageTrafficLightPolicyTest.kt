package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class PackageTrafficLightPolicyTest {
    private val green = PackageTrafficLightPolicy.Facts(
        exactProfileMatched = true,
        verifiedOptional = true,
        confidenceHigh = true,
        dependenciesVerified = true
    )

    @Test
    fun everyCriticalSignalHasAbsoluteRedPriorityOverExactGreenProfile() {
        val critical = listOf(
            green.copy(isRftv = true),
            green.copy(isHomeLauncher = true),
            green.copy(isSystemUi = true),
            green.copy(isSettings = true),
            green.copy(isPackageInstallerOrManager = true),
            green.copy(isNetworkOrConnectivity = true),
            green.copy(isBluetooth = true),
            green.copy(isRemoteOrInput = true),
            green.copy(isInputMethod = true),
            green.copy(providesTvInputService = true),
            green.copy(sharedUserId = "android.uid.system"),
            green.copy(isPersistent = true),
            green.copy(isActiveScreensaver = true),
            green.copy(isCriticalOemOrSoc = true),
            green.copy(hardProtectedByPlatformPolicy = true)
        )
        critical.forEach { assertEquals(PackageTrafficLightPolicy.Status.RED, PackageTrafficLightPolicy.classify(it)) }
    }

    @Test
    fun exactProfileRequiresAllThreeIndependentSafetyAssertions() {
        assertEquals(PackageTrafficLightPolicy.Status.GREEN, PackageTrafficLightPolicy.classify(green))
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, PackageTrafficLightPolicy.classify(green.copy(exactProfileMatched = false)))
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, PackageTrafficLightPolicy.classify(green.copy(verifiedOptional = false)))
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, PackageTrafficLightPolicy.classify(green.copy(confidenceHigh = false)))
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, PackageTrafficLightPolicy.classify(green.copy(dependenciesVerified = false)))
    }

    @Test
    fun safeBloatwareStillRequiresVerifiedDependencies() {
        assertEquals(
            PackageTrafficLightPolicy.Status.GREEN,
            PackageTrafficLightPolicy.classify(PackageTrafficLightPolicy.Facts(verifiedSafeBloatware = true, dependenciesVerified = true))
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(PackageTrafficLightPolicy.Facts(verifiedSafeBloatware = true))
        )
    }

    @Test
    fun otherModelReferencesAndUnknownSystemPackagesRemainYellow() {
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(PackageTrafficLightPolicy.Facts(knownOnOtherModels = true))
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.YELLOW,
            PackageTrafficLightPolicy.classify(PackageTrafficLightPolicy.Facts(isSystemPackage = true))
        )
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, PackageTrafficLightPolicy.classify(PackageTrafficLightPolicy.Facts()))
    }

    @Test
    fun redAlwaysWinsWhenAllGreenAndOtherModelSignalsConflict() {
        val conflict = green.copy(
            isCriticalOemOrSoc = true,
            knownOnOtherModels = true,
            verifiedSafeBloatware = true
        )
        assertEquals(PackageTrafficLightPolicy.Status.RED, PackageTrafficLightPolicy.classify(conflict))
    }

    @Test
    fun systemUidComparisonIsCaseInsensitiveAndOtherSharedUidsDoNotBecomeRedByUidAlone() {
        assertEquals(
            PackageTrafficLightPolicy.Status.RED,
            PackageTrafficLightPolicy.classify(green.copy(sharedUserId = "ANDROID.UID.SYSTEM"))
        )
        assertEquals(
            PackageTrafficLightPolicy.Status.GREEN,
            PackageTrafficLightPolicy.classify(green.copy(sharedUserId = "com.vendor.shared"))
        )
    }
}
