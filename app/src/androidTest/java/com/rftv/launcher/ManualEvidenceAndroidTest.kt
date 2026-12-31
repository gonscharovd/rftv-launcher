package com.rftv.launcher

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.widget.Switch
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManualEvidenceAndroidTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test fun updatedCatalogueKeepsPrimaryBuildSeparateAndPreservesReviewedSberEvidence() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val mosr4 = profiles.single { it.id == "xiaomi-mitv-mosr4" }
        assertEquals("RTM5.220609.003.1585", mosr4.firmware)
        assertTrue(ExactCatalogueProfilePolicy.androidMatches(mosr4.android, 30))
        assertFalse(ExactCatalogueProfilePolicy.androidMatches(mosr4.android, 34))
        assertTrue("The provisional Android 14 report must not create a verified firmware route",
            mosr4.variantManualReports.none { it.sdk == 34 })
        assertFalse(mosr4.exactOwnerProfile)

        val pb766 = profiles.single { it.id == "sber-salute-tv-pb766" }
        assertEquals(setOf("ru.sberdevices.survey", "ru.sberdevices.bugreporter",
            "ru.sberdevices.starcleaner", "ru.sberdevices.music", "ru.sberdevices.videos",
            "ru.sberdevices.starlivetv", "ru.sberdevices.sberplay", "ru.sberdevices.starbrowser",
            "com.salute.star"), pb766.rebootCheckedPackages)
    }

    @Test fun alternateOnlyPackagesRemainReferenceOnlyUnlessSeparatelyVerified() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        for (profile in profiles.filter { it.source.startsWith("https://github.com/Gathin23/cleanyourtv/tree/main/examples/") }) {
            assertTrue(profile.id, profile.ownerListedPackages.all { it in profile.primaryPackages })
            assertTrue(profile.id, profile.rebootCheckedPackages.all { it in profile.primaryPackages })
            assertTrue(profile.id, profile.ownerTestedPackages.all { it in profile.primaryPackages })
        }
        // Real alternative retail-model lists used to be folded into the
        // parent manual donor set. Keep their reference rows, never grant.
        for ((profileId, packageId) in listOf(
                "oneplus-tv-y1" to "com.google.android.tvlauncher",
                "tcl-65c7k-google-tv" to "com.mediatek.backgrounddetection",
                "hikeen-smart-rtd285o" to "com.android.cts.ctsshim")) {
            val p = profiles.single { it.id == profileId }
            assertTrue(profileId, p.packages.any { it.packageName == packageId })
            assertFalse(profileId, packageId in p.primaryPackages)
            assertFalse(profileId, packageId in p.ownerListedPackages)
            val sdk = (24..36).first { ExactCatalogueProfilePolicy.androidMatches(p.android, it) }
            val unit = ManualPackageEvidence.Device(p.manufacturer.orEmpty(), p.model.orEmpty(),
                p.board.orEmpty(), listOf(p.firmware.orEmpty()), p.primaryPackages + packageId,
                p.device.orEmpty(), sdk)
            assertFalse(profileId, ManualPackageEvidence.assess(packageId, listOf(p), unit).eligible)
        }
    }

    @Test fun unmatchedFirmwareDoesNotReadRolesForImpossibleAutomaticCleanup() {
        val controller = TvManagerPackageController(instrumentation.targetContext,
            { null }, { -1 }, { PackageOperationPolicy.AccessMode.NONE })
        assertTrue(controller.integrityVerified())
        assertFalse("Reference emulator has no exact owner profile", controller.hasExactCleanupProfile())
        var roleReads = 0
        controller.beforeProtectionSnapshotReadForTest = { roleReads++ }
        try {
            assertTrue(controller.automaticCandidates().isEmpty())
            assertEquals("No possible automatic action needs no role inventory", 0, roleReads)
        } finally { controller.beforeProtectionSnapshotReadForTest = null }
    }

    @Test fun recordedIdentitiesAcrossRealCatalogueRequireStrictManualEvidence() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val result = CatalogueIdentityRegression.verify(profiles)
        android.util.Log.i("RFTV_IDENTITY_MATRIX", result.toString())
    }

    @Test fun inventoryScanPreservesRealCatalogueEvidenceAcrossModels() {
        val all = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(all)
        assertTrue("Real bundled source", all.size >= 500)
        val common = index.entries.sortedByDescending { it.value.size }.map { it.key }.take(160)
        for (id in listOf("sber-salute-tv-at30a6", "xiaomi-mitv-ayfr0", "tcl-43p7l",
                "sony-kd-43x8000g", "indurama-google-tv-4k-ktc-hongkong")) {
            val p = all.single { it.id == id }
            val fw = p.primaryFirmwareIdentity
            val fp = fw?.fingerprint ?: p.primaryFingerprintPrefix?.plus(":user/release-keys").orEmpty()
            val build = fw?.buildId ?: fp.split('/').getOrNull(3).orEmpty()
            val inc = fw?.incremental ?: fp.split('/').getOrNull(4)?.substringBefore(':').orEmpty()
            val sdk = (24..36).firstOrNull { ExactCatalogueProfilePolicy.androidMatches(p.android, it) } ?: 28
            val installed = p.primaryPackages + common
            val unit = ManualPackageEvidence.Device(p.primaryProductIdentity?.manufacturer ?: p.manufacturer.orEmpty(),
                p.primaryProductIdentity?.model ?: p.primaryAndroidModel ?: p.model.orEmpty(), p.board.orEmpty(),
                listOf(fp, build, inc), installed, p.primaryProductIdentity?.device ?: p.device.orEmpty(), sdk,
                build, inc, p.manufacturer.orEmpty(), fp, p.primaryProductCode.orEmpty())
            val scan = ManualPackageEvidence.Scan(unit)
            installed.forEach { packageId ->
                val rows = index[packageId].orEmpty()
                assertEquals("$id / $packageId", ManualPackageEvidence.assess(packageId, rows, unit),
                    scan.assess(packageId, rows, unit))
            }
        }
    }

    @Test fun actualProductCodeReportBridgesAnOdmAliasOnlyForManualReview() {
        val all = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(all)
        val profile = all.single { it.id == "aurzen-boom-air" }
        val id = "com.google.android.feedback"
        val fw = requireNotNull(profile.primaryFirmwareIdentity)
        val fp = requireNotNull(fw.fingerprint)
        val unit = ManualPackageEvidence.Device("ODM alias", "Android TV", profile.board.orEmpty(),
            listOf(fp, fw.buildId, fw.incremental), setOf(id), profile.device.orEmpty(), 30,
            fw.buildId, fw.incremental, "ODM alias", fp, "AURZEN_BOOMAIR")
        val evidence = ManualPackageEvidence.assess(id, index[id].orEmpty(), unit)
        assertTrue(evidence.eligible && evidence.strictManual)
        assertTrue(evidence.observations.any { it.basis == DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT })
        assertTrue(evidence.capabilityFirmwares.isEmpty())
        assertFalse(ExactCatalogueProfilePolicy.matches(profile, unit))
        for (wrong in listOf(unit.copy(product = "OTHER_PRODUCT_999"), unit.copy(deviceCode = "other"),
                unit.copy(sdk = 28), unit.copy(incremental = "other"))) {
            assertFalse(ManualPackageEvidence.assess(id, index[id].orEmpty(), wrong).observations.any {
                it.basis == DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT
            })
        }
    }

    @Test fun sparsePrimarySourcesRequireClearLocalFactsAndVerifiedAccess() {
        checkSparsePreviews()
    }

    // Real indexed catalogue, synthetic local apps. The API 28 smoke test also
    // feeds each result to the actual inventory row and remote-focus control.
    internal fun checkSparsePreviews(launcher: MainActivity? = null) {
        val context = instrumentation.targetContext
        var id = "com.google.android.feedback"
        var connected = true
        var changes = 0
        val shell = object : ITvManagerShellService.Stub() {
            override fun getUid() = 2000
            override fun destroy() = Unit
            override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String {
                changes++
                return "unexpected command"
            }
        }
        val controller = TvManagerPackageController(context, { if (connected) shell else null },
            { 2000 }, { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
        val app = ApplicationInfo().apply {
            packageName = id
            uid = 12888
            enabled = true
            flags = ApplicationInfo.FLAG_SYSTEM
            nonLocalizedLabel = "Feedback"
        }
        val installed = context.packageManager.getPackageInfo(context.packageName,
            if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES)
        val info = PackageInfo().apply {
            packageName = id
            applicationInfo = app
            firstInstallTime = installed.firstInstallTime
            if (android.os.Build.VERSION.SDK_INT >= 28) signingInfo = installed.signingInfo
            else signatures = installed.signatures
        }
        val roles = TvManagerPackageController.ProtectionSnapshot(emptySet(), true, emptySet())
        fun unit(maker: String, sdk: Int, vararg others: String) =
            ManualPackageEvidence.Device(maker, "Fixture-392", "other-board", listOf("Fixture.9800"),
                others.toSet() + id, "other-device", sdk)
        val xiaomi = unit("Xiaomi", 30, "com.xiaomi.mitv.smartshare", "com.xiaomi.mitv.tvmanager")
        fun check(device: ManualPackageEvidence.Device, status: PackageTrafficLightPolicy.Status, allowed: Boolean,
                  automatic: Boolean = false, snapshot: TvManagerPackageController.ProtectionSnapshot = roles,
                  owners: Array<String>? = arrayOf(id), exact: Boolean = false,
                  expectedSource: TraceCode = TraceCode.SPARSE_PRIMARY): TvManagerPackageController.Preview {
            var reads = 0
            val mode = if (automatic) PackageOperationPolicy.Mode.AUTOMATIC else PackageOperationPolicy.Mode.MANUAL
            val entry = if (exact) TvManagerProfiles.PackageEntry(id, "Test", "optional", "Test",
                verifiedOptional = true, confidenceHigh = true, dependenciesVerified = true) else null
            val preview = requireNotNull(controller.previewFromMetadata(app, info, 0, mode, false, device,
                entry, exact, snapshot, { listOf(info) }) { reads++; info to owners })
            val detail = "$device " + preview.trace.codes
            assertEquals(detail, status, preview.trafficLight)
            assertEquals(detail, allowed, preview.decision.allowed)
            assertTrue(detail, reads <= 1)
            if (allowed) {
                assertEquals(1, reads)
                assertTrue(preview.requiresIndividualWarning)
                assertTrue(expectedSource in preview.trace.codes)
                assertTrue(TraceCode.STRICT_CLEAR in preview.trace.codes)
                assertTrue(preview.evidence.capabilityFirmwares.isEmpty())
            }
            if (launcher != null && !automatic) instrumentation.runOnMainSync {
                assertEquals(status, launcher.inventoryStatus(app, preview))
                val toggle = launcher.manualSwitch(app, id, preview, connected, false, false)
                assertEquals(allowed, toggle.isEnabled)
                assertEquals(allowed, toggle.isFocusable)
                assertEquals(allowed, toggle.isClickable)
            }
            return preview
        }
        val yellow = PackageTrafficLightPolicy.Status.YELLOW
        val red = PackageTrafficLightPolicy.Status.RED
        for ((profile, device) in listOf(
            "reviewed-xiaomi-mooq1-android11-9021" to xiaomi,
            "sony-bravia-4k-ur3" to unit("Sony", 29, "com.sony.dtv.assistantadapter", "com.sony.dtv.da.service"),
            "tcl-43s434" to unit("TCL", 28, "com.tcl.appmarket2", "com.tcl.bi"),
            "philips-55oled820" to unit("TPV", 34).copy(model = "Philips_Google_TV_TA5", deviceCode = "PH1M_WW_9972")
        )) {
            assertTrue(profile, check(device, yellow, true).evidence.observations.any { it.profileId == profile })
            check(device, yellow, false, automatic = true)
        }
        // An owner-choice conditional row is not an independent sparse anchor.
        val conditionalTcl = unit("TCL", 28, "com.tcl.appmarket2", "com.tcl.assistant")
        check(conditionalTcl, red, false)
        check(conditionalTcl, red, false, automatic = true)
        check(xiaomi.copy(manufacturer = "Sony"), red, false)
        check(xiaomi.copy(installedPackages = setOf(id)), red, false)
        check(xiaomi, red, false, snapshot = roles.copy(dynamicProtectedPackages = setOf(id)))
        check(xiaomi, red, false, snapshot = roles.copy(tvInputServicePackages = setOf(id)))
        check(xiaomi, yellow, false, snapshot = roles.copy(dynamicRolesKnown = false))
        check(xiaomi, red, false, owners = arrayOf(id, "other.owner"))
        check(xiaomi, yellow, false, owners = null)
        info.requestedPermissions = arrayOf("android.permission.DVB_DEVICE")
        info.requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        assertTrue(TraceCode.CORE_GRANT in check(xiaomi, red, false).trace.codes)
        info.requestedPermissions = null
        info.requestedPermissionsFlags = null
        info.providers = arrayOf(android.content.pm.ProviderInfo().apply { exported = true })
        check(xiaomi, yellow, false)
        info.providers = null
        connected = false
        assertTrue(check(xiaomi, yellow, false).dependenciesVerified)

        val catalogue = CleanYourTvReferenceDatabase.load(context).associateBy { it.id }
        fun select(profileId: String, packageId: String, sdk: Int): ManualPackageEvidence.Device {
            val source = catalogue.getValue(profileId)
            id = packageId
            app.packageName = id
            info.packageName = id
            return unit(requireNotNull(source.manufacturer), sdk).copy(model = source.model.orEmpty(),
                deviceCode = source.device.orEmpty(), installedPackages = source.primaryPackages + id)
        }
        val sony = select("sony-kd-43x8000g", "com.sony.dtv.smarthelp", 28)
        val offline = check(sony, yellow, false)
        assertTrue(offline.dependenciesVerified)
        connected = true
        val verified = check(sony, yellow, true, expectedSource = TraceCode.KEEP_IF_USED)
        assertEquals("sony-kdl-43w950d", verified.evidence.keepProfile)
        assertTrue(verified.evidence.observations.any { it.profileId == "sony-kd-43x8000g" })
        assertTrue(verified.evidence.observations.all { it.rebootChecked && it.profileId != verified.evidence.keepProfile })
        assertTrue(verified.decision.reason.contains("если пользуетесь"))
        check(sony, yellow, false, automatic = true, exact = true)
        check(sony, red, false, snapshot = roles.copy(dynamicProtectedPackages = setOf(id)))
        check(sony, red, false, owners = arrayOf(id, "other.owner"))
        info.providers = arrayOf(android.content.pm.ProviderInfo().apply {
            exported = true
            packageName = id
            name = "$id.ExternalProvider"
            authority = "$id.provider"
        })
        check(sony, yellow, false)
        info.providers = null
        info.services = arrayOf(android.content.pm.ServiceInfo().apply {
            exported = true
            packageName = id
            name = "$id.Companion"
            permission = "android.permission.BIND_COMPANION_DEVICE_SERVICE"
        })
        check(sony, yellow, false)
        info.services = null
        // A weak same-brand list is insufficient. Accessibility and real
        // dependency KEEP notes are unconditional, even with other donors.
        val calendar = select("xiaomi-mitv-aesp0", "com.google.android.syncadapters.calendar", 28)
        assertTrue(check(calendar, red, false).evidence.keepIfUsed)
        val reader = select("philips-65oled706", "com.google.android.marvin.talkback", 30)
        assertTrue(check(reader, red, false).evidence.conflict)
        val hotel = select("sony-kd-43x8000g", "com.sony.dtv.b2b.hotelmode", 28)
        assertTrue(check(hotel, red, false).evidence.conflict)

        // Public catalogue ID, synthetic components. A second source cannot
        // certify a privileged companion binding or an external provider.
        val companion = select("sber-salute-tv-pb766", "com.salute.star", 30)
        app.flags = 0
        info.providers = arrayOf(android.content.pm.ProviderInfo().apply {
            exported = true
            packageName = id
            name = "$id.ExternalProvider"
            authority = "$id.provider"
        })
        info.services = arrayOf(android.content.pm.ServiceInfo().apply {
            exported = true
            packageName = id
            name = "$id.Companion"
            permission = "android.permission.BIND_COMPANION_DEVICE_SERVICE"
        })
        val locked = check(companion, yellow, false)
        assertTrue(locked.evidence.eligible)
        assertTrue(TraceCode.EXPORTED_PROVIDER in locked.trace.codes)
        assertTrue(TraceCode.EXTERNAL_SERVICE in locked.trace.codes)
        assertTrue(TraceCode.DEPENDENCY_UNKNOWN in locked.trace.codes)
        assertEquals(0, changes)
    }

    @Test fun combinedDisplayMetadataPreservesEveryDecisionAndCutsBaseQueries() {
        val context = instrumentation.targetContext
        val changes = java.util.concurrent.atomic.AtomicInteger()
        val service = object : ITvManagerShellService.Stub() {
            override fun getUid() = 2000
            override fun destroy() { changes.incrementAndGet() }
            override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String {
                changes.incrementAndGet()
                return "unexpected command"
            }
        }
        val controller = TvManagerPackageController(context, { service }, { 2000 },
            { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
        controller.refreshProtectionSnapshot()
        val apps = context.packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
        val ids = apps.mapTo(mutableSetOf()) { it.packageName }
        assertTrue(apps.size > 10)
        var legacyQueries = 0
        var combinedQueries = 0
        val baseline = controller.newDisplayPreview(ids, true, combineMetadata = false,
            onBaseMetadataQuery = { legacyQueries++ })
        val combined = controller.newDisplayPreview(ids, true, onBaseMetadataQuery = { combinedQueries++ })
        val baselineRows = apps.associate { it.packageName to baseline(it, false) }
        apps.forEach { app ->
            val old = baselineRows.getValue(app.packageName)
            val actual = combined(app, false)
            assertEquals("Package preview and complete decision trace must match: ${app.packageName}", old, actual)
            if (old.preview != null) {
                val pm = context.packageManager
                val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_META_DATA
                val separateApp = pm.getApplicationInfo(app.packageName, flags)
                val separatePackage = pm.getPackageInfo(app.packageName, PackageManager.MATCH_DISABLED_COMPONENTS)
                val one = pm.getPackageInfo(app.packageName, flags)
                val oneApp = requireNotNull(one.applicationInfo)
                assertEquals(separateApp.uid, oneApp.uid)
                assertEquals(separateApp.flags, oneApp.flags)
                assertEquals(separateApp.enabled, oneApp.enabled)
                assertEquals(separateApp.sourceDir, oneApp.sourceDir)
                assertEquals(separateApp.publicSourceDir, oneApp.publicSourceDir)
                if (android.os.Build.VERSION.SDK_INT >= 26) assertEquals(separateApp.category, oneApp.category)
                assertEquals(separateApp.metaData?.keySet(), oneApp.metaData?.keySet())
                separateApp.metaData?.keySet()?.forEach { key ->
                    assertEquals(separateApp.metaData?.get(key), oneApp.metaData?.get(key))
                }
                assertEquals(separatePackage.sharedUserId, one.sharedUserId)
                assertEquals(separatePackage.firstInstallTime, one.firstInstallTime)
                assertEquals(separatePackage.lastUpdateTime, one.lastUpdateTime)
            }
        }
        assertTrue("Real PackageManager base lookup count: before=$legacyQueries after=$combinedQueries",
            legacyQueries > 0 && combinedQueries * 4 <= legacyQueries * 3)
        android.util.Log.i("RFTV_DISPLAY_METADATA", "apps=${apps.size} baseQueries=$legacyQueries->$combinedQueries")

        // A disagreement with the inventory must fall back to both old lookups,
        // not authorize an action from mismatched combined metadata.
        val knownApp = apps.first { baselineRows[it.packageName]?.preview != null }
        val stale = ApplicationInfo(knownApp).apply { uid = knownApp.uid + 1 }
        var mismatchedQueries = 0
        val fallback = controller.newDisplayPreview(ids, true,
            onBaseMetadataQuery = { mismatchedQueries++ })
        assertEquals(baselineRows.getValue(knownApp.packageName), fallback(stale, false))
        assertEquals(3, mismatchedQueries)
        assertEquals(0, changes.get())
    }

    @Test fun reportCoversWholeScanWithoutShellChangesOrFreeText() {
        val context = instrumentation.targetContext
        val changes = java.util.concurrent.atomic.AtomicInteger()
        val service = object : ITvManagerShellService.Stub() {
            override fun getUid() = 2000
            override fun destroy() { changes.incrementAndGet() }
            override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String {
                changes.incrementAndGet()
                return "unexpected command"
            }
        }
        val controller = TvManagerPackageController(context, { service }, { 2000 },
            { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
        controller.refreshProtectionSnapshot()
        val apps = context.packageManager.getInstalledApplications(android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
        val ids = apps.mapTo(mutableSetOf()) { it.packageName }
        val scan = controller.newDisplayPreview(ids, true)
        val rows = apps.map { app ->
            val (preview, trace) = scan(app, false)
            assertEquals(app.packageName, trace.packageId)
            assertEquals(preview?.decision?.allowed == true, trace.canDisable)
            assertEquals(preview?.canEnablePreExisting == true, trace.canEnable)
            assertEquals(preview?.canRestoreOwned == true, trace.canRestore)
            assertEquals(preview?.trafficLight ?: PackageTrafficLightPolicy.Status.RED, trace.status)
            trace
        }
        assertTrue(TraceCode.OWN_PACKAGE in rows.single { it.packageId == context.packageName }.codes)
        val failed = controller.newDisplayPreview(ids, false)(apps.first(), false)
        assertNull(failed.preview)
        assertTrue(TraceCode.STORE_UNVERIFIED in failed.trace.codes)
        val installed = context.packageManager.getPackageInfo(context.packageName, 0)
        val build = requireNotNull(PackageDecisionReport.buildIdentity(installed))
        val report = PackageDecisionReport(rows, android.os.Build.VERSION.SDK_INT, controller.catalogueRevision, true, build)
        val writer = java.io.StringWriter()
        report.write(writer)
        val lines = writer.toString().trimEnd().lines().map { org.json.JSONObject(it) }
        assertEquals(1, lines.first().getInt("schema"))
        assertEquals("scoped-reboot-evidence-v2", lines.first().getString("policy"))
        assertTrue(report.visibleContext().contains("RFTV ${installed.versionName} (${build.code})"))
        assertEquals(installed.versionName, lines.first().getString("launcherVersion"))
        val installedCode = if (android.os.Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
        assertEquals(installedCode, lines.first().getLong("launcherVersionCode"))
        assertNull(PackageDecisionReport.buildIdentity(null))
        assertEquals("bd19f087e7cad689bceea9c2f1d95c7c92c11d82", controller.catalogueRevision)
        assertEquals(controller.catalogueRevision, lines.first().getString("catalogue"))
        assertTrue(report.visibleContext().contains("База CleanYourTV: bd19f08"))
        assertTrue(report.visibleContext().contains("Доступ для очистки: получен"))
        assertTrue(PackageDecisionReport(emptyList(), 28, null, false).visibleContext().contains("только просмотр"))
        assertTrue(PackageDecisionReport(emptyList(), 28, "invalid", false).visibleContext().contains("версия неизвестна"))
        assertEquals(ids.size, lines.first().getInt("count"))
        assertEquals(ids.sorted(), lines.drop(1).map { it.getString("id") })
        assertEquals(setOf("schema", "policy", "sdk", "catalogue", "channelReady", "count", "launcherVersion", "launcherVersionCode"),
            lines.first().keys().asSequence().toSet())
        val unknown = java.io.StringWriter().also { PackageDecisionReport(emptyList(), 28, null, false).write(it) }
        assertFalse(org.json.JSONObject(unknown.toString().trim()).has("launcherVersion"))
        for (row in lines.drop(1)) {
            assertEquals(setOf("id", "setting", "mode", "status", "checked", "individualWarning",
                "canDisable", "canEnable", "canRestore", "checks", "donors", "riskProfile",
                "keepProfile", "reviewRequirements"), row.keys().asSequence().toSet())
            assertTrue(row.getJSONArray("checks").length() > 0)
        }
        assertEquals(0, changes.get())
    }

    @Test fun permissionInventoryReadsOncePerDisplayScanAndDoesNotReuseFailedData() {
        var count = 0
        fun read(): List<android.content.pm.PackageInfo> {
            count++
            return emptyList()
        }
        val first = displayPermissionInventory(::read)
        assertEquals(0, count)
        first()
        first()
        assertEquals(1, count)
        val second = displayPermissionInventory(::read)
        second()
        second()
        assertEquals(2, count)
        val failing = displayPermissionInventory { count++; error("Unavailable") }
        repeat(2) { assertTrue(runCatching { failing() }.isFailure) }
        assertEquals(3, count)
    }

    @Test fun realAssetsSeparateVerifiedObservationsFromNamesAndConflicts() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val device = ManualPackageEvidence.Device("unknown OEM", "SaluteTV", "m7332_eu", emptyList(), setOf("ru.sberdevices.survey", "ru.sberdevices.bugreporter", "ru.sberdevices.starcleaner", "ru.sberdevices.openbeta", "ru.sberdevices.smarthome.promo", "ru.sberdevices.music", "ru.sberdevices.videos", "ru.sberdevices.sberplay", "ru.sberdevices.starbrowser", "ru.sberdevices.starlivetv", "ru.sberdevices.starprofile", "ru.sberdevices.starscreensaver", "ru.sberdevices.subscriptions", "ru.sberdevices.huaweicast", "com.salute.star", "ru.sberdevices.starlauncher", "ru.sberdevices.parentcontrol", "ru.sberdevices.startube", "ru.sberdevices.starkidsroom.prod"))
        fun assess(id: String) = ManualPackageEvidence.assess(id, index[id].orEmpty(), device)
        val result = assess("ru.sberdevices.survey")
        assertTrue(result.examples, result.eligible)
        assertTrue(result.observations.size >= 2)
        assertTrue(assess("ru.sberdevices.bugreporter").eligible)
        assertTrue(assess("ru.sberdevices.starcleaner").eligible)
        assertTrue(assess("ru.sberdevices.openbeta").eligible)
        assertTrue(assess("ru.sberdevices.smarthome.promo").eligible)
        assertTrue(profiles.first { it.id == "sber-salute-tv-pb766" }.rebootCheckedPackages
            .none { it in setOf("ru.sberdevices.openbeta", "ru.sberdevices.smarthome.promo") })
        assertTrue(assess("ru.sberdevices.starlauncher").conflict)
        assertFalse(assess("ru.sberdevices.survey.extra").eligible)
        // Two independent reboot-checked primary lists; the optional content
        // role was checked explicitly against the upstream package notes.
        listOf("music", "videos", "sberplay", "starbrowser", "starlivetv").forEach {
            assertTrue(it, assess("ru.sberdevices.$it").eligible)
        }
        assertTrue("Installed smart-home app should have compatible owner evidence", assess("com.salute.star").eligible)
        assertFalse("Absent app must not become a cleanup candidate", ManualPackageEvidence.assess("com.salute.star",
            index["com.salute.star"].orEmpty(), device.copy(installedPackages = device.installedPackages - "com.salute.star")).eligible)
        assertTrue(assess("ru.sberdevices.parentcontrol").conflict)
        val subscriptions = assess("ru.sberdevices.subscriptions")
        assertTrue(subscriptions.examples, subscriptions.eligible)
        assertTrue(subscriptions.observations.count { it.rebootChecked } >= 1)
        assertEquals("Подписки SberPrime. На PB766 пакет снова включился при загрузке.", subscriptions.purpose)
        val late = assess("ru.sberdevices.startube")
        assertTrue("Active owner list must retain late-installed package as manual evidence", late.eligible)
        assertFalse(late.observations.any { it.rebootChecked || it.ownerRunConfirmed })
        assertEquals(setOf("owner-list-only"), late.capabilityFirmwares)
        assertFalse("Late installation is never an automatic grant", "ru.sberdevices.startube" in profiles.single { it.id == "sber-salute-tv-at30a6" }.rebootCheckedPackages)
        assertFalse(assess("ru.sberdevices.starkidsroom.prod").observations.any { it.rebootChecked })
    }

    @Test fun completeCatalogueSupportsManualListsAndExactOnlyWithStrongIdentity() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        assertTrue(profiles.count { it.ownerListedPackages.isNotEmpty() } >= 350)
        val exact = profiles.filter { it.exactOwnerProfile }
        assertTrue(exact.isNotEmpty())
        val examples = exact.mapNotNull { p ->
            val android = Regex("(?:Android(?:\\s+TV)?|Google\\s+TV)\\s+(\\d+)", RegexOption.IGNORE_CASE)
                .find(p.android)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val sdk = mapOf(9 to 28, 10 to 29, 11 to 30, 12 to 31, 13 to 33, 14 to 34, 15 to 35)[android]
                ?: return@mapNotNull null
            val unit = ManualPackageEvidence.Device(p.manufacturer.orEmpty(), p.model.orEmpty(),
                p.board.orEmpty(), listOf(p.firmware.orEmpty()), p.primaryPackages, p.device.orEmpty(), sdk)
            if (ExactCatalogueProfilePolicy.matches(p, unit)) p to unit else null
        }
        assertTrue("No source-backed exact profile candidates", examples.isNotEmpty())
        examples.forEach { (profile, unit) ->
            assertFalse(ExactCatalogueProfilePolicy.matches(profile, unit.copy(firmware = listOf("different.99999"))))
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(profile), unit).isNotEmpty())
        }
    }

    @Test fun primaryConditionalBatchesNeverBecomeOrdinaryRebootDonors() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val donor = profiles.single { it.id == "tcl-43s434" }
        val other = profiles.single { it.id == "tcl-50s434" }
        val fw = requireNotNull(other.primaryFirmwareIdentity)
        val target = ManualPackageEvidence.Device(other.manufacturer.orEmpty(), other.primaryAndroidModel ?: other.model.orEmpty(),
            other.board.orEmpty(), listOf(fw.fingerprint.orEmpty()), other.primaryPackages,
            other.device.orEmpty(), 30, fw.buildId, fw.incremental, other.manufacturer.orEmpty(), fw.fingerprint.orEmpty(), other.primaryProductCode.orEmpty())
        val conditional = setOf("com.tcl.smartalexa", "com.tcl.assistant", "com.google.android.katniss")
        assertTrue(target.installedPackages.containsAll(conditional))
        assertTrue(donor.conditionalBatchPackages.containsAll(conditional))
        for (id in conditional) {
            val result = ManualPackageEvidence.assess(id, listOf(donor), target)
            assertFalse(id, result.eligible)
            assertFalse(id, result.conflict)
            assertTrue(id, result.capabilityFirmwares.isEmpty())
        }
        val control = ManualPackageEvidence.assess("com.tcl.bi", listOf(donor), target)
        assertTrue(control.eligible)
        assertTrue(control.observations.single().rebootChecked)
        assertEquals(17, control.observations.single().overlap)
        assertEquals(23, control.observations.single().total)
        // Raw footprint is retained. A conditional row is not a hard KEEP and
        // cannot enter a positive source set, including projected primary data.
        assertTrue(profiles.count { it.conditionalBatchPackages.isNotEmpty() } >= 11)
        for (p in profiles) {
            assertTrue(p.id, p.conditionalBatchPackages.intersect(p.ownerListedPackages + p.ownerTestedPackages + p.rebootCheckedPackages).isEmpty())
        }
    }

    @Test fun sonyPrimaryUnitRebootReviewDoesNotDuplicateSharedFirmware() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val first = profiles.single { it.id == "sony-kd-55xf7596" }
        val sibling = profiles.single { it.id == "sony-kd-55xf8096" }
        val fw = requireNotNull(first.primaryFirmwareIdentity)
        val fp = requireNotNull(fw.fingerprint)
        assertEquals(fp, first.firmware)
        assertEquals(fp, sibling.firmware)
        assertEquals(setOf("com.sony.dtv.discovery", "com.sony.dtv.bivlinfo"), first.rebootCheckedPackages)
        assertFalse(first.exactOwnerProfile)
        val target = ManualPackageEvidence.Device(first.manufacturer.orEmpty(), first.primaryAndroidModel ?: first.model.orEmpty(),
            first.board.orEmpty(), listOf(fp), first.primaryPackages, first.device.orEmpty(), 28, fw.buildId, fw.incremental,
            first.manufacturer.orEmpty(), fp, first.primaryProductCode.orEmpty())
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(first, sibling), target).isEmpty())
        for (id in first.rebootCheckedPackages) {
            val result = ManualPackageEvidence.assess(id, listOf(first, sibling), target)
            assertTrue(id, result.eligible)
            assertTrue(id, result.observations.any { it.profileId == first.id && it.rebootChecked })
            assertEquals(id, setOf(fp), result.capabilityFirmwares)
        }
        assertFalse("Already-off row must not become reboot-confirmed", "com.sony.dtv.promos" in first.rebootCheckedPackages)
        assertFalse("Owner choice must not become reboot-confirmed", "com.google.android.katniss" in first.rebootCheckedPackages)
    }

    @Test fun primaryExactBuildMatchesTclAp12ButNotNeighbouringAp13() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val tcl = profiles.single { it.id == "tcl-43s434" }
        val firmware = requireNotNull(tcl.primaryFirmwareIdentity)
        assertEquals("PPR1.180610.011", firmware.buildId)
        assertEquals("AP12", firmware.incremental)
        // The primary header reports "Smart TV" on Android. 43S434 is a retail SKU.
        val fp = "TCL/C02_4K_US/BeyondTV:9/PPR1.180610.011/AP12:user/release-keys"
        val actual = ManualPackageEvidence.Device("TCL", "Smart TV", "",
            listOf(fp), tcl.primaryPackages, "BeyondTV", 28, "PPR1.180610.011", "AP12", fingerprint = fp)
        assertFalse(ExactCatalogueProfilePolicy.matches(tcl, actual.copy(model = "43S434")))
        assertFalse(ExactCatalogueProfilePolicy.matches(tcl, actual.copy(manufacturer = "Other")))
        assertTrue(ExactCatalogueProfilePolicy.matches(tcl, actual))
        val trustedTcl = ExactCatalogueProfilePolicy.trustedPackages(profiles, actual)
        assertEquals(20, trustedTcl.size)
        assertTrue("com.google.android.feedback" in trustedTcl)
        assertFalse(trustedTcl.any { it in setOf("com.google.android.katniss", "com.tcl.assistant", "com.tcl.smartalexa") })
        assertFalse(ExactCatalogueProfilePolicy.matches(tcl, actual.copy(incremental = "AP13")))
        assertFalse(ExactCatalogueProfilePolicy.matches(tcl, actual.copy(fingerprint = "", firmware = listOf("PPR1.180610.011/AP12"))))
    }

    @Test fun systemProductIdentityFeedsTheAutomaticPreviewOnlyWithAnUnambiguousBuild() {
        val context = instrumentation.targetContext
        val profiles = CleanYourTvReferenceDatabase.load(context)
        val fp = "Philips/PH1M_WW_9972_20/PH1M_WW_9972:14/UKN2.241117.001/3000428:user/release-keys"
        val id = "com.tpv.nftgallery"
        val unit = ManualPackageEvidence.Device("TPV", "Philips Google TV TA5", "PH1M_WW_9972",
            listOf(fp), setOf(id), "PH1M_WW_9972", 34, "UKN2.241117.001", "3000428", fingerprint = fp)
        val service = object : ITvManagerShellService.Stub() {
            override fun getUid() = 2000
            override fun destroy() = Unit
            override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String =
                error("Read-only fixture")
        }
        val controller = TvManagerPackageController(context, { service }, { 2000 },
            { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
        val entries = controller.catalogueEntries(unit)
        assertEquals(setOf(id, "com.google.android.partnersetup", "com.google.android.onetimeinitializer",
            "com.google.android.play.games"), entries.keys)
        assertFalse("com.google.android.tungsten.setupwraith" in entries)
        assertFalse("org.droidtv.oemtabprovider" in entries)
        val other = fp.replace("3000428", "3000518")
        for (wrong in listOf(unit.copy(manufacturer = "Philips"), unit.copy(deviceCode = "other"),
            unit.copy(fingerprint = ""), unit.copy(sdk = 31), unit.copy(incremental = "3000518"),
            unit.copy(incremental = "3000518", firmware = listOf(other), fingerprint = other))) {
            assertTrue(controller.catalogueEntries(wrong).isEmpty())
        }
        // One fingerprint is shared by five retail SKUs, including unverified lists.
        val shared = "Philips/PH1M_EA_9970A/PH1M_EA_9970A:11/RTT2.211108.001/21029:user/release-keys"
        val ambiguous = ManualPackageEvidence.Device("TPV", "2021/22 Philips UHD Android TV", "PH1M_EA_9970A",
            listOf(shared), emptySet(), "PH1M_EA_9970A", 30, "RTT2.211108.001", "21029", fingerprint = shared)
        assertTrue(ExactCatalogueProfilePolicy.matches(profiles.single { it.id == "philips-65oled807" }, ambiguous))
        assertTrue(controller.catalogueEntries(ambiguous).isEmpty())
        val app = ApplicationInfo().apply { packageName = id; uid = 12888; enabled = true }
        val signer = context.packageManager.getPackageInfo(context.packageName,
            if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        val info = PackageInfo().apply {
            packageName = id
            applicationInfo = app
            firstInstallTime = signer.firstInstallTime
            if (android.os.Build.VERSION.SDK_INT >= 28) signingInfo = signer.signingInfo else signatures = signer.signatures
        }
        fun preview(d: ManualPackageEvidence.Device, roles: Set<String> = emptySet()) =
            controller.catalogueEntries(d).let { matched ->
                requireNotNull(controller.previewFromMetadata(app, info, 0, PackageOperationPolicy.Mode.AUTOMATIC,
                    false, d, matched[id], matched.isNotEmpty(),
                    TvManagerPackageController.ProtectionSnapshot(roles, true, emptySet()),
                    { listOf(info) }) { info to arrayOf(id) })
            }
        val exact = preview(unit)
        assertEquals(PackageTrafficLightPolicy.Status.GREEN, exact.trafficLight)
        assertTrue(exact.decision.allowed)
        assertFalse(preview(unit, setOf(id)).decision.allowed)
        val nearby = preview(unit.copy(incremental = "3000429", fingerprint = "", firmware = emptyList()))
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, nearby.trafficLight)
        assertFalse(nearby.decision.allowed)
    }

    @Test fun reportedModelMatrixKeepsUncertifiedAndNeighbouringBuildsClosed() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val policy = ExactCatalogueProfilePolicy
        val matches = mutableSetOf<String>()
        val trusted = mutableSetOf<String>()
        for (profile in profiles.filter { it.primaryAndroidModel != null }) {
            val fw = requireNotNull(profile.primaryFirmwareIdentity)
            val fp = requireNotNull(fw.fingerprint)
            val product = profile.primaryProductIdentity
            val sdk = (24..36).single { policy.androidMatches(profile.android, it) }
            val d = ManualPackageEvidence.Device(product?.manufacturer ?: requireNotNull(profile.manufacturer),
                requireNotNull(profile.primaryAndroidModel), profile.board.orEmpty(), listOf(fp),
                profile.primaryPackages, fp.split('/')[2].substringBefore(':'), sdk,
                fw.buildId, fw.incremental, fingerprint = fp)
            if (policy.matches(profile, d)) matches.add(profile.id)
            if (policy.trustedPackages(profiles, d).isNotEmpty()) trusted.add(profile.id)
            val next = fw.incremental + "1"
            val changed = fp.replace("/" + fw.incremental + ":", "/$next:")
            for (bad in listOf(d.copy(manufacturer = "Other"), d.copy(model = "Wrong model"),
                d.copy(deviceCode = "other"), d.copy(incremental = next),
                d.copy(incremental = next, firmware = listOf(changed), fingerprint = changed))) {
                assertTrue(profile.id, policy.trustedPackages(profiles, bad).isEmpty())
            }
        }
        assertEquals(setOf("philips-65oled807", "philips-77oled810", "tcl-43s434",
            "next-start-pro-4k", "sony-kd-55xf8096", "tcl-55q6cx1"), matches)
        assertEquals(setOf("philips-77oled810", "tcl-43s434", "next-start-pro-4k", "tcl-55q6cx1"), trusted)
        // No inferred board, fingerprint or installed inventory for the reported Xiaomi build.
        val tarzan = ManualPackageEvidence.Device("Xiaomi", "MiTV-MOOQ1", "", emptyList(),
            deviceCode = "tarzan", sdk = 30, buildId = "RTM4.220307.164", incremental = "9406")
        assertTrue(policy.trustedPackages(profiles, tarzan).isEmpty())
    }

    @Test fun sourceTaggedModelUsesActualFullFingerprintAndPreservesOwnerChoices() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val policy = ExactCatalogueProfilePolicy
        val next = profiles.single { it.id == "next-start-pro-4k" }
        val fingerprint = "Next/HPR314-Next/RMQ:14/UTT1.250214.001/C1.0.8_20260520:user/release-keys"
        val unit = ManualPackageEvidence.Device("Next", "UHD_Google_TV_STB", "unknown",
            listOf(fingerprint), next.primaryPackages, "RMQ", 34, "UTT1.250214.001", "C1.0.8_20260520", fingerprint = fingerprint)
        val selected = policy.trustedPackages(profiles, unit)
        assertEquals(17, selected.size)
        assertFalse("com.google.android.apps.tv.launcherx" in selected)
        assertFalse("com.google.android.marvin.talkback" in selected)
        assertFalse("com.google.android.youtube.tvmusic" in selected)
        assertTrue(policy.trustedPackages(profiles, unit.copy(model = "Next Start Pro 4K TV Box")).isEmpty())
        assertTrue(policy.trustedPackages(profiles, unit.copy(fingerprint = "")).isEmpty())
        val tcl = profiles.single { it.id == "tcl-55q6cx1" }
        val tclFp = "TCL/G08_4K_GB/G08:12/STT2.221228.001/AS35:user/release-keys"
        val tclUnit = ManualPackageEvidence.Device("TCL", "Smart TV Pro", "actual-board",
            listOf(tclFp), tcl.primaryPackages, "G08", 31, "STT2.221228.001", "AS35", fingerprint = tclFp)
        assertEquals(17, policy.trustedPackages(profiles, tclUnit).size)
        assertFalse(policy.matches(tcl.copy(board = "realBoard42"), tclUnit))
        assertTrue(policy.trustedPackages(profiles, tclUnit.copy(incremental = "AS36")).isEmpty())
    }

    @Test fun reviewedPrimaryKeepIsScopedToObservedHardwareNotTheWholeBrand() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val expected = mapOf(
            "philips-50pus8517" to setOf("org.droidtv.eum", "org.droidtv.aurora"),
            "tcl-projectorc1" to setOf("com.sdmc.kt", "com.sdmc.service", "com.sdmc.btservice", "com.sdmc.remotecontrolservice", "fusion.android.tv.demo", "com.google.android.tungsten.setupwraith", "com.google.android.apps.tv.launcherx", "com.dangs.factorytest", "com.sdmc.sdmcfactory", "com.sdmc.keyburn", "mediatek.factorymenu.ui", "com.mediatek.tvinput", "com.mediatek.tv.service", "com.google.android.tv.inputplayer"),
            "kagis-4k-android-tv-yeongdeungpo" to setOf("com.google.android.leanbacklauncher.partnercustomizer", "com.mediatek.hotkey.dispatcher", "com.mediatek.tvinput", "com.mediatek.tv.service", "com.mediatek.wwtv.tvcenter", "com.cvte.overlay.liveTV", "com.cvte.overlay.TvSettings", "com.mediatek.network", "com.cvte.fac.menu", "com.cvte.tv.at", "com.cvte.caixun.factory.at", "com.at.factory.factorymanager", "com.mediatek.testpq"),
            "jvc-uk-4k-sadang" to setOf("fusion.android.tv.demo", "com.google.android.leanbacklauncher.partnercustomizer"),
            "telia-tv-sdmc-dv8919x" to setOf("com.google.android.tv.remote.service", "com.sdmc.GlobalKey", "com.sdmc.tms", "com.sdmc.tms.daemon"),
            "sony-kd-43x8200e" to setOf("com.sony.dtv.tvx", "com.sony.dtv.tvinput.external", "com.sony.dtv.tvinput.tuner", "com.sony.dtv.scrums.action", "com.google.android.tv.remote.service"),
            "jvc-4k-isdb-ktc-hongkong" to setOf("ktc.factorymenu.ui", "fusion.android.tv.demo", "com.mediatek.autopair",
                "com.mediatek.network", "com.mediatek.wwtv.mediaplayer", "com.google.android.tv.remote.service", "com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith"),
            "tcl-65x10" to setOf("com.tcl.tv", "com.tcl.tvinput", "com.tcl.tvpassthrough", "com.tcl.sourcemananger",
                "com.tcl.keycustomfunctionservice", "com.tcl.tcl_bt_rcu_service", "com.tcl.autopair", "com.google.android.tv.remote.service"),
            "tcl-75p635" to setOf("com.tcl.suspension"),
            "philips-32e1s5900" to setOf("com.estrongs.android.pop", "com.tpv.tvinput", "com.tpv.cecframework",
                "com.hisilicon.tv.service", "com.hisilicon.tv.menu", "com.hisilicon.rmservice"))
        for ((id, ids) in expected) {
            val p = profiles.single { it.id == id }
            assertEquals(id, ids, p.identityScopedKeepPackages)
            assertTrue(id, p.keepPackages.containsAll(ids))
            assertTrue(id, p.rebootCheckedPackages.intersect(ids).isEmpty())
            for (packageId in ids) assertTrue("$id / $packageId", index[packageId].orEmpty().any { it.id == id })
        }
        fun unit(p: CleanYourTvReferenceDatabase.ProfileReference, sdk: Int): ManualPackageEvidence.Device {
            val fw = p.primaryFirmwareIdentity
            return ManualPackageEvidence.Device(p.manufacturer.orEmpty(), p.model.orEmpty(), p.board.orEmpty(),
                listOfNotNull(fw?.fingerprint, fw?.buildId, fw?.incremental, p.firmware),
                p.primaryPackages + p.keepPackages, p.device.orEmpty(), sdk,
                fw?.buildId.orEmpty(), fw?.incremental.orEmpty(), p.manufacturer.orEmpty(),
                fw?.fingerprint.orEmpty(), p.primaryProductCode.orEmpty())
        }
        // Repeated same-device checks must match independent fresh evaluations
        // for every reviewed scoped warning (including a changed target identity).
        for ((profileId, ids) in expected) {
            val p = profiles.single { it.id == profileId }
            val sdk = (24..36).first { ExactCatalogueProfilePolicy.androidMatches(p.android, it) }
            val target = unit(p, sdk)
            val unrelatedDevice = target.copy(deviceCode = "OTHER_DEVICE", product = "OTHER_PRODUCT",
                fingerprint = "", buildId = "other", incremental = "other")
            val scan = ManualPackageEvidence.Scan(target)
            val unrelatedScan = ManualPackageEvidence.Scan(unrelatedDevice)
            for (packageId in ids + p.rebootCheckedPackages) {
                val rows = index[packageId].orEmpty()
                assertEquals("$profileId / $packageId", ManualPackageEvidence.assess(packageId, rows, target),
                    scan.assess(packageId, rows))
                val unrelatedAssessment = ManualPackageEvidence.assess(packageId, rows, unrelatedDevice)
                assertEquals(unrelatedAssessment, unrelatedScan.assess(packageId, rows))
                assertEquals(unrelatedAssessment, scan.assess(packageId, rows, unrelatedDevice))
            }
        }
        for ((profileId, packageId, sdk) in listOf(
                Triple("sony-kd-43x8200e", "com.sony.dtv.scrums.action", 28),
                Triple("jvc-4k-isdb-ktc-hongkong", "fusion.android.tv.demo", 30),
                Triple("tcl-65x10", "com.tcl.keycustomfunctionservice", 28),
                Triple("tcl-75p635", "com.tcl.suspension", 30),
                Triple("philips-32e1s5900", "com.estrongs.android.pop", 28))) {
            val p = profiles.single { it.id == profileId }
            val exactUnit = unit(p, sdk)
            val actual = ManualPackageEvidence.assess(packageId, index[packageId].orEmpty(), exactUnit)
            assertTrue(profileId, actual.conflict)
            // Confirm the reviewed row itself is identity-scoped, not a blanket
            // veto from this donor on an unrelated TV using the same package ID.
            val unrelatedDevice = exactUnit.copy(deviceCode = "OTHER_DEVICE", product = "OTHER_PRODUCT",
                fingerprint = "", buildId = "other", incremental = "other")
            assertFalse(profileId, ManualPackageEvidence.assess(packageId, listOf(p), unrelatedDevice).conflict)
        }
        // G07 report explicitly says the fingerprint carries AR20 while the
        // actual incremental property is AR07: only the recorded product/device
        // negative-evidence scope may bridge this discrepancy, never an auto grant.
        val g07 = profiles.single { it.id == "tcl-75p635" }
        val g07Unit = unit(g07, 30).copy(incremental = "AR07")
        assertTrue("The recorded G07 AR07 property and AR20 fingerprint must retain the Source key",
            ManualPackageEvidence.assess("com.tcl.suspension", listOf(g07), g07Unit).conflict)
        for (different in listOf(g07Unit.copy(product = "OTHER_PRODUCT"), g07Unit.copy(deviceCode = "OTHER"),
            g07Unit.copy(fingerprint = "other"), g07Unit.copy(sdk = 28), g07Unit.copy(incremental = "AR99"))) {
            assertFalse("The literal G07 negative exception cannot leak to unrelated identity $different",
                ManualPackageEvidence.assess("com.tcl.suspension", listOf(g07), different).conflict)
        }
        assertFalse("Unknown China-model file explorer is not universally protected by this report",
            ManualPackageEvidence.assess("com.estrongs.android.pop",
                listOf(profiles.single { it.id == "philips-32e1s5900" }), g07Unit).conflict)

        // Two primary reports explicitly disagree about the same retail-demo
        // package: JVC needs Input key functionality; KAGIS tested StoreMode.
        val jvc = profiles.single { it.id == "jvc-uk-4k-sadang" }
        val kagis = profiles.single { it.id == "kagis-4k-android-tv-yeongdeungpo" }
        val demo = "fusion.android.tv.demo"
        val jvcUnit = unit(jvc, 30)
        val kagisUnit = unit(kagis, 30)
        val blocked = ManualPackageEvidence.assess(demo, listOf(jvc, kagis), jvcUnit)
        assertTrue(blocked.conflict)
        assertEquals(jvc.id, blocked.keepProfile)
        assertFalse(blocked.eligible)
        val alternative = ManualPackageEvidence.assess(demo, listOf(jvc, kagis), kagisUnit)
        assertFalse("JVC-specific Input warning cannot veto unrelated KAGIS", alternative.conflict)
        assertTrue(alternative.eligible) // source-stage only; local checks still decide the switch

        val philips = profiles.single { it.id == "philips-50pus8517" }
        val philipsUnit = unit(philips, 30)
        val id = "org.droidtv.eum"
        assertTrue(ManualPackageEvidence.assess(id, listOf(philips), philipsUnit).conflict)
        val unrelated = philipsUnit.copy(deviceCode = "OTHER_DEVICE", product = "OTHER_PRODUCT",
            fingerprint = "", buildId = "other", incremental = "other")
        val unrelatedResult = ManualPackageEvidence.assess(id, listOf(philips), unrelated)
        assertFalse("Same maker alone is not the documented firmware", unrelatedResult.conflict)
        assertFalse(unrelatedResult.exactConflict)

        val telia = profiles.single { it.id == "telia-tv-sdmc-dv8919x" }
        val remote = "com.google.android.tv.remote.service"
        val teliaUnit = unit(telia, 34)
        assertTrue(ManualPackageEvidence.assess(remote, listOf(telia), teliaUnit).conflict)
        assertFalse(ManualPackageEvidence.assess(remote, listOf(telia), teliaUnit.copy(board = "wrong")).conflict)
        assertFalse(ManualPackageEvidence.assess(remote, listOf(telia), teliaUnit.copy(sdk = 30)).conflict)
        assertEquals(ManualPackageEvidence.assess(remote, listOf(telia), teliaUnit),
            ManualPackageEvidence.Scan(teliaUnit).assess(remote, listOf(telia)))
    }

    @Test fun december29CatalogueKeepsNewReportsReferenceOnlyAndRetainsReviewedScope() {
        var revision = ""
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext) { revision = it }
        if (revision != ReviewedCatalogueRefresh.CURRENT) return // old pinned comparison fixture
        val projector = profiles.single { it.id == "imc660-projector" }
        assertTrue(projector.keepPackages.containsAll(setOf("com.yccx.bootscreen", "com.yccx.automatic", "com.yccx.set_yccx")))
        assertTrue(projector.conditionalBatchPackages.containsAll(setOf("com.softwinner.update", "com.yccx.otaupdate", "com.bozee.usbdisplay")))
        assertFalse("com.softwinner.update" in projector.ownerListedPackages)
        val nobel = profiles.single { it.id == "nobel-plus-cvte-m7332" }
        assertTrue(nobel.keepPackages.contains("com.mediatek.tvinput"))
        assertTrue("com.google.android.feedback" in nobel.primaryPackages)
        val qilive = profiles.single { it.id == "qilive-fhd-android-tv-11" }
        assertEquals(setOf("tv.anoki.acr.controller"), qilive.primaryPackages)
        assertTrue(qilive.keepPackages.contains("com.google.android.tvlauncher"))
        for (p in listOf(projector, nobel, qilive)) assertFalse(p.id, p.exactOwnerProfile)
        val karbonn = profiles.single { it.id == "karbonn-swtv-20ae" }
        assertEquals("Android TV 10", karbonn.android)
        assertTrue(ExactCatalogueProfilePolicy.androidMatches(karbonn.android, 29))
        assertFalse(ExactCatalogueProfilePolicy.androidMatches(karbonn.android, 30))
        val toshiba = profiles.single { it.id == "toshiba-55m550" }
        assertTrue("com.google.android.tungsten.setupwraith" in toshiba.identityScopedKeepPackages)
        assertFalse("com.google.android.tungsten.setupwraith" in toshiba.rebootCheckedPackages)
        assertTrue("com.google.android.feedback" in toshiba.rebootCheckedPackages)
    }

    @Test fun reviewedOlderPrimaryReportsProvideOnlyTheirExactOrdinaryRebootRows() {
        var revision = ""
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext) { revision = it }
        assertTrue(ReviewedCatalogueRefresh.carriesForward(revision))
        val expected = mapOf(
            "tcl-es560" to setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.tv.bugreportsender", "com.tcl.esticker", "com.tcl.cyberui", "com.google.android.music"),
            "tcl-55c815" to setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.partnersetup", "com.tcl.messagebox", "com.google.android.videos", "com.google.android.play.games", "com.google.android.onetimeinitializer", "com.google.android.syncadapters.calendar", "com.hbo_android_tv", "com.hbo.hbonow"),
            "tcl-beyondtv2-android-11" to setOf("com.tcl.bi", "com.tcl.messagebox", "com.tcl.esticker", "com.google.android.feedback", "com.google.android.partnersetup"),
            "kagis-4k-android-tv-yeongdeungpo" to setOf("tv.anoki.acr.controller", "com.google.android.feedback", "com.google.android.partnersetup", "android.autoinstalls.config.caixun", "com.google.android.syncadapters.calendar", "com.android.printspooler", "com.google.android.play.games", "com.google.android.videos", "com.cvte.tv.cvte_help", "com.google.android.onetimeinitializer"),
            "sony-kd-43x8200e" to setOf("tv.samba.ssm", "com.sony.dtv.sonyselect", "com.sony.dtv.discovery", "com.sony.dtv.bivlinfo",
                "android.autoinstalls.config.sony.bravia", "com.sony.dtv.sonybugreportsys", "com.google.android.tv.bugreportsender",
                "com.google.android.feedback", "com.sony.dtv.customersupport", "com.sony.dtv.smarthelp", "com.sony.dtv.imanual",
                "com.google.android.youtube.tvmusic", "com.google.android.videos", "com.google.android.play.games"),
            "jvc-4k-isdb-ktc-hongkong" to setOf("com.google.android.play.games", "com.google.android.videos"),
            "tcl-65x10" to setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.tv.bugreportsender",
                "com.google.android.partnersetup", "com.google.android.onetimeinitializer", "android.autoinstalls.config.tcl.device",
                "com.tcl.messagebox", "com.tcl.esticker", "com.google.android.videos", "com.google.android.play.games",
                "com.google.android.music", "com.android.printspooler", "com.google.android.syncadapters.calendar"))
        for ((id, ids) in expected) {
            val p = profiles.single { it.id == id }
            assertEquals(id, ids, p.rebootCheckedPackages)
            assertFalse(id, p.exactOwnerProfile)
            assertTrue(id, p.primaryFirmwareIdentity?.fingerprint?.isNotBlank() == true)
        }
        for ((profileId, packageId, sdk) in listOf(
                Triple("sony-kd-43x8200e", "com.sony.dtv.discovery", 28),
                Triple("jvc-4k-isdb-ktc-hongkong", "com.google.android.videos", 30),
                Triple("tcl-65x10", "com.tcl.bi", 28))) {
            val report = profiles.single { it.id == profileId }
            val fw = requireNotNull(report.primaryFirmwareIdentity)
            val fingerprint = requireNotNull(fw.fingerprint)
            val unit = ManualPackageEvidence.Device("ODM alias", "Unknown retail model", report.board.orEmpty(),
                listOf(fingerprint, fw.buildId, fw.incremental), setOf(packageId), requireNotNull(report.device), sdk,
                fw.buildId, fw.incremental, "ODM alias", fingerprint, requireNotNull(report.primaryProductCode))
            fun assess(d: ManualPackageEvidence.Device = unit, row: CleanYourTvReferenceDatabase.ProfileReference = report) =
                ManualPackageEvidence.assess(packageId, listOf(row), d)
            val assessment = assess()
            assertTrue(profileId + ": " + assessment, assessment.eligible && assessment.strictManual)
            assertEquals(DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, assessment.observations.single().basis)
            assertTrue(assessment.capabilityFirmwares.isEmpty())
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(report), unit).isEmpty())
            assertFalse(assess(row = report.copy(rebootCheckedPackages = emptySet())).eligible)
            for (wrong in listOf(unit.copy(product = "OTHER_PRODUCT_999"), unit.copy(deviceCode = "other"),
                unit.copy(sdk = if (sdk == 28) 30 else 28), unit.copy(incremental = "other")))
                assertFalse(profileId, assess(wrong).eligible)
        }
        // Actual recorded product codes let sparse RFTV inventory fixtures bridge
        // a different marketing/OEM label, but only after explicit reboot evidence.
        for (profileId in listOf("tcl-55c815", "tcl-beyondtv2-android-11", "kagis-4k-android-tv-yeongdeungpo")) {
            val report = profiles.single { it.id == profileId }
            val fw = requireNotNull(report.primaryFirmwareIdentity)
            val fp = requireNotNull(fw.fingerprint)
            val id = "com.google.android.feedback"
            val unit = ManualPackageEvidence.Device("ODM alias", "Unknown retail model", report.board.orEmpty(),
                listOf(fp, fw.buildId, fw.incremental), setOf(id), requireNotNull(report.device), 30,
                fw.buildId, fw.incremental, "ODM alias", fp, requireNotNull(report.primaryProductCode))
            fun assess(d: ManualPackageEvidence.Device = unit, row: CleanYourTvReferenceDatabase.ProfileReference = report) =
                ManualPackageEvidence.assess(id, listOf(row), d)
            val e = assess()
            assertTrue(profileId + ": " + e, e.eligible && e.strictManual)
            assertEquals(profileId, DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, e.observations.single().basis)
            assertTrue(profileId, e.capabilityFirmwares.isEmpty())
            assertFalse(profileId, assess(row = report.copy(rebootCheckedPackages = emptySet())).eligible)
            assertTrue(profileId, ExactCatalogueProfilePolicy.trustedPackages(listOf(report), unit).isEmpty())
            for (wrong in listOf(unit.copy(product = "OTHER_PRODUCT_999"), unit.copy(deviceCode = "other"),
                unit.copy(sdk = 28), unit.copy(incremental = "other"))) assertFalse(profileId, assess(wrong).eligible)
        }
    }

    @Test fun reviewedPrimaryPrerequisitesAndRebootDriftStayFootprintOnly() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val expected = mapOf(
            "philips-65oled807" to setOf("org.droidtv.candeebug", "org.droidtv.gel", "org.droidtv.nettvrecommender",
                "org.droidtv.recommendation", "com.google.android.tungsten.setupwraith", "com.google.android.tvrecommendations"),
            "tcl-65x10" to setOf("com.tcl.partnercustomizer", "com.tcl.tvweishi", "com.tcl.appmarket2",
                "com.google.android.backdrop", "com.google.android.tvlauncher"),
            "tcl-75p635" to setOf("com.google.android.tungsten.setupwraith"),
            "philips-32e1s5900" to setOf("tv.fun.tvupgrade", "com.tpv.xmic.ota", "com.bestv.ott"))
        for ((profileId, conditional) in expected) {
            val p = profiles.single { it.id == profileId }
            val drift = if (profileId == "tcl-75p635") setOf("com.tcl.notereminder") else emptySet()
            val withheld = conditional + drift
            assertTrue(profileId, p.primaryPackages.containsAll(withheld))
            assertTrue(profileId, p.conditionalBatchPackages.containsAll(conditional))
            assertTrue(profileId, p.conditionalBatchPackages.intersect(drift).isEmpty())
            assertTrue(profileId, p.rebootCheckedPackages.intersect(withheld).isEmpty())
            assertTrue(profileId, p.ownerListedPackages.intersect(withheld).isEmpty())
            assertTrue(profileId, p.ownerTestedPackages.intersect(withheld).isEmpty())
            val f = requireNotNull(p.primaryFirmwareIdentity)
            val fp = requireNotNull(f.fingerprint)
            val sdk = (24..36).first { ExactCatalogueProfilePolicy.androidMatches(p.android, it) }
            val d = ManualPackageEvidence.Device(p.primaryProductIdentity?.manufacturer ?: p.manufacturer.orEmpty(),
                p.primaryProductIdentity?.model ?: p.primaryAndroidModel ?: p.model.orEmpty(), p.board.orEmpty(),
                listOf(fp, f.buildId, f.incremental), p.primaryPackages, p.device.orEmpty(), sdk,
                f.buildId, f.incremental, p.manufacturer.orEmpty(), fp, p.primaryProductCode.orEmpty())
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(p), d).intersect(withheld).isEmpty())
            for (id in withheld) {
                assertTrue("$profileId / $id still in the reference footprint", index[id].orEmpty().any { it.id == profileId })
                assertFalse("$profileId / $id cannot grant a standalone positive from this source",
                    ManualPackageEvidence.assess(id, listOf(p), d).eligible)
            }
        }
        // An ordinary row outside a prerequisite block retains the observed list evidence.
        val philips = profiles.single { it.id == "philips-65oled807" }
        assertTrue("com.google.android.feedback" in philips.ownerListedPackages)
        assertFalse("com.google.android.feedback" in philips.conditionalBatchPackages)
    }

    @Test fun recordedG08ModelRecoversSparseReviewWithoutAutomaticOrRegionalAuthority() {
        val context = instrumentation.targetContext
        val profiles = CleanYourTvReferenceDatabase.load(context)
        val ids = setOf("com.google.android.feedback", "com.tcl.logkit", "com.tcl.esticker", "com.tcl.repairguide")
        val sources = listOf("tcl-g08-au-android12", "tcl-g08-eu-android12", "tcl-g08-au-android14")
        for (source in sources) {
            val p = profiles.single { it.id == source }
            val fw = requireNotNull(p.primaryFirmwareIdentity)
            val fp = requireNotNull(fw.fingerprint)
            val sdk = if (source.endsWith("14")) 34 else 31
            assertEquals("Smart TV Pro", p.reviewedAndroidModel)
            assertEquals(ids, p.reviewedModelPackages)
            assertTrue(source, ids.all { it in p.rebootCheckedPackages })
            assertFalse(p.exactOwnerProfile)
            assertNull(p.primaryAndroidModel)
            assertFalse(p.reviewedModelPackages.any { it in setOf("com.tcl.guard", "com.google.android.tungsten.setupwraith",
                "com.tcl.channelplus", "com.mediatek.backgrounddetection", "com.google.android.apps.tv.launcherx") })
            for (id in ids) {
                val actual = ManualPackageEvidence.Device("TCL", "Smart TV Pro", "",
                    listOf(fp), setOf(id), "G08", sdk, fw.buildId, fw.incremental, "TCL", fp, "G08_4K_GB")
                val e = ManualPackageEvidence.assess(id, listOf(p), actual)
                assertTrue("$source / $id", e.eligible && e.strictManual)
                assertTrue(e.capabilityFirmwares.isEmpty())
                assertEquals(DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, e.observations.single().basis)
                assertTrue(ExactCatalogueProfilePolicy.trustedPackages(profiles, actual).isEmpty())
                assertEquals(e, ManualPackageEvidence.Scan(actual).assess(id, listOf(p)))
                for (other in listOf(actual.copy(model = "Other"), actual.copy(product = "G08_4K_US"),
                    actual.copy(fingerprint = "", firmware = emptyList()), actual.copy(incremental = "different"))) {
                    assertFalse(ManualPackageEvidence.assess(id, listOf(p), other).eligible)
                }
            }
        }
        // Real owner snapshots differ by region despite the identical AS34 fingerprint.
        // Neither the two-region overlap nor the new reviewed model can certify an automatic set.
        val a = profiles.single { it.id == sources[0] }
        val b = profiles.single { it.id == sources[1] }
        assertEquals(a.primaryFirmwareIdentity, b.primaryFirmwareIdentity)
        val f = requireNotNull(a.primaryFirmwareIdentity)
        val fp = requireNotNull(f.fingerprint)
        val id = "com.google.android.feedback"
        val actual = ManualPackageEvidence.Device("TCL", "Smart TV Pro", "", listOf(fp),
            setOf(id), "G08", 31, f.buildId, f.incremental, "TCL", fp, "G08_4K_GB")
        val both = ManualPackageEvidence.assess(id, listOf(a, b), actual)
        assertTrue(both.eligible && both.strictManual && both.capabilityFirmwares.isEmpty())
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(a, b), actual).isEmpty())
    }

    @Test fun knownLongDeviceCodesAlreadyMatchWithoutImportedModelAuthority() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val cases = listOf(
            Triple("tcl-es560", "UnionTV", 28),
            Triple("tcl-55c815", "BeyondTV2", 30),
            Triple("tcl-65x10", "BeyondTV2", 28),
            Triple("tcl-beyondtv2-android-11", "BeyondTV2", 30),
            Triple("toshiba-55m550", "Toshiba TV with MIC", 30))
        val id = "com.google.android.feedback"
        // These longer device codes already match ordinary identity. Do not
        // change the priority or treat observed model strings as automatic proof.
        for ((source, model, sdk) in cases) {
            val p = profiles.single { it.id == source }
            val fw = requireNotNull(p.primaryFirmwareIdentity)
            val fp = requireNotNull(fw.fingerprint)
            assertNull(source, p.primaryAndroidModel)
            assertNull(source, p.reviewedAndroidModel)
            assertFalse(source, p.exactOwnerProfile)
            assertTrue(source, id in p.rebootCheckedPackages)
            val actual = ManualPackageEvidence.Device(p.manufacturer.orEmpty(), model, p.board.orEmpty(),
                listOf(fp), setOf(id), p.device.orEmpty(), sdk, fw.buildId, fw.incremental,
                p.manufacturer.orEmpty(), fp, p.primaryProductCode.orEmpty())
            val evidence = ManualPackageEvidence.assess(id, listOf(p), actual)
            assertTrue("$source / $id: $evidence", evidence.eligible)
            assertEquals(source, DecisionTrace.MatchBasis.IDENTITY, evidence.observations.single().basis)
            assertEquals(source, evidence, ManualPackageEvidence.Scan(actual).assess(id, listOf(p)))
            assertTrue(source, ExactCatalogueProfilePolicy.trustedPackages(listOf(p), actual).isEmpty())
        }
        // A newly extracted model is not a review and cannot create its own permission.
        for (source in listOf("hisense-40a4h", "chiq-u43qm8v", "thomson-43rt1055", "wanbo-vali-1-pro", "xgimi-z9x-china")) {
            val p = profiles.single { it.id == source }
            assertNull(source, p.reviewedAndroidModel)
            assertTrue(source, p.reviewedModelPackages.isEmpty())
        }
    }

    @Test fun commonFeatureEvidenceRequiresIndependentSameAndroidFirmwareReports() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val id = OptionalPlatformFeaturePolicy.PRINT
        val reviewedToshiba = profiles.single { it.id == "toshiba-55m550" }
        assertEquals("Toshiba/songshan_emT_FFM/songshan:11/RTT2.220118.001/01.03.05.04:user/release-keys",
            reviewedToshiba.primaryFirmwareIdentity?.fingerprint)
        assertTrue(id in reviewedToshiba.rebootCheckedPackages)
        assertFalse(reviewedToshiba.exactOwnerProfile)
        // The new pinned Toshiba primary owner report was reviewed after two
        // months and reboot. It corroborates ordinary printing only, never
        // an exact automatic profile or a dependency exception.
        for ((sdk, expected) in listOf(28 to setOf("sony-kd-55xf8096", "tcl-43s434"),
            30 to setOf("kagis-4k-android-tv-yeongdeungpo", "kivi-43u740nb", "nokia-r4", "toshiba-55m550"))) {
            val sources = OptionalPlatformFeaturePolicy.independentReports(id, profiles, sdk)
            assertEquals(expected, sources.map { it.id }.toSet())
            val unit = ManualPackageEvidence.Device("Unknown maker", "Other model", "unknown",
                listOf("other.9027"), setOf(id), "other", sdk)
            val e = ManualPackageEvidence.assess(id, profiles, unit)
            assertTrue(e.eligible && e.platformFeature)
            assertTrue(e.capabilityFirmwares.isEmpty()) // never corroborate ordinary system dependencies
            assertEquals(expected, e.observations.map { it.profileId }.toSet())
            assertTrue(e.observations.all { it.rebootChecked })
            assertTrue(OptionalPlatformFeaturePolicy.independentReports(id, listOf(sources.first(),
                sources.first().copy(id = "duplicate", manufacturer = "Other")), sdk).isEmpty())
            assertTrue(OptionalPlatformFeaturePolicy.independentReports(id, sources.map {
                it.copy(primaryFirmwareIdentity = null) }, sdk).isEmpty())
            assertTrue(OptionalPlatformFeaturePolicy.independentReports(id, sources + sources.first().copy(
                keepPackages = setOf(id)), sdk).isEmpty())
        }
        assertTrue(OptionalPlatformFeaturePolicy.independentReports("com.android.contacts", profiles, 28).isEmpty())
        assertTrue(OptionalPlatformFeaturePolicy.independentReports(id, profiles, 35).isEmpty())
    }

    @Test fun importedPrimaryDeviceCodeRestoresManualEvidenceWithoutGuessingAnotherUnit() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        fun profile(id: String) = profiles.single { it.id == id }
        val grundig = profile("grundig-50vlx22ldlbv")
        val id = "com.google.android.feedback"
        assertEquals("sinchon", grundig.device)
        assertEquals("SW4H", profile("tornado-65ua1400e").device)
        assertNull(profile("hikeen-smart-rtd285o").device)
        assertNull(profile("tcl-50dp660").device) // tcl_eu was documented only on the second unit.
        val unit = ManualPackageEvidence.Device("Grundig", "Different retail model", "unknown-board",
            listOf("other.9027"), setOf(id), "sinchon", 30)
        val source = listOf(grundig)
        assertTrue(ManualPackageEvidence.assess(id, source, unit).eligible)
        assertFalse(ManualPackageEvidence.assess(id, source, unit.copy(deviceCode = "other")).eligible)
        assertFalse(ManualPackageEvidence.assess(id, source, unit.copy(manufacturer = "Other")).eligible)
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(source, unit).isEmpty())
    }

    @Test fun primaryProductAndConditionalListProvenanceSurviveRealCatalogueLoad() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val philips = profiles.single { it.id == "philips-55oled820" }
        val product = requireNotNull(philips.primaryProductIdentity)
        assertEquals("TPV", product.manufacturer)
        assertEquals("Philips_Google_TV_TA5", product.model)
        assertEquals("PH1M_WW_9972", product.device)
        val id = "tv.samba.ssm"
        assertTrue(id in philips.ownerListedPackages)
        assertTrue(id in philips.rebootCheckedPackages)
        val actual = ManualPackageEvidence.Device(product.manufacturer, product.model, "another-board",
            listOf("UKN2.241117.001/3000518"), philips.primaryPackages, product.device, 34)
        assertTrue(ManualPackageEvidence.assess(id, listOf(philips), actual).eligible)
        assertFalse(ExactCatalogueProfilePolicy.matches(philips, actual))
        val sony = profiles.single { it.id == "sony-bravia-4k-ur3" }
        val conditional = "com.sony.dtv.videoframeserver"
        assertTrue(sony.packages.any { it.packageName == conditional })
        assertFalse(conditional in sony.primaryPackages)
        assertFalse(conditional in sony.ownerListedPackages)
        assertFalse(conditional in sony.rebootCheckedPackages)
    }

    @Test fun explicitlySeparatedXiaomiFirmwareDoesNotCorruptPrimaryOrDonorIdentity() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        fun profile(id: String) = profiles.single { it.id == id }
        val p = profile("xiaomi-mitv-ayfr0")
        val ids = setOf("com.mitv.tvhome.atv", "com.mitv.tvhome.mitvplus")
        val fp = "Xiaomi/soul/soul:14/UKG3.250107.001/V816.0.26.6.10.UZFAATK:user/release-keys"
        val unit = ManualPackageEvidence.Device("Xiaomi", "MiTV-AYFR0", "", listOf(fp),
            p.primaryPackages, "soul", 34, "UKG3.250107.001", "V816.0.26.6.10.UZFAATK", fingerprint = fp)
        assertEquals("Android TV 14", p.android)
        assertEquals("UKG3.250107.001/V816.0.26.6.10.UZFAATK", p.firmware)
        assertNotNull(p.primaryProjection)
        assertTrue(p.primaryPackages.containsAll(ids))
        assertTrue(p.ownerListedPackages.intersect(ids).isEmpty()) // unknown / other firmware
        val exact = p.forDevice(unit)
        assertTrue(exact.ownerListedPackages.containsAll(ids))
        assertTrue(exact.rebootCheckedPackages.intersect(ids).isEmpty()) // no invented reboot evidence
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(p), unit).intersect(ids).isEmpty())
        ids.forEach { id -> assertTrue(ManualPackageEvidence.assess(id, listOf(p), unit).eligible) }
        for (other in listOf(unit.copy(sdk = 30), unit.copy(fingerprint = ""), unit.copy(deviceCode = "other"),
            unit.copy(incremental = "other"), unit.copy(model = "Other"), unit.copy(manufacturer = "Other"))) {
            assertTrue(p.forDevice(other).ownerListedPackages.intersect(ids).isEmpty())
            assertTrue(ids.none { ManualPackageEvidence.assess(it, listOf(p), other).eligible })
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(p), other).intersect(ids).isEmpty())
        }
        assertEquals("m7632", profile("benq-e55-750").board)
        assertEquals("mac6p", profile("rca-rc50a21s-4ksm").board)
        assertNull(profile("kagis-4k-android-tv-yeongdeungpo").board)
        assertNull(profile("tcl-55q6cx1").board)
        assertTrue("tvinput.hardwaremanager" in profile("sony-bravia-4k-ur3").keepPackages)
        assertTrue(profile("tcl-g09-google-tv").keepPackages.containsAll(setOf("com.tcl.autopair", "com.tcl.tvinput")))
        assertNull(profile("sony-bravia-4k-ur3").primaryProjection)
        assertNull(profile("tcl-g09-google-tv").primaryProjection)
    }

    @Test fun independentlyRecordedVariantEvidenceIsScopedAndManualOnly() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val reports = profiles.flatMap { p -> p.variantManualReports.map { p to it } }
        assertEquals(setOf("hikeen-smart-rtd285o--jvc-lt-58n785", "tcl-g09-google-tv--50p7k", "xiaomi-mitv-ayfr0--android11",
            "reviewed-xiaomi-mssp2-android9-6305--owner-readback", "reviewed-xiaomi-mssp2-android9-5514--owner-readback"),
            reports.map { it.second.id }.toSet())
        assertEquals(50, reports.sumOf { it.second.positive.size })
        for ((parent, variant) in reports) {
            val (build, incremental) = when (variant.id) {
                "hikeen-smart-rtd285o--jvc-lt-58n785" -> "PTT1.190222.001" to "eng.qdl.20210130.121213"
                "tcl-g09-google-tv--50p7k" -> "STT2.230203.001" to "AS23"
                "reviewed-xiaomi-mssp2-android9-6305--owner-readback" -> "PI" to "6305"
                "reviewed-xiaomi-mssp2-android9-5514--owner-readback" -> "PI" to "5514"
                else -> "RTT0.211222.001" to "1546"
            }
            val unit = ManualPackageEvidence.Device(variant.manufacturer, variant.model, "", listOf(variant.combinedFirmware),
                variant.positive, variant.device, variant.sdk, build, incremental)
            assertTrue(variant.matches(unit))
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(parent), unit).isEmpty())
            for (id in variant.positive) {
                val evidence = ManualPackageEvidence.assess(id, listOf(parent), unit)
                // A related source KEEP may still deny a positive observation.
                if (!evidence.conflict) {
                    assertTrue("${variant.id} $id", evidence.eligible && evidence.variantEvidence && evidence.strictManual)
                    assertTrue(evidence.capabilityFirmwares.isEmpty())
                    assertTrue(evidence.observations.all { it.rebootChecked && it.profileId == variant.id })
                }
                for (other in listOf(unit.copy(manufacturer = "Other"), unit.copy(model = "Other"), unit.copy(deviceCode = "other"),
                    unit.copy(sdk = 35), unit.copy(buildId = "other"), unit.copy(incremental = "other"), unit.copy(installedPackages = emptySet())))
                    assertFalse(ManualPackageEvidence.assess(id, listOf(parent), other).variantEvidence)
            }
        }
        val xiaomi = reports.single { it.second.id == "xiaomi-mitv-ayfr0--android11" }
        val bad = setOf("com.mitv.tvhome.atv", "com.mitv.tvhome.mitvplus")
        assertTrue(xiaomi.second.negative.containsAll(bad))
        assertTrue(xiaomi.second.positive.intersect(bad).isEmpty())
        val unit = ManualPackageEvidence.Device("Xiaomi", "MiTV-AYFR0", "", listOf("RTT0.211222.001.1546"),
            xiaomi.first.primaryPackages + xiaomi.second.positive, "soul", 30, "RTT0.211222.001", "1546")
        bad.forEach {
            val evidence = ManualPackageEvidence.assess(it, profiles, unit)
            assertTrue(evidence.variantRejected && evidence.conflict && !evidence.eligible && evidence.exactConflict)
        }
    }

    @Test fun reviewedMssp2SecondaryReadbacksStayExactVariantOnly() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val ordinary = setOf("com.miui.tv.analytics", "com.xiaomi.statistic",
            "com.google.android.feedback", "com.google.android.tv.bugreportsender")
        for (build in listOf("6305", "5514")) {
            val p = profiles.single { it.id == "reviewed-xiaomi-mssp2-android9-$build" }
            val variant = p.variantManualReports.single()
            assertEquals(ordinary, variant.positive)
            assertTrue(p.primaryPackages.isEmpty() && p.rebootCheckedPackages.isEmpty() && p.ownerListedPackages.isEmpty())
            assertFalse(p.exactOwnerProfile)
            assertNull(variant.fingerprint) // source does not report it
            val unit = ManualPackageEvidence.Device("Xiaomi", "MiTV-MSSP2", "",
                listOf("PI.$build release-keys"), ordinary, "volver", 28, "PI", build)
            assertTrue(ExactCatalogueProfilePolicy.trustedPackages(listOf(p), unit).isEmpty())
            for (id in ordinary) {
                val isolated = ManualPackageEvidence.assess(id, listOf(p), unit)
                assertTrue("$build $id: $isolated", isolated.eligible && isolated.variantEvidence && isolated.strictManual)
                assertTrue(isolated.capabilityFirmwares.isEmpty())
                val candidates = index[id].orEmpty()
                assertTrue(candidates.any { it.id == p.id })
                val before = ManualPackageEvidence.assess(id, candidates.filterNot { it.id.startsWith("reviewed-xiaomi-mssp2-") }, unit)
                val after = ManualPackageEvidence.assess(id, candidates, unit)
                assertEquals("$build $id: pre-existing conflict", before.conflict, after.conflict)
                if (after.variantEvidence) assertTrue(after.strictManual && after.capabilityFirmwares.isEmpty())
                for (other in listOf(unit.copy(model = "MiTV-MSSP3"), unit.copy(deviceCode = "machuca"),
                    unit.copy(sdk = 30), unit.copy(incremental = "4621"), unit.copy(buildId = ""),
                    unit.copy(installedPackages = emptySet()))) {
                    assertFalse(ManualPackageEvidence.assess(id, listOf(p), other).eligible)
                }
            }
            for (id in setOf("com.google.android.tvlauncher", "com.xiaomi.mitv.tvmanager",
                "com.mitv.tvhome.atv", "com.xiaomi.mitv.updateservice", "com.xiaomi.mitv.mediaexplorer",
                "com.google.android.backdrop")) {
                assertFalse(id, ManualPackageEvidence.assess(id, listOf(p), unit.copy(installedPackages = ordinary + id)).eligible)
            }
        }
    }

    @Test fun reviewedVariantStillRequiresLocalChecksAndIndividualConsent() {
        val context = instrumentation.targetContext
        val id = "com.google.android.feedback"
        val unit = ManualPackageEvidence.Device("Xiaomi", "MiTV-AYFR0", "", listOf("RTT0.211222.001.1546"),
            setOf(id), "soul", 30, "RTT0.211222.001", "1546")
        var connected = true
        val shell = object : ITvManagerShellService.Stub() {
            override fun getUid() = 2000
            override fun destroy() = Unit
            override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String = error("Read-only fixture")
        }
        val controller = TvManagerPackageController(context, { if (connected) shell else null }, { 2000 },
            { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
        val app = ApplicationInfo().apply { packageName = id; uid = 12888; enabled = true }
        val signer = context.packageManager.getPackageInfo(context.packageName,
            if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        val info = PackageInfo().apply { packageName = id; applicationInfo = app; firstInstallTime = signer.firstInstallTime
            if (android.os.Build.VERSION.SDK_INT >= 28) signingInfo = signer.signingInfo else signatures = signer.signatures }
        val roles = TvManagerPackageController.ProtectionSnapshot(emptySet(), true, emptySet())
        fun preview(mode: PackageOperationPolicy.Mode = PackageOperationPolicy.Mode.MANUAL, owners: Array<String> = arrayOf(id),
                    snapshot: TvManagerPackageController.ProtectionSnapshot = roles) =
            requireNotNull(controller.previewFromMetadata(app, info, 0, mode, false, unit,
                null, false, snapshot, { listOf(info) }) { info to owners })
        val manual = preview()
        assertTrue(manual.evidence.variantEvidence)
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, manual.trafficLight)
        assertTrue(manual.decision.allowed && manual.requiresIndividualWarning)
        assertTrue(TraceCode.STRICT_CLEAR in manual.trace.codes)
        assertFalse(preview(PackageOperationPolicy.Mode.AUTOMATIC).decision.allowed)
        assertFalse(preview(owners = arrayOf(id, "other.owner")).decision.allowed)
        assertFalse(preview(snapshot = roles.copy(dynamicProtectedPackages = setOf(id))).decision.allowed)
        connected = false
        assertFalse(preview().decision.allowed)
    }

    @Test fun conflictingRealTarzanDonorCanNeverGrantQuickSettingsRemoval() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val candidates = profiles.filter { it.id in setOf("xiaomi-tv-a43-2025", "redmi-mitv-mooq3",
            "xiaomi-mitv-mooq2", "reviewed-xiaomi-mooq1-android11-9021", "reviewed-xiaomi-mooq1-android11-8277") }
        val id = "com.xiaomi.tvqs.overseas"
        val donor = candidates.single { it.id == "xiaomi-tv-a43-2025" }
        val redmi = candidates.single { it.id == "redmi-mitv-mooq3" }
        val reviewed = candidates.single { it.id == "reviewed-xiaomi-mooq1-android11-9021" }
        assertTrue(id in donor.ownerListedPackages)
        assertTrue(id in redmi.keepPackages)
        assertTrue(id in reviewed.keepPackages)
        assertFalse("An owner's choice is not a hard role conflict", "com.google.android.katniss" in redmi.keepPackages)
        val installed = candidates.flatMap { it.primaryPackages }.toSet() + id
        // Modeled from the recorded device identity, not a fresh live device scan.
        val unit = ManualPackageEvidence.Device("Xiaomi", "MiTV-MOOQ1", "tarzan",
            listOf("RTM4.220307.164.9406"), installed, "tarzan", 30,
            "RTM4.220307.164", "9406")
        val positiveOnly = ManualPackageEvidence.assess(id, listOf(donor), unit)
        assertTrue("Actual A43 source is a compatible positive observation", positiveOnly.eligible)
        val indexed = TvManagerReferenceIndex.profilesByPackage(candidates)
        val conflict = ManualPackageEvidence.assess(id, indexed[id].orEmpty(), unit)
        assertFalse(conflict.eligible)
        assertTrue(conflict.conflict)
        assertNotNull(conflict.keepProfile)
        assertTrue(conflict.observations.any { it.profileId == donor.id })
        assertTrue(ManualPackageEvidence.assess("com.miui.tv.analytics", indexed["com.miui.tv.analytics"].orEmpty(), unit).eligible)
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(candidates, unit).isEmpty())
    }

    @Test fun realCatalogueHasFirmwareSpecificTarzanEvidence() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val reviewed = profiles.filter { it.id.startsWith("reviewed-xiaomi-mooq1-android11-") }
        assertEquals(2, reviewed.size)
        val installed = reviewed.flatMap { it.primaryPackages }.toSet() +
            (1..100).map { "org.example.app$it" }
        val device = ManualPackageEvidence.Device("Xiaomi", "MiTV-MOOQ1", "tarzan",
            listOf("RTM4.220307.164.9406"), installed, "tarzan")
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val assessed = installed.map { id -> id to ManualPackageEvidence.assess(id, index[id].orEmpty(), device) }
        val positive = assessed.filter { it.second.eligible }
        assertTrue(positive.toString(), positive.any { it.first == "com.miui.tv.analytics" })
        assertTrue(positive.toString(), positive.any { it.first == "com.xiaomi.statistic" })
        assertTrue(positive.toString(), positive.size >= 8)
        assertFalse(positive.any { it.first.startsWith("org.example.app") })
        val app = android.content.pm.ApplicationInfo().apply {
            packageName = "com.miui.tv.analytics"
            uid = 12001
            enabled = true
        }
        val info = android.content.pm.PackageInfo().also { it.packageName = app.packageName; it.applicationInfo = app }
        val controller = TvManagerPackageController(instrumentation.targetContext, { null }, { -1 },
            { PackageOperationPolicy.AccessMode.NONE })
        val preview = requireNotNull(controller.previewFromMetadata(app, info, 0,
            PackageOperationPolicy.Mode.MANUAL, false, device, null, false,
            TvManagerPackageController.ProtectionSnapshot(emptySet(), true, emptySet())) {
            info to arrayOf(app.packageName)
        })
        assertEquals(PackageTrafficLightPolicy.Status.YELLOW, preview.trafficLight)
        assertFalse(preview.decision.allowed)
        assertTrue(preview.trace.codes.containsAll(listOf(TraceCode.DONOR_ELIGIBLE, TraceCode.NO_EXACT_CANDIDATE,
            TraceCode.IDENTITY_UNVERIFIED, TraceCode.DEPENDENCY_UNKNOWN, TraceCode.ADB_UNAVAILABLE)))
        assertTrue(preview.trace.donors.any { it.profile.startsWith("reviewed-xiaomi-") })
    }


    @Test fun manualBatchRejectsUnconfirmedDuplicateUnknownAndProtectedSelections() {
        val service = object : ITvManagerShellService.Stub() {
            override fun getUid() = 2000
            override fun destroy() = Unit
            override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String =
                error("Rejected batch must never send a command")
        }
        val controller = TvManagerPackageController(instrumentation.targetContext, { service }, { 2000 },
            { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
        assertFalse(controller.disableManualBatch(false, listOf("android")).success)
        assertFalse(controller.disableManualBatch(true, emptyList()).success)
        assertFalse(controller.disableManualBatch(true, listOf("android", "android")).success)
        assertFalse(controller.disableManualBatch(true, listOf("android")).success)
        assertFalse(controller.disableManualBatch(true, listOf("com.rftv.invalid.nonexistent")).success)
        assertFalse(controller.disableManualBatch(true, listOf(instrumentation.targetContext.packageName)).success)
    }

    @Test fun observedStateSurvivesCancellationFailureAndBlockedAttempts() {
        val candidate = PackageOperationPolicy.Candidate("org.example.survey", false, false, false,
            false, PackageOperationPolicy.Confidence.MEDIUM, true, false, true, true, true)
        val access = PackageOperationPolicy.Access(PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL, true, false, true)
        val manual = PackageOperationPolicy.canDisable(candidate, access, PackageOperationPolicy.Mode.MANUAL)
        assertTrue(manual.allowed)
        assertFalse(PackageOperationPolicy.canDisable(candidate, access).allowed)
        instrumentation.runOnMainSync {
            val control = Switch(instrumentation.targetContext)
            var requests = 0
            control.bindPackageRequest(true, manual.allowed) { requests++ }
            control.performClick()
            assertTrue(control.isChecked)
            assertFalse(control.isEnabled)
            control.isEnabled = true // cancellation
            control.performClick()
            assertEquals(2, requests)
            assertTrue(control.isChecked)
            control.bindPackageRequest(true, false) { fail("Blocked request") } // failed read-back
            assertTrue(control.isChecked)
            assertFalse(control.isEnabled)
        }
    }

    /**
     * A read-only audit of classifier coverage for the two reported parent-TV
     * identities. The inventory is an intentionally optimistic union of related
     * public profiles, not an installed-package dump or a physical safety claim.
     * Synthetic empty manifests/valid test identity isolate catalogue and static
     * protection from real OEM dependencies. No shell command may be sent.
     */
    @Test fun parentTvCatalogueCoverageAudit() {
        val ctx = instrumentation.targetContext
        val all = CleanYourTvReferenceDatabase.load(ctx)
        val index = TvManagerReferenceIndex.profilesByPackage(all)
        val shell = object : ITvManagerShellService.Stub() {
            override fun getUid() = 2000
            override fun destroy() = Unit
            override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String =
                error("Read-only audit must never mutate packages")
        }
        val controller = TvManagerPackageController(ctx, { shell }, { 2000 }, { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
        val signed = ctx.packageManager.getPackageInfo(ctx.packageName,
            if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        val scenarios = listOf(
            Triple("TCL-AR04",
                ManualPackageEvidence.Device("TCL", "Smart TV Pro", "rtd288o",
                    listOf("RP1A.200622.001", "AR04", "RP1A.200622.001/AR04"),
                    deviceCode = "BeyondTV4", sdk = 30, buildId = "RP1A.200622.001",
                    incremental = "AR04", brand = "TCL",
                    fingerprint = "TCL/G03_4K_GB/BeyondTV4:11/RP1A.200622.001/AR04:user/release-keys",
                    product = "G03_4K_GB"),
                setOf("tcl-43p725", "tcl-50c725k", "tcl-beyondtv4-uk", "tcl-50s434",
                    "tcl-g03-google-tv", "tcl-55c725", "tcl-43c645", "tcl-c635")),
            Triple("Xiaomi-3796",
                ManualPackageEvidence.Device("Xiaomi", "MiTV-MOSR1", "hermano",
                    listOf("RTT8.210119.001", "3796", "RTT8.210119.001.3796"),
                    deviceCode = "hermano", sdk = 30, buildId = "RTT8.210119.001",
                    incremental = "3796", brand = "Xiaomi",
                    fingerprint = "Xiaomi/hermano_eu/hermano:11/RTT8.210119.001/3796:user/release-keys",
                    product = "hermano_eu"),
                setOf("xiaomi-mitv-mosr1"))
        )
        for ((label, bareUnit, donorIds) in scenarios) {
            val donors = all.filter { it.id in donorIds }
            assertEquals("Required public donor profiles", donorIds, donors.map { it.id }.toSet())
            val shared = setOf("android", "com.android.systemui", "com.android.tv.settings",
                "com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx",
                "com.google.android.tungsten.setupwraith")
            val hardware = if (label.startsWith("TCL")) setOf("com.tcl.tv", "com.tcl.tvinput", "com.tcl.keycustomfunctionservice")
                else setOf("com.mitv.livetv", "com.mitv.tvhome.atv", "com.mitv.tvhome.mitvplus")
            val extras = if (label.startsWith("Xiaomi")) setOf("com.miui.tv.analytics", "com.xiaomi.statistic",
                "com.mitv.tvhome.michannel", "com.xm.webcontent", "com.xiaomi.mitv.tvmanager",
                "com.google.android.videos", "com.jio.media.stb.ondemand", "com.google.android.play.games")
                else emptySet()
            val union = donors.flatMap { it.primaryPackages }.toSet() + shared + hardware + extras
            val unit = bareUnit.copy(installedPackages = union)
            val roles = TvManagerPackageController.ProtectionSnapshot(shared + hardware, true, hardware)
            val fixtures = union.sorted().mapIndexed { n, id ->
                val app = ApplicationInfo().apply { packageName = id; uid = 12000 + n; enabled = true
                    flags = ApplicationInfo.FLAG_SYSTEM; nonLocalizedLabel = id }
                PackageInfo().apply {
                    packageName = id; applicationInfo = app; firstInstallTime = signed.firstInstallTime
                    if (android.os.Build.VERSION.SDK_INT >= 28) signingInfo = signed.signingInfo else signatures = signed.signatures
                }
            }
            var matches = 0
            var eligible = 0
            var allowed = 0
            var hard = 0
            var uncertain = 0
            val exact = ExactCatalogueProfilePolicy.trustedPackages(all, unit)
            for (info in fixtures) {
                val id = info.packageName
                val evidence = ManualPackageEvidence.assess(id, index[id].orEmpty(), unit)
                val preview = requireNotNull(controller.previewFromMetadata(info.applicationInfo!!, info, 0,
                    PackageOperationPolicy.Mode.MANUAL, false, unit, null, false, roles,
                    { fixtures }) { info to arrayOf(id) })
                if (preview.rawPrimaryMatch) matches++
                if (evidence.eligible) eligible++
                if (preview.decision.allowed) allowed++
                if (preview.isProtected) hard++
                if (!preview.isProtected && !preview.decision.allowed) uncertain++
                assertNotEquals("Unconfirmed physical target may not get GREEN", PackageTrafficLightPolicy.Status.GREEN, preview.localTrafficLight)
                if (id in shared || id in hardware) assertFalse("Core route must stay protected: $id", preview.decision.allowed)
                android.util.Log.i("RFTV_PARENT_AUDIT", "$label | $id | raw=${preview.rawPrimaryMatch} eligible=${evidence.eligible} allowed=${preview.decision.allowed} protected=${preview.isProtected} keep=${evidence.keepProfile} risk=${evidence.riskProfile} | ${preview.trace.codes.joinToString(",")}")
            }
            android.util.Log.i("RFTV_PARENT_AUDIT", "$label SYNTHETIC ONLY; union=${union.size} raw=$matches eligible=$eligible allowedOptimistic=$allowed protected=$hard otherBlocked=$uncertain exact=${exact.size}")
        }
    }

}
