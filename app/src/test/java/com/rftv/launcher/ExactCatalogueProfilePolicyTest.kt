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

    @Test fun conflictingExactListsOnlyShareCommonPositivePackages() {
        val other = report.copy(id = "other", rebootCheckedPackages = setOf(id, "com.example.other"))
        assertEquals(setOf(id), ExactCatalogueProfilePolicy.trustedPackages(listOf(report, other), device))
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(report, other.copy(keepPackages = setOf(id))), device).isEmpty())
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
