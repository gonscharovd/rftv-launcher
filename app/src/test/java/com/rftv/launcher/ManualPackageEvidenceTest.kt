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

    @Test fun usageCaveatNeedsASeparateRebootAndAlwaysVetoesAutomation() {
        val d = device.copy(sdk = 30)
        val note = report("C").copy(keepPackages = setOf(id), keepIfUsedPackages = setOf(id),
            android = "Android TV 11", firmware = "Build 123")
        val donor = report("B").copy(android = "Android TV 11", firmware = "Build 456")
        fun check(vararg rows: CleanYourTvReferenceDatabase.ProfileReference) =
            ManualPackageEvidence.assess(id, rows.toList(), d)
        val matched = check(note, donor)
        assertTrue(matched.eligible && matched.keepIfUsed && matched.strictManual && matched.exactConflict)
        assertEquals("C", matched.keepProfile)
        assertEquals("B", matched.observations.single().profileId)
        assertTrue(matched.capabilityFirmwares.isEmpty())
        assertFalse(check(note).eligible)
        assertFalse(check(note, donor.copy(id = note.id)).eligible)
        assertFalse(check(note, donor.copy(manufacturer = "Elsewhere")).eligible)
        assertFalse(check(note, donor.copy(android = "Android TV 9")).eligible)
        assertFalse(check(note, donor.copy(firmware = null)).eligible)
        assertFalse(check(note, donor.copy(primaryPackages = footprint - id)).eligible)
        assertFalse(check(note, donor.copy(rebootCheckedPackages = emptySet(),
            ownerListedPackages = setOf(id), ownerTestedPackages = setOf(id))).eligible)
        assertFalse(check(note, donor, report("risk", "Высокий")).eligible)
        val hard = note.copy(id = "hard", keepIfUsedPackages = emptySet())
        for (result in listOf(check(note, hard, donor), check(hard, note, donor))) {
            assertTrue(result.conflict && !result.eligible && !result.keepIfUsed)
            assertEquals("hard", result.keepProfile)
        }
    }

    @Test fun oneRebootCheckedDonorFromAnotherModelIsEnoughWithoutReviewedPurpose() {
        val donor = report("B", "Не оценён").copy(manufacturer = "Other")
        fun assess(vararg rows: CleanYourTvReferenceDatabase.ProfileReference) =
            ManualPackageEvidence.assess(id, rows.toList(), device)
        val observation = assess(donor, donor.copy(id = "duplicate"))
        assertTrue(observation.eligible)
        assertTrue(ManualPackageEvidence.assess(id, listOf(donor), device.copy(manufacturer = "Generic SoC")).eligible)
        assertEquals(1, observation.observations.size)
        assertEquals("B", observation.observations.single().profileId)
        assertEquals(DecisionTrace.MatchBasis.SINGLE_FAMILY, observation.observations.single().basis)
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
        assertEquals("D", conflict.riskProfile)
        assertFalse(conflict.eligible)
        assertTrue(assess(donor, report("E").copy(packages = emptyList(), keepPackages = setOf(id))).conflict)
    }

    @Test fun sparseEvidenceNeedsAnExplicitRebootAndTwoIndependentOemAnchorsOnTheSameAndroid() {
        val pair = setOf("com.maker.one", "com.maker.two")
        val full = pair + id + (1..20).map { "com.maker.app$it" }
        val row = report("B").copy(primaryPackages = full, rebootCheckedPackages = full,
            firmware = "Build 710", android = "Android TV 11")
        val unit = device.copy(installedPackages = pair + id, sdk = 30)
        fun assess(d: ManualPackageEvidence.Device = unit, r: CleanYourTvReferenceDatabase.ProfileReference = row) =
            ManualPackageEvidence.assess(id, listOf(r), d)
        val evidence = assess()
        assertTrue(evidence.eligible && evidence.sparsePrimary)
        assertEquals(DecisionTrace.MatchBasis.OEM_REBOOT, evidence.observations.single().basis)
        assertTrue(evidence.capabilityFirmwares.isEmpty())
        assertFalse(assess(unit.copy(manufacturer = "Other")).eligible)
        assertFalse(assess(unit.copy(sdk = 0)).eligible)
        assertFalse(assess(unit.copy(sdk = 28)).eligible)
        assertFalse(assess(unit.copy(installedPackages = pair)).eligible)
        assertFalse(assess(unit.copy(installedPackages = setOf(id, "com.maker.one"))).eligible)
        assertFalse(assess(r = row.copy(android = "Android TV 10 and 11")).eligible)
        assertFalse(assess(r = row.copy(firmware = "unknown")).eligible)
        assertFalse(assess(r = row.copy(primaryPackages = full - id)).eligible)
        assertFalse(assess(r = row.copy(rebootCheckedPackages = pair, ownerListedPackages = setOf(id))).eligible)
        assertFalse(assess(r = row.copy(rebootCheckedPackages = setOf(id), ownerTestedPackages = pair)).eligible)
        assertFalse(assess(r = row.copy(keepPackages = setOf(id))).eligible)
        assertFalse(assess(r = row.copy(keepPackages = setOf("com.maker.one"))).eligible)
        assertFalse(assess(r = row.copy(packages = report("B", "Высокий").packages)).eligible)
        for (target in listOf("com.maker.one", "com.android.module", "com.mediatek.extra")) {
            val source = row.copy(packages = listOf(row.packages.single().copy(packageName = target)),
                primaryPackages = full + target, rebootCheckedPackages = full + target)
            assertFalse(target, ManualPackageEvidence.assess(target, listOf(source),
                unit.copy(installedPackages = pair + target)).eligible)
        }
    }

    @Test fun sparseProductProofRejectsAnAliasMismatchAndAConflictingKeep() {
        val product = CleanYourTvReferenceDatabase.ProductIdentity("ODM", "Model-TV42", "board123")
        val row = report("B").copy(primaryProductIdentity = product, firmware = "Build 314", android = "Google TV 14")
        val unit = device.copy(manufacturer = "ODM", model = product.model, deviceCode = product.device,
            installedPackages = setOf(id), sdk = 34)
        val evidence = ManualPackageEvidence.assess(id, listOf(row), unit)
        assertTrue(evidence.sparsePrimary)
        assertEquals(DecisionTrace.MatchBasis.PRODUCT_REBOOT, evidence.observations.single().basis)
        for (wrong in listOf(unit.copy(deviceCode = "different"), unit.copy(sdk = 28),
            unit.copy(model = "Model-TV420"), unit.copy(manufacturer = "Different"))) {
            assertFalse(ManualPackageEvidence.assess(id, listOf(row), wrong).eligible)
        }
        val keep = row.copy(id = "negative", packages = emptyList(), keepPackages = setOf(id),
            primaryPackages = emptySet(), rebootCheckedPackages = emptySet())
        assertFalse(ManualPackageEvidence.assess(id, listOf(row, keep), unit).eligible)
    }

    @Test fun recordedFingerprintPrefixIsStrictManualAndNeverRequiresAnInventedRetailAlias() {
        val prefix = "KTC/KTC_4K_ISDB_22GV1/hongkong:14/UKNV.260610.001/15607783"
        val row = report("Retail TV").copy(manufacturer = "Indurama", device = "hongkong",
            android = "Google TV 14", firmware = prefix, primaryFingerprintPrefix = prefix,
            exactOwnerProfile = true, primaryPackages = footprint + (1..20).map { "com.manufacturer.app$it" })
        val target = device.copy(manufacturer = "KTC", brand = "KTC", model = "Android TV",
            deviceCode = "hongkong", sdk = 34, buildId = "UKNV.260610.001", incremental = "15607783",
            fingerprint = prefix + ":user/release-keys", firmware = listOf(prefix + ":user/release-keys"),
            installedPackages = setOf(id))
        fun assess(unit: ManualPackageEvidence.Device = target, vararg profiles: CleanYourTvReferenceDatabase.ProfileReference) =
            ManualPackageEvidence.assess(id, profiles.toList().ifEmpty { listOf(row) }, unit)
        val result = assess()
        assertTrue(result.eligible && result.strictManual)
        assertEquals(DecisionTrace.MatchBasis.PREFIX_REBOOT, result.observations.single().basis)
        assertTrue(result.capabilityFirmwares.isEmpty())
        assertFalse(ExactCatalogueProfilePolicy.matches(row, target))
        for (wrong in listOf(
            target.copy(fingerprint = prefix + "0:user/release-keys"),
            target.copy(fingerprint = prefix),
            target.copy(fingerprint = prefix.replace("KTC_4K_ISDB_22GV1", "KTC_4K_OTHER") + ":user/release-keys"),
            target.copy(buildId = "UKNV.260610.002"), target.copy(incremental = "15607784"),
            target.copy(sdk = 30), target.copy(deviceCode = "another"),
            target.copy(installedPackages = emptySet()))) assertFalse(wrong.toString(), assess(wrong).eligible)
        assertFalse(assess(target, row.copy(rebootCheckedPackages = emptySet(), ownerListedPackages = setOf(id))).eligible)
        assertFalse(assess(target, row.copy(conditionalBatchPackages = setOf(id))).eligible)
        assertFalse(assess(target, row.copy(provisional = true)).eligible)
        assertFalse(assess(target, row.copy(device = null)).eligible)
        assertFalse(assess(target, row.copy(keepPackages = setOf(id))).eligible)
        assertFalse(assess(target, row, report("risk", "Высокий")).eligible)
        assertFalse(assess(target, row.copy(board = "wrong")).eligible)
        assertFalse(assess(target, row.copy(primaryFingerprintPrefix = prefix.replace(":14/", ":11/"))).eligible)
        assertFalse(assess(target, row.copy(primaryProductIdentity =
            CleanYourTvReferenceDatabase.ProductIdentity("KTC", "Different", "hongkong"))).eligible)
    }

    @Test fun explicitProductPropertiesMatchRetailAliasesOnlyWithFullIdentityAndFootprint() {
        val donor = report("Retail TV").copy(manufacturer = "Different retail brand",
            primaryProductIdentity = CleanYourTvReferenceDatabase.ProductIdentity("ODM", "Android TV", "board123"),
            primaryPackages = setOf(id, "com.android.feedback", "com.google.android.feedback", "com.android.videos"))
        val target = device.copy(manufacturer = "ODM", model = "Android TV", deviceCode = "board123",
            installedPackages = setOf(id, "com.android.feedback"))
        assertTrue(ManualPackageEvidence.assess(id, listOf(donor), target).eligible)
        assertFalse(ManualPackageEvidence.assess(id, listOf(donor), target.copy(deviceCode = "other")).eligible)
        assertFalse(ManualPackageEvidence.assess(id, listOf(donor), target.copy(installedPackages = setOf(id))).eligible)
        assertFalse(ExactCatalogueProfilePolicy.matches(donor, target))
    }

    @Test fun scopedUnappliedCommentsDoNotInvalidateExplicitlyAppliedPrimaryList() {
        val source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/fixture"
        val kind = "upstream_owner_debloat_record"
        val notes = "items listed as comments, not applied"
        assertFalse(ManualPackageEvidence.acceptsOwnerList("fixture", source, kind, notes))
        assertTrue(ManualPackageEvidence.acceptsOwnerList("fixture", source, kind, notes, primaryRebootObserved = true))
        assertFalse(ManualPackageEvidence.acceptsOwnerList("fixture", source, kind,
            "proposed list; $notes", primaryRebootObserved = true))
        assertFalse(ManualPackageEvidence.acceptsExactReport("fixture", source, kind, "ABC.1234", notes))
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
        assertTrue(evidence.observations.all { it.basis == DecisionTrace.MatchBasis.IDENTITY })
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

    @Test fun packageSimilarityUsesMultipleVendorNamespacesEvenWhenMetadataIsIncomplete() {
        val footprint = setOf("com.vendor.analytics", "com.vendor.promo",
            "org.partner.widget", "org.partner.store", "com.android.one",
            "com.android.two", "com.google.three", "com.google.four")
        val candidate = "com.vendor.analytics"
        val donor = report("B").copy(manufacturer = null, model = null, firmware = null,
            packages = listOf(CleanYourTvReferenceDatabase.PackageReference(candidate, candidate, "", "", "Не оценён")),
            primaryPackages = footprint, rebootCheckedPackages = emptySet(), ownerListedPackages = setOf(candidate))
        val target = device.copy(manufacturer = "Another", installedPackages = footprint)
        val evidence = ManualPackageEvidence.assess(candidate, listOf(donor), target)
        assertTrue(evidence.eligible)
        assertTrue(evidence.onlyOwnerRun)
        assertTrue(evidence.examples.contains("4 фирменных"))
        assertEquals(DecisionTrace.MatchBasis.COMBINED, evidence.observations.single().basis)
        assertFalse(ManualPackageEvidence.assess(candidate, listOf(donor),
            target.copy(installedPackages = footprint - setOf("com.vendor.promo", "org.partner.store"))).eligible)
        assertFalse(ManualPackageEvidence.assess(candidate, listOf(donor), target.copy(installedPackages = footprint - candidate)).eligible)
    }

    @Test fun unrelatedKeepDoesNotVetoManualEvidenceButStillBlocksExact() {
        val positive = report("B")
        val unrelatedKeep = report("Other").copy(manufacturer = "Unrelated",
            primaryPackages = setOf("com.android.one", "com.android.two", "com.google.three"),
            packages = emptyList(), keepPackages = setOf(id), rebootCheckedPackages = emptySet())
        val result = ManualPackageEvidence.assess(id, listOf(positive, unrelatedKeep), device)
        assertTrue(result.eligible)
        assertTrue(result.exactConflict)
        assertEquals("Other", result.keepProfile)
        assertTrue(ManualPackageEvidence.assess(id, listOf(positive, unrelatedKeep.copy(manufacturer = "Maker")), device).conflict)
        assertTrue(ManualPackageEvidence.assess(id, listOf(positive, unrelatedKeep.copy(manufacturer = null)), device).conflict)
        assertTrue(ManualPackageEvidence.assess(id, listOf(positive, report("D", "Высокий").copy(manufacturer = "Unrelated")), device).conflict)
    }

    @Test fun commonStreamingAndSocPackagesAreNotEvidenceOfRelatedModel() {
        val footprint = setOf("com.netflix.tv", "com.spotify.tv", "org.videolan.vlc",
            "com.mediatek.androidbox", "com.google.one", "com.google.two")
        val candidate = "com.netflix.tv"
        val donor = report("B").copy(manufacturer = "Other",
            packages = listOf(CleanYourTvReferenceDatabase.PackageReference(candidate, candidate, "", "", "Не оценён")),
            primaryPackages = footprint, rebootCheckedPackages = emptySet(), ownerListedPackages = setOf(candidate))
        assertFalse(ManualPackageEvidence.assess(candidate, listOf(donor), device.copy(installedPackages = footprint)).eligible)
    }
}
