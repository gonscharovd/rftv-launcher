package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ManualPackageEvidenceTest {
    private val id = "org.example.survey"
    private val device = ManualPackageEvidence.Device("Maker", "Brand", "A", "a")
    private fun report(model: String, risk: String = "Низкий") =
        CleanYourTvReferenceDatabase.ProfileReference(model, "TV $model", "Maker", model, null,
            "Build $model", "9", "example", listOf(
                CleanYourTvReferenceDatabase.PackageReference(id, "Survey", "Feedback", "Опросы", risk)
            ), rebootCheckedPackages = setOf(id))

    @Test fun onlyRelevantPrimaryObservationsWithReviewedPurposeCount() {
        val first = report("B")
        fun assess(vararg rows: CleanYourTvReferenceDatabase.ProfileReference) =
            ManualPackageEvidence.assess(id, rows.toList(), device)
        assertTrue(assess(report("A")).eligible)
        assertTrue(assess(first, report("C")).eligible)
        assertFalse(assess(first, first).eligible)
        assertTrue(assess(first, report("C").copy(manufacturer = "Other")).eligible)
        assertFalse(assess(report("A").copy(manufacturer = "Other")).eligible)
        assertFalse(assess(report("A").copy(rebootCheckedPackages = emptySet())).eligible)
        assertFalse(assess(report("A").copy(firmware = null)).eligible)
        assertFalse(assess(report("A", "Не оценён")).eligible)
        assertFalse(ManualPackageEvidence.assess("$id.extra", listOf(report("A")), device).eligible)
        val conflict = assess(first, report("C"), report("D", "Высокий"))
        assertTrue(conflict.conflict)
        assertFalse(conflict.eligible)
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
}
