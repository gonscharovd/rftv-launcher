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

    @Test fun conditionalOwnerBatchCannotSupplyStandaloneEvidenceButIndependentSourceStillCan() {
        val conditional = report("B").copy(conditionalBatchPackages = setOf(id),
            ownerListedPackages = setOf(id), ownerTestedPackages = setOf(id))
        val ordinary = report("C").copy(firmware = "Build 123")
        val blocked = ManualPackageEvidence.assess(id, listOf(conditional), device)
        assertFalse(blocked.eligible)
        assertFalse(blocked.conflict)
        assertTrue(blocked.capabilityFirmwares.isEmpty())
        assertTrue(blocked.observations.isEmpty())
        val independent = ManualPackageEvidence.assess(id, listOf(conditional, ordinary), device)
        assertTrue(independent.eligible)
        assertEquals(listOf("C"), independent.observations.map { it.profileId })
        assertEquals(setOf("Build 123"), independent.capabilityFirmwares)
        assertEquals(independent, ManualPackageEvidence.Scan(device).assess(id, listOf(conditional, ordinary)))
    }

    @Test fun sharedExactFingerprintCannotCountAsTwoIndependentCapabilityFirmwares() {
        val fp = "TCL/UnionTV/UnionTV:9/PPR2.180905.006.A1/builder.20201115.105034:user/release-keys"
        val same = CleanYourTvReferenceDatabase.FirmwareIdentity("PPR2.180905.006.A1",
            "builder.20201115.105034", fp)
        val a = report("A").copy(firmware = "PPR2.180905.006.A1 (builder.20201115.105034)",
            primaryFirmwareIdentity = same)
        val b = report("B").copy(firmware = "PPR2.180905.006.A1 (2020-11-15)",
            primaryFirmwareIdentity = same)
        val e = ManualPackageEvidence.assess(id, listOf(a, b), device)
        assertTrue(e.eligible)
        assertEquals(setOf("A", "B"), e.observations.map { it.profileId }.toSet())
        assertEquals(setOf(a.firmware, b.firmware), e.observations.map { it.firmware }.toSet())
        assertEquals(setOf(fp), e.capabilityFirmwares)
        val otherFp = fp.replace("builder.20201115.105034", "builder.20210125")
        val c = report("C").copy(firmware = "another build 2021",
            primaryFirmwareIdentity = same.copy(incremental = "builder.20210125", fingerprint = otherFp))
        assertEquals(setOf(fp, otherFp), ManualPackageEvidence.assess(id, listOf(a, b, c), device).capabilityFirmwares)
        assertEquals(e, ManualPackageEvidence.Scan(device).assess(id, listOf(a, b)))
        assertFalse(ManualPackageEvidence.assess(id, listOf(a, b.copy(keepPackages = setOf(id))), device).eligible)
    }

    @Test fun reviewedToshibaPrimaryIsLimitedToExactFingerprintAndFiveOrdinaryPackages() {
        val fp = "Toshiba/songshan_emT_FFM/songshan:11/RTT2.220118.001/01.03.05.04:user/release-keys"
        val expected = setOf("com.google.android.feedback", "com.google.android.partnersetup",
            "com.android.printspooler", "com.google.android.syncadapters.calendar", "com.hisense.storemode")
        assertEquals(expected, ManualPackageEvidence.reviewedToshibaPrimaryPackages("toshiba-55m550", fp))
        assertTrue(ManualPackageEvidence.reviewedToshibaPrimaryPackages("toshiba-55m550lp", fp).isEmpty())
        assertTrue(ManualPackageEvidence.reviewedToshibaPrimaryPackages("toshiba-55m550", fp.replace("01.03.05.04", "01.03.02.01")).isEmpty())
        val source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/toshiba-55m550"
        assertFalse(ManualPackageEvidence.acceptsExactReport("toshiba-55m550", source,
            "upstream_owner_debloat_record", fp, "lived with for 2+ months"))
    }

    @Test fun reviewedSonyPrimaryIsLimitedToExactFingerprintAndTwoOrdinaryPackages() {
        val fingerprint = "Sony/BRAVIA_ATV3_4K_EU/BRAVIA_ATV3_4K:9/PTT1.190515.001.S54/672201:user/release-keys"
        assertEquals(setOf("com.sony.dtv.discovery", "com.sony.dtv.bivlinfo"),
            ManualPackageEvidence.reviewedSonyPrimaryPackages("sony-kd-55xf7596", fingerprint))
        assertTrue(ManualPackageEvidence.reviewedSonyPrimaryPackages("sony-kd-55xf8096", fingerprint).isEmpty())
        assertTrue(ManualPackageEvidence.reviewedSonyPrimaryPackages("sony-kd-55xf7596", fingerprint.replace("672201", "672202")).isEmpty())
    }

    @Test fun reviewedPackagePurposeIsInformationalEvenWithoutAnySourceEvidence() {
        val known = listOf("com.google.android.katniss", "com.google.android.marvin.talkback",
            "com.google.android.tungsten.setupwraith", "fusion.android.tv.demo", "com.tcl.guard")
        for (id in known) {
            val text = ManualPackageEvidence.reviewedPurpose(id)
            assertFalse(text.isNullOrBlank())
            val noEvidence = ManualPackageEvidence.assess(id, emptyList(), device.copy(installedPackages = setOf(id)))
            assertEquals(text, noEvidence.purpose)
            assertFalse(noEvidence.eligible)
            assertTrue(noEvidence.observations.isEmpty())
        }
        assertTrue(ManualPackageEvidence.reviewedPurpose("com.google.android.tungsten.setupwraith")!!.contains("Wi-Fi"))
        assertTrue(ManualPackageEvidence.reviewedPurpose("fusion.android.tv.demo")!!.contains("выбора входа"))
        assertNull(ManualPackageEvidence.reviewedPurpose("com.google.android.katniss.fake"))
    }

    @Test fun primarySourceDescriptionsKeepModelCaveatsAndUseExactIds() {
        fun purpose(id: String) = requireNotNull(ManualPackageEvidence.reviewedPurpose(id))
        assertTrue(purpose("ru.sberdevices.gamepad.service").contains("управление геймпадом"))
        assertTrue(purpose("ru.sberdevices.subscriptions").contains("PB766"))
        assertTrue(purpose("ru.sberdevices.smarthome.promo").contains("Промо"))
        assertTrue(purpose("com.salute.star").startsWith("Приложение умного дома"))
        assertTrue(purpose("com.tcl.channelplus").contains("собственный ТВ-вход"))
        assertTrue(purpose("com.google.android.tv.assistant").startsWith("На TCL 43C645"))
        assertTrue(purpose("com.xm.webcontent").contains("На Redmi ANTL0"))
        assertTrue(purpose("com.google.android.youtube.tvmusic").contains("или ярлык"))
        assertEquals("Экранная инструкция телевизора.", purpose("com.Smartdevice.emanual"))
        assertTrue(purpose("ru.sberdevices.starscreensaver").contains("системной заставкой"))
        assertTrue(purpose("ru.sberdevices.starmarket").contains("установки и обновления"))
        assertTrue(purpose("com.yandex.tv.videoplayer").contains("Artel 43D1200B"))
        assertTrue(purpose("com.mediatek.androidbox").contains("Sber PB766"))
        assertTrue(purpose("com.sdmc.kt").contains("На TCL C1"))
        assertTrue(purpose("com.sdmc.autorunapp").contains("при включении"))
        assertTrue(purpose("com.mediatek.agent").contains("часовой пояс"))
        assertTrue(purpose("com.hisense.usbupgrade").contains("обновления прошивки"))
        assertNull(ManualPackageEvidence.reviewedPurpose("com.sdmc.globalkey"))
        assertNull(ManualPackageEvidence.reviewedPurpose("com.sdmc.hwinfo.fake"))
        assertNull(ManualPackageEvidence.reviewedPurpose("com.yandex.tv.videoplayer.other"))
        for (unreviewed in listOf("ru.sberdevices.survey.extra", "com.smartdevice.emanual",
            "com.tcl.tv.channelplus.fake", "tv.samba.ssm.ui", "com.netflix.partner.ncm")) {
            assertNull(unreviewed, ManualPackageEvidence.reviewedPurpose(unreviewed))
        }
    }

    @Test fun reviewedDescriptionsDoNotChangeDonorEligibilityOrVeto() {
        val known = listOf("ru.sberdevices.survey", "ru.sberdevices.openbeta", "ru.sberdevices.gamepad.service",
            "ru.sberdevices.smarthome.promo", "ru.sberdevices.subscriptions", "ru.sberdevices.huaweicast",
            "com.tcl.channelplus", "com.tcl.ocean.instructions", "com.tcl.ui_mediaCenter",
            "com.google.android.tv.assistant", "tv.samba.ssm", "com.sony.dtv.customersupport",
            "com.tcl.repairguide", "com.tcl.useragreement", "android.autoinstalls.config.tcl.device",
            "com.Smartdevice.emanual", "com.netflix.ninja", "com.xm.webcontent",
            "ru.sberdevices.bugreporter",
            "ru.sberdevices.starprofile",
            "ru.sberdevices.starscreensaver",
            "ru.sberdevices.startube",
            "ru.sberdevices.starkidsroom.prod",
            "ru.sberdevices.parentcontrol",
            "ru.sberdevices.starmarket",
            "ru.sberdevices.tv",
            "ru.sberdevices.rcfupdater",
            "ru.sberdevices.services",
            "ru.sberdevices.services.core",
            "ru.sberdevices.assistant",
            "ru.sberdevices.tvinputs",
            "ru.sberdevices.app.starkeyboard",
            "ru.sberdevices.webview",
            "ru.sberdevices.updater",
            "com.yandex.browser.tv",
            "com.yandex.android.advid",
            "com.yandex.tv.bugreportsender",
            "com.yandex.tv.daydream",
            "com.yandex.tv.webplayer",
            "com.yandex.tv.alice",
            "com.yandex.tv.music",
            "com.yandex.tv.videoplayer",
            "com.yandex.tv.input.efir",
            "com.cultraview.newfilemanager",
            "com.mediatek.androidbox",
            "com.ref.devicedataexport",
            "com.sdmc.bugtracker",
            "com.sdmc.leakbackcustomer",
            "android.autoinstalls.config.sdmc",
            "com.sdmc.autorunapp",
            "com.sdmc.hwinfo",
            "com.sdmc.GlobalKey",
            "com.sdmc.tms",
            "com.sdmc.tms.daemon",
            "com.sdmc.kt",
            "com.sdmc.service",
            "com.sdmc.btservice",
            "com.sdmc.remotecontrolservice",
            "com.google.android.tv.remote.service",
            "com.mediatek.agent",
            "com.mediatek.android.leanbacklauncher.partnercustomizer",
            "com.hisense.usbupgrade")
        fun decision(packageId: String, keep: Boolean, risk: String): ManualPackageEvidence.Assessment {
            val installed = footprint - id + packageId
            val donor = report("A", risk).copy(
                packages = listOf(report("A", risk).packages.single().copy(packageName = packageId,
                    description = "")),
                primaryPackages = installed, rebootCheckedPackages = setOf(packageId),
                keepPackages = if (keep) setOf(packageId) else emptySet())
            return ManualPackageEvidence.assess(packageId, listOf(donor), device.copy(installedPackages = installed))
        }
        for (packageId in known) {
            for ((keep, risk) in listOf(false to "Не оценён", true to "Не оценён", false to "Высокий")) {
                val actual = decision(packageId, keep, risk)
                val control = decision(id, keep, risk)
                assertNotNull(packageId, actual.purpose)
                assertEquals(packageId, control, actual.copy(purpose = null))
                assertEquals(packageId, !keep && risk != "Высокий", actual.eligible)
            }
        }
    }

    @Test fun readOnlyScanMatchesFreshDecisionAndNeverReusesAnotherInventory() {
        val other = "org.example.widget"
        val donor = report("B").copy(packages = report("B").packages +
            report("B").packages.single().copy(packageName = other), rebootCheckedPackages = footprint)
        val keep = report("C").copy(packages = emptyList(), keepPackages = setOf(other))
        val far = report("D").copy(manufacturer = "Different", primaryPackages = setOf(id))
        val rows = listOf(donor, keep, far)
        val scan = ManualPackageEvidence.Scan(device)
        for (packageId in footprint + "org.unlisted.app") {
            val expected = ManualPackageEvidence.assess(packageId, rows, device)
            assertEquals(expected, scan.assess(packageId, rows))
            assertEquals(expected, scan.assess(packageId, rows))
        }
        // An unrelated/missing installed inventory must not reuse cached proximity.
        val changed = device.copy(installedPackages = setOf(id), manufacturer = "Other")
        assertEquals(ManualPackageEvidence.assess(id, rows, changed), scan.assess(id, rows, changed))
        assertEquals(ManualPackageEvidence.assess(id, rows, device), scan.assess(id, rows))
        // Same profile ID with different content must not reuse identity-keyed rows.
        val replaced = donor.copy(packages = donor.packages.map { it.copy(observedRisk = "Высокий") })
        assertEquals(ManualPackageEvidence.assess(id, listOf(replaced), device),
            scan.assess(id, listOf(replaced)))
        val mutable = footprint.toMutableSet()
        val initial = device.copy(installedPackages = mutable)
        val snapshot = ManualPackageEvidence.Scan(initial)
        snapshot.assess(id, rows, initial)
        mutable.clear()
        assertEquals(ManualPackageEvidence.assess(id, rows, initial), snapshot.assess(id, rows, initial))
    }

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

    @Test fun productAndCodenameBridgeRetailAndOdmWithStrictRebootEvidence() {
        val anchors = setOf("com.vendor.anchor1", "org.vendor.anchor2")
        val packages = setOf(id) + anchors + (1..20).map { "com.vendor.other$it" }
        val row = report("Retail TV").copy(manufacturer = "Retail", device = "menlo", android = "Android TV 11",
            primaryProductCode = "BARTU_Jvc", primaryPackages = packages, rebootCheckedPackages = packages,
            firmware = "RTM7.230903.063", exactOwnerProfile = true)
        val unit = device.copy(manufacturer = "ODM", brand = "ODM", product = "BARTU_Jvc", model = "Android TV",
            deviceCode = "menlo", sdk = 30, installedPackages = setOf(id) + anchors)
        fun check(d: ManualPackageEvidence.Device = unit, vararg reports: CleanYourTvReferenceDatabase.ProfileReference) =
            ManualPackageEvidence.assess(id, reports.toList().ifEmpty { listOf(row) }, d)
        val result = check()
        assertTrue(result.eligible && result.strictManual)
        assertEquals(DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, result.observations.single().basis)
        assertTrue(result.capabilityFirmwares.isEmpty())
        assertFalse(ExactCatalogueProfilePolicy.matches(row, unit))
        for (wrong in listOf(unit.copy(product = "BARTU_other"), unit.copy(product = ""),
            unit.copy(deviceCode = "other"), unit.copy(sdk = 28),
            unit.copy(installedPackages = setOf(id, anchors.first())), unit.copy(installedPackages = anchors))) {
            assertFalse(wrong.toString(), check(wrong).eligible)
        }
        assertFalse(check(unit, row.copy(provisional = true)).eligible)
        assertFalse(check(unit, row.copy(board = "wrong")).eligible)
        assertFalse(check(unit, row.copy(rebootCheckedPackages = emptySet(), ownerListedPackages = packages)).eligible)
        assertFalse(check(unit, row.copy(conditionalBatchPackages = setOf(id))).eligible)
        assertFalse(check(unit.copy(product = "SMART_TV"), row.copy(primaryProductCode = "SMART_TV")).eligible)
        val full = row.copy(primaryFirmwareIdentity = CleanYourTvReferenceDatabase.FirmwareIdentity("RTM7.230903.063","11026774"))
        val actual = unit.copy(buildId = "RTM7.230903.063", incremental = "11026774", installedPackages = setOf(id))
        assertTrue(check(actual, full).eligible)
        assertFalse(check(actual.copy(incremental = "other"), full).eligible)
        val keep = row.copy(id = "keep", manufacturer = "OtherRetail", packages = emptyList(),
            keepPackages = setOf(id), rebootCheckedPackages = emptySet())
        assertFalse(check(unit, row, keep).eligible)
        assertFalse(check(unit, row, report("risk", "Высокий")).eligible)
    }

    @Test fun reviewedShortDeviceModelRequiresLiteralFirmwareAndIndividualRebootRow() {
        val fp = "TCL/G08_4K_GB/G08:12/STT2.221228.001/AS34:user/release-keys"
        val rows = setOf(id) + (1..20).map { "com.tcl.other$it" }
        val row = report("Retail sale label").copy(manufacturer = "TCL", android = "Android TV 12",
            firmware = fp, device = "G08", primaryProductCode = "G08_4K_GB",
            primaryFirmwareIdentity = CleanYourTvReferenceDatabase.FirmwareIdentity("STT2.221228.001", "AS34", fp),
            primaryPackages = rows, rebootCheckedPackages = setOf(id), ownerListedPackages = setOf(id),
            reviewedAndroidModel = "Smart TV Pro", reviewedModelPackages = setOf(id), exactOwnerProfile = false)
        val actual = ManualPackageEvidence.Device("TCL", "Smart TV Pro", "", listOf(fp), setOf(id),
            "G08", 31, "STT2.221228.001", "AS34", "TCL", fp, "G08_4K_GB")
        fun assessment(d: ManualPackageEvidence.Device = actual,
                       p: CleanYourTvReferenceDatabase.ProfileReference = row) =
            ManualPackageEvidence.assess(id, listOf(p), d)
        val evidence = assessment()
        assertTrue(evidence.eligible && evidence.strictManual)
        assertEquals(DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, evidence.observations.single().basis)
        assertTrue(evidence.capabilityFirmwares.isEmpty())
        assertEquals(evidence, ManualPackageEvidence.Scan(actual).assess(id, listOf(row)))
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(row), actual).isEmpty())
        for (wrong in listOf(actual.copy(model = "Other model"), actual.copy(manufacturer = "Other"),
            actual.copy(product = "G08_4K_US"), actual.copy(deviceCode = "G07"),
            actual.copy(sdk = 34), actual.copy(buildId = "Other"), actual.copy(incremental = "AS36"),
            actual.copy(fingerprint = fp.replace("AS34", "AS36")), actual.copy(fingerprint = ""),
            actual.copy(installedPackages = emptySet()))) {
            assertFalse(wrong.toString(), assessment(wrong).eligible)
        }
        for (wrong in listOf(row.copy(reviewedAndroidModel = null),
            row.copy(reviewedModelPackages = emptySet()), row.copy(rebootCheckedPackages = emptySet()),
            row.copy(conditionalBatchPackages = setOf(id)), row.copy(keepPackages = setOf(id)),
            row.copy(provisional = true), row.copy(board = "wrong"))) {
            assertFalse(assessment(actual, wrong).eligible)
        }
        val keep = row.copy(id = "keep", keepPackages = setOf(id), packages = emptyList(),
            rebootCheckedPackages = emptySet(), reviewedModelPackages = emptySet())
        assertFalse(ManualPackageEvidence.assess(id, listOf(row, keep), actual).eligible)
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
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(reports, unit.copy(sdk = 30)).isEmpty())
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

    @Test fun crossBrandMediaPreloadRequiresThreeIndependentSourcesAndStrictLocalGate() {
        val app = "org.example.streaming"
        val target = device.copy(manufacturer = "UnknownVendor", model = "Unknown", board = "unknown",
            installedPackages = setOf(app), sdk = 30)
        fun source(n: Int, reboot: Boolean = false) = report("Vendor$n").copy(
            manufacturer = "Vendor$n", firmware = "Build$n", android = "Android TV 11",
            primaryPackages = setOf(app, "org.vendor$n.other"),
            packages = listOf(report("X").packages.single().copy(packageName = app)),
            rebootCheckedPackages = if (reboot) setOf(app) else emptySet(),
            ownerListedPackages = setOf(app),
            primaryFirmwareIdentity = if (reboot) CleanYourTvReferenceDatabase.FirmwareIdentity(
                "Build$n", "1", "Vendor$n/device/device:11/Build$n/1:user/release-keys") else null)
        val rows = listOf(source(1, true), source(2), source(3))
        fun assess(testRows: List<CleanYourTvReferenceDatabase.ProfileReference> = rows,
                   preload: Boolean = true, unit: ManualPackageEvidence.Device = target) =
            ManualPackageEvidence.assess(app, testRows, unit, preload)
        val supported = assess()
        assertTrue(supported.eligible)
        assertTrue(supported.independentApp)
        assertTrue(supported.strictManual)
        assertTrue(supported.capabilityFirmwares.isEmpty())
        assertEquals(3, supported.observations.size)
        assertEquals(supported, ManualPackageEvidence.Scan(target).assess(app, rows, standalonePreload = true))
        assertFalse(assess(preload = false).eligible)
        assertFalse(assess(rows.take(2)).eligible)
        assertFalse(assess(listOf(source(1), source(2), source(3))).eligible)
        assertFalse(assess(listOf(rows[0], rows[1], rows[2].copy(manufacturer = rows[1].manufacturer))).eligible)
        assertFalse(assess(listOf(rows[0], rows[1], rows[2].copy(primaryPackages = rows[1].primaryPackages))).eligible)
        assertFalse(assess(listOf(rows[0], rows[1], rows[2].copy(provisional = true))).eligible)
        assertFalse(assess(listOf(rows[0], rows[1], rows[2].copy(conditionalBatchPackages = setOf(app)))).eligible)
        assertFalse(assess(rows + source(4).copy(keepPackages = setOf(app))).eligible)
        assertFalse(assess(unit = target.copy(sdk = 28)).eligible)
        assertFalse(assess(unit = target.copy(installedPackages = emptySet())).eligible)
    }
    @Test fun reviewedExternalMediaReportOnlyCorroboratesManualNetflixOnApi28() {
        val netflix = "com.netflix.ninja"
        val target = device.copy(manufacturer = "UnknownVendor", model = "Unknown", board = "unknown",
            installedPackages = setOf(netflix), sdk = 28)
        fun source(n: Int) = report("Vendor$n").copy(
            manufacturer = "Vendor$n", firmware = "Build$n", android = "Android TV 9",
            primaryPackages = setOf(netflix, "org.vendor$n.other"),
            packages = listOf(report("X").packages.single().copy(packageName = netflix)),
            rebootCheckedPackages = emptySet(), ownerListedPackages = setOf(netflix),
            ownerTestedPackages = emptySet(), primaryFirmwareIdentity = null,
            exactOwnerProfile = false)
        val rows = listOf(source(1), source(2))
        val supported = ManualPackageEvidence.assess(netflix, rows, target, standalonePreload = true)
        assertTrue(supported.eligible)
        assertTrue(supported.independentApp)
        assertTrue(supported.strictManual)
        assertTrue(supported.capabilityFirmwares.isEmpty())
        assertTrue(supported.observations.any { it.profileId == "external-alex777x-aquaman-2055-netflix" && it.rebootChecked })
        assertFalse(ManualPackageEvidence.assess(netflix, rows, target, standalonePreload = false).eligible)
        assertFalse(ManualPackageEvidence.assess(netflix, rows.take(1), target, standalonePreload = true).eligible)
        assertFalse(ManualPackageEvidence.assess(netflix, rows, target.copy(sdk = 30), standalonePreload = true).eligible)
        assertFalse(ManualPackageEvidence.assess(netflix, rows + source(3).copy(keepPackages = setOf(netflix)), target, standalonePreload = true).eligible)
        val external = ReviewedStandaloneMediaReports.reports(netflix, 28).single()
        assertFalse(external.exactOwnerProfile)
        assertEquals(setOf(netflix), external.rebootCheckedPackages)
        assertEquals(25, external.primaryPackages.size)
        assertTrue(ReviewedStandaloneMediaReports.reports("com.amazon.amazonvideo.livingroom", 28).isEmpty())
    }

}

