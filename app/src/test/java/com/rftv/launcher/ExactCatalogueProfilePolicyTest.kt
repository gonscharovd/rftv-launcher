package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ExactCatalogueProfilePolicyTest {
    private val id = "com.example.analytics"
    private val report = CleanYourTvReferenceDatabase.ProfileReference(
        id = "fixture", title = "Fixture", manufacturer = "Maker", model = "TV 43 (MODEL-123)",
        board = "board123", firmware = "ABC.202612.1234", android = "Android TV 11",
        source = "fixture", packages = emptyList(), device = "device123",
        rebootCheckedPackages = setOf(id, "com.example.demo"), exactOwnerProfile = true
    )
    private val device = ManualPackageEvidence.Device("Maker", "MODEL-123", "board123",
        listOf("ABC.202612.1234 release-keys"), setOf(id), "device123", 30)

    @Test fun androidVersionMatcherRemainsUnambiguousAcrossAllSdkLabels() {
        val policy = ExactCatalogueProfilePolicy
        val labels = mapOf("Android 7" to 24, "Android TV 7.1" to 25, "Android 8" to 26,
            "Android 8.1" to 27, "android tv 9" to 28, "Android 10" to 29,
            "Android TV 11 / Android 11" to 30, "Google TV 12" to 31, "Android 12.1" to 32,
            "Android 13" to 33, "Android TV 14" to 34, "Google TV 15.0" to 35, "Android 16" to 36,
            "Android 99, Android 11" to 30)
        for ((label, wanted) in labels) for (sdk in 23..37)
            assertEquals("$label: SDK $sdk", sdk == wanted, policy.androidMatches(label, sdk))
        for (label in listOf("", "Android 11 and 12", "Android 11 OR 12", "Android 11 / Android 12",
            "Android 99", "Android 9999999999999999999999", "Android TV")) {
            for (sdk in 23..37) assertFalse("$label: SDK $sdk", policy.androidMatches(label, sdk))
        }
        // The early identity check is not an SDK or variant bypass.
        assertFalse(policy.matches(report.copy(android = "Android TV 9"), device))
        assertFalse(policy.matches(report.copy(android = "Android TV 11"), device.copy(manufacturer = "Different")))
    }

    @Test fun exactIdentityAndFirmwareAreRequiredForAutoEvidence() {
        assertTrue(ExactCatalogueProfilePolicy.matches(report, device))
        assertEquals(report.rebootCheckedPackages, ExactCatalogueProfilePolicy.trustedPackages(listOf(report), device))
        listOf(device.copy(model = "MODEL-12"), device.copy(manufacturer = "Other"),
            device.copy(board = "wrong"), device.copy(deviceCode = "other"),
            device.copy(sdk = 28), device.copy(firmware = listOf("ABC.202612.12345")),
            device.copy(firmware = listOf("ABC.202612")), device.copy(firmware = listOf("1234"))
        ).forEach { assertFalse(it.toString(), ExactCatalogueProfilePolicy.matches(report, it)) }
        assertFalse(ExactCatalogueProfilePolicy.matches(report.copy(provisional = true), device))
        assertFalse(ExactCatalogueProfilePolicy.matches(report.copy(exactOwnerProfile = false), device))
        assertFalse(ExactCatalogueProfilePolicy.matches(report.copy(android = "Android TV 10 and 11"), device))
        assertTrue(ExactCatalogueProfilePolicy.matches(report.copy(board = null, device = null), device))
        assertFalse(ExactCatalogueProfilePolicy.matches(report.copy(board = null, device = null, model = "TV"), device.copy(model = "TV")))
        assertFalse(ExactCatalogueProfilePolicy.matches(report, device.copy(buildId = "ABC.202612.1234", incremental = "9988")))
        assertFalse(ExactCatalogueProfilePolicy.matches(report.copy(firmware = "1234"), device))
        assertTrue(ReviewedVendorObservations.profiles().none {
            ExactCatalogueProfilePolicy.matches(it, device.copy(manufacturer = "Xiaomi",
                model = "MiTV-MOOQ1", board = "tarzan", deviceCode = "tarzan",
                firmware = listOf("RTM4.220307.164.9406")))
        })
    }

    @Test fun primaryAndroidBuildPairAndFingerprintMustMatchCompletely() {
        val primary = CleanYourTvReferenceDatabase.FirmwareIdentity("PPR1.180610.011", "AP12",
            "TCL/C02_4K_US/BeyondTV:9/PPR1.180610.011/AP12:user/release-keys")
        val verified = report.copy(manufacturer = "TCL", model = "43S434", firmware = "PPR1.180610.011 / incremental AP12.",
            board = null, device = "BeyondTV", android = "Android TV 9", primaryFirmwareIdentity = primary)
        val match = device.copy(manufacturer = "TCL", model = "43S434", sdk = 28, deviceCode = "BeyondTV",
            buildId = "PPR1.180610.011", incremental = "AP12", firmware = listOf(primary.fingerprint!!))
        assertTrue(ExactCatalogueProfilePolicy.matches(verified, match))
        assertFalse(ExactCatalogueProfilePolicy.matches(verified, match.copy(incremental = "AP13")))
        assertFalse(ExactCatalogueProfilePolicy.matches(verified, match.copy(buildId = "PPR1.180610.022")))
        assertFalse(ExactCatalogueProfilePolicy.matches(verified, match.copy(firmware = listOf("PPR1.180610.011 AP12"))))
        assertFalse(ExactCatalogueProfilePolicy.matches(verified, match.copy(firmware = listOf(primary.fingerprint + "x"))))
        assertFalse(ExactCatalogueProfilePolicy.matches(verified, match.copy(model = "43S435")))
        assertFalse(ExactCatalogueProfilePolicy.matches(verified, match.copy(deviceCode = "Other")))
        assertFalse(ExactCatalogueProfilePolicy.matches(verified.copy(exactOwnerProfile = false), match))
        val pairOnly = verified.copy(primaryFirmwareIdentity = primary.copy(fingerprint = null))
        assertTrue(ExactCatalogueProfilePolicy.matches(pairOnly, match))
        assertFalse(ExactCatalogueProfilePolicy.matches(pairOnly.copy(device = null), match))
    }

    @Test fun conflictingExactListsOnlyShareCommonPositivePackages() {
        val other = report.copy(id = "other", rebootCheckedPackages = setOf(id, "com.example.other"))
        assertEquals(setOf(id), ExactCatalogueProfilePolicy.trustedPackages(listOf(report, other), device))
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(report, other.copy(keepPackages = setOf(id))), device).isEmpty())
    }

    @Test fun androidIdentityRequiresTheActualFingerprintAndUnambiguousSource() {
        val fp = "Retail/product/device123:11/RTM4.220307.164/7100:user/release-keys"
        val unit = device.copy(manufacturer = "Factory", model = "Android Model", firmware = listOf(fp),
            buildId = "RTM4.220307.164", incremental = "7100", fingerprint = fp)
        val profile = report.copy(primaryAndroidModel = unit.model,
            primaryProductIdentity = CleanYourTvReferenceDatabase.ProductIdentity("Factory", unit.model, "device123"),
            primaryFirmwareIdentity = CleanYourTvReferenceDatabase.FirmwareIdentity(unit.buildId, unit.incremental, fp),
            conditionalBatchPackages = setOf("com.example.demo"))
        val policy = ExactCatalogueProfilePolicy
        assertEquals(setOf(id), policy.trustedPackages(listOf(profile), unit))
        for (wrong in listOf(unit.copy(manufacturer = "Other"), unit.copy(manufacturer = "Maker", model = "MODEL-123"),
            unit.copy(model = "Android"), unit.copy(board = "other"), unit.copy(deviceCode = "other"),
            unit.copy(sdk = 31), unit.copy(incremental = "7101"), unit.copy(buildId = "RTM4.220307.165"),
            unit.copy(fingerprint = ""), unit.copy(fingerprint = fp.replace("product", "other")))) {
            assertFalse(wrong.toString(), policy.matches(profile, wrong))
        }
        assertFalse(policy.matches(profile.copy(provisional = true), unit))
        assertFalse(policy.matches(profile.copy(exactOwnerProfile = false), unit))
        assertFalse(policy.matches(profile.copy(primaryFirmwareIdentity = null), unit))
        val sibling = profile.copy(id = "other", primaryAndroidModel = null, exactOwnerProfile = false)
        assertTrue(policy.trustedPackages(listOf(profile, sibling), unit).isEmpty())
        assertTrue(policy.trustedPackages(listOf(profile, profile.copy(id = "negative", keepPackages = setOf(id))), unit).isEmpty())
    }

    @Test fun ownerListWithoutRebootCanNeverBecomeAutoEvidence() {
        val source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/fixture"
        assertTrue(ManualPackageEvidence.acceptsOwnerList("fixture", source, "upstream_owner_debloat_record", "owner configuration"))
        assertFalse(ManualPackageEvidence.acceptsExactReport("fixture", source, "upstream_owner_debloat_record", "ABC.1234", "owner configuration"))
        assertTrue(ManualPackageEvidence.acceptsExactReport("fixture", source, "upstream_owner_debloat_record", "ABC.1234", "three days; reboot-checked"))
        assertFalse(ManualPackageEvidence.acceptsExactReport("fixture", source, "upstream_owner_debloat_record", "ABC.1234", "provisional; reboot-checked"))
        assertFalse(ManualPackageEvidence.acceptsOwnerList("fixture", source, "upstream_owner_debloat_record", "proposed list"))
        val weak = report.copy(rebootCheckedPackages = emptySet(), ownerListedPackages = setOf(id),
            packages = listOf(CleanYourTvReferenceDatabase.PackageReference(id, id, "", "", "")))
        val evidence = ManualPackageEvidence.assess(id, listOf(weak, weak.copy(firmware = "ABC.5678")), device)
        assertTrue(evidence.eligible)
        assertTrue(evidence.onlyOwnerRun)
        assertEquals(setOf("owner-list-only"), evidence.capabilityFirmwares)
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(weak), device).isEmpty())
    }
}
