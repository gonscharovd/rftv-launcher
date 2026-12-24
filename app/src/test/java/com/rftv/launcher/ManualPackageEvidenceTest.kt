package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ManualPackageEvidenceTest {
    private val id = "org.example.survey"
    private val footprint = setOf(id, "org.example.widget", "org.example.media")
    private val device = ManualPackageEvidence.Device("Maker", "A", "a", listOf("Build A"), footprint)
    private fun report(model: String, risk: String = "Низкий") =
        CleanYourTvReferenceDatabase.ProfileReference(model, "TV $model", "Maker", model, null,
            "Build $model", "9", "example", listOf(
                CleanYourTvReferenceDatabase.PackageReference(id, "Survey", "Feedback", "Опросы", risk)
            ), rebootCheckedPackages = setOf(id), primaryPackages = footprint)

    @Test fun oneRebootCheckedDonorFromAnotherModelIsEnoughWithoutReviewedPurpose() {
        val donor = report("B", "Не оценён").copy(manufacturer = "Other")
        fun assess(vararg rows: CleanYourTvReferenceDatabase.ProfileReference) =
            ManualPackageEvidence.assess(id, rows.toList(), device)
        val observation = assess(donor, donor.copy(id = "duplicate"))
        assertTrue(observation.eligible)
        assertTrue(ManualPackageEvidence.assess(id, listOf(donor), device.copy(manufacturer = "Generic SoC")).eligible)
        assertEquals(1, observation.observations.size)
        assertNull(observation.purpose)
        assertFalse(assess().eligible)
        assertFalse(assess(donor.copy(primaryPackages = setOf(id))).eligible)
        assertFalse(ManualPackageEvidence.assess(id, listOf(donor), device.copy(installedPackages = emptySet())).eligible)
        assertTrue(assess(report("A")).eligible) // Exact upstream evidence is manual unless independently certified.
        assertFalse(assess(donor.copy(rebootCheckedPackages = emptySet())).eligible)
        assertFalse(assess(donor.copy(firmware = null)).eligible)
        assertFalse(ManualPackageEvidence.assess("$id.extra", listOf(donor), device).eligible)
        val conflict = assess(donor, report("D", "Высокий"))
        assertTrue(conflict.conflict)
        assertFalse(conflict.eligible)
        assertTrue(assess(donor, report("E").copy(packages = emptyList(), keepPackages = setOf(id))).conflict)
    }

    @Test fun tarzanFirmwareVariantsAreManualEvidenceNotAnAutomaticProfile() {
        val reports = ReviewedVendorObservations.profiles()
        val known = reports.flatMap { it.primaryPackages }.toSet()
        val unit = ManualPackageEvidence.Device("Xiaomi", "MiTV-MOOQ1", "tarzan",
            listOf("RTM4.220307.164.9406 release-keys", "Xiaomi/tarzan/tarzan:11/RTM4.220307.164/9406:user/release-keys"),
            known + (1..100).map { "org.example.app$it" }, "tarzan")
        val evidence = ManualPackageEvidence.assess("com.miui.tv.analytics", reports, unit)
        assertTrue(evidence.eligible)
        assertEquals(setOf("RTM4.220307.164.9021", "RTM4.220307.164.8277"),
            evidence.observations.map { it.firmware }.toSet())
        assertFalse(evidence.onlyOwnerRun)
        assertFalse(reports.any { it.matchesDevice(unit.manufacturer, unit.model, unit.board, unit.firmware) })
        assertEquals(23, known.size)
        assertTrue(known.all { ManualPackageEvidence.assess(it, reports, unit).eligible })
        assertFalse(ManualPackageEvidence.assess("com.xiaomi.mitv.updateservice", reports, unit).eligible)
        assertFalse(ManualPackageEvidence.assess("com.google.android.apps.mediashell", reports, unit).eligible)
        assertFalse(ManualPackageEvidence.assess("com.android.systemui", reports, unit).eligible)
        val sameFirmware = unit.copy(firmware = listOf("RTM4.220307.164.9021"))
        assertTrue(ManualPackageEvidence.assess("com.miui.tv.analytics", reports, sameFirmware).eligible)
    }

    @Test fun codenameAndExactModelTokenMatchWithoutMatchingMarketingTitle() {
        val donor = report("Model (ABC-1234)").copy(manufacturer = "Maker", device = "device123")
        val target = device.copy(model = "ABC-1234", installedPackages = setOf(id))
        assertTrue(ManualPackageEvidence.assess(id, listOf(donor), target).eligible)
        assertFalse(ManualPackageEvidence.assess(id, listOf(donor), target.copy(model = "ABC-123")).eligible)
        assertTrue(ManualPackageEvidence.assess(id, listOf(donor), target.copy(model = "Another", deviceCode = "device123")).eligible)
        assertFalse(ManualPackageEvidence.assess(id, listOf(donor), target.copy(manufacturer = "Other", deviceCode = "device123")).eligible)
    }

    @Test fun reviewedPb766ReportExcludesReEnabledAndSessionInstalledPackages() {
        val notes = "Second StarOS list; five apps re-enabled by platform; reboot-checked"
        val checked = ManualPackageEvidence.reviewedReportPackages(
            "sber-salute-tv-pb766", "RP1A.200720.011 (2026-06-11)", notes
        )
        assertTrue(checked.containsAll(listOf("ru.sberdevices.music", "ru.sberdevices.videos",
            "ru.sberdevices.starbrowser")))
        listOf("subscriptions", "smarthome.promo", "rcfupdater", "tv", "openbeta",
            "startube", "parentcontrol", "starkidsroom.prod").forEach {
            assertFalse(checked.contains("ru.sberdevices.$it"))
        }
        assertTrue(ManualPackageEvidence.reviewedReportPackages(
            "sber-salute-tv-pb766", "other firmware", notes).isEmpty())
    }

    @Test fun rejectsUnverifiedAndAdverseReports() {
        fun verified(notes: String, firmware: String = "A.123") = ManualPackageEvidence.acceptsReport(
            "model", "https://github.com/Gathin23/cleanyourtv/tree/main/examples/model",
            "upstream_owner_debloat_record", firmware, notes)
        assertTrue(verified("report; reboot-checked"))
        assertFalse(verified("not reboot-checked"))
        assertFalse(verified("apps re-enabled; reboot-checked"))
        assertFalse(verified("reboot-checked", "# Android 9"))
    }

    @Test fun ordinaryAndroidOverlapAcrossManufacturersDoesNotEstablishCompatibility() {
        val common = setOf("com.android.one", "com.android.two", "com.android.three")
        val donor = report("B").copy(manufacturer = "Other", primaryPackages = common,
            rebootCheckedPackages = setOf(id))
        assertFalse(ManualPackageEvidence.assess(id, listOf(donor), device.copy(installedPackages = common)).eligible)
    }

    @Test fun ownerRunWithoutRebootIsDistinctAndHasLimitedConfidence() {
        val donor = report("B").copy(rebootCheckedPackages = emptySet(), ownerTestedPackages = setOf(id))
        val result = ManualPackageEvidence.assess(id, listOf(donor), device)
        assertTrue(result.eligible)
        assertTrue(result.onlyOwnerRun)
        assertFalse(ManualPackageEvidence.assess(id, listOf(donor, report("C")), device).onlyOwnerRun)
        fun owner(notes: String) = ManualPackageEvidence.acceptsOwnerRun("model",
            "https://github.com/Gathin23/cleanyourtv/tree/main/examples/model",
            "upstream_owner_debloat_record", "A123", notes)
        assertTrue(owner("tested the day of the debloat, one reboot"))
        assertFalse(owner("untested, debloat works"))
        assertFalse(owner("ordinary list of packages"))
    }
}