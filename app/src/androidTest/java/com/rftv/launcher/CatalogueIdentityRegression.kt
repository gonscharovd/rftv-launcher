package com.rftv.launcher

/**
 * Exercise the real bundled source rather than a single hand-authored donor.
 * These are synthetic read-only inventories, not claimed physical TV results.
 */
internal object CatalogueIdentityRegression {
    data class Result(val cases: Int, val positiveReports: Int, val productReports: Int, val prefixReports: Int)

    /**
     * OEM reports with known shared and unrelated platforms. Inventories are
     * derived from published debloat lists only; not full device scans.
     */
    private fun verifyCrossBrandFixtures(profiles: List<CleanYourTvReferenceDatabase.ProfileReference>): Int {
        val byId = profiles.associateBy { it.id }
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val toshiba = byId.getValue("toshiba-65ua2363dg")
        val xiaomi = byId.getValue("xiaomi-mitv-mffu0")
        val chiq = byId.getValue("chiq-gtvu65")
        val kogan = byId.getValue("kogan-gtvu65kg")
        val vestelIds = setOf("com.vestel.vestelreporter", "com.vestel.smartlogger")
        val wifiOwner = "com.google.android.tungsten.setupwraith"
        val homweeIds = setOf("com.homwee.store", "com.homwee.help")
        fun unit(maker: String, model: String, board: String, product: String, device: String,
                 firmware: String, packages: Set<String>) = ManualPackageEvidence.Device(
            maker, model, board, listOf(firmware), packages, device, 34, firmware, "", maker, "", product
        )
        var cases = 0
        fun evaluate(id: String, target: ManualPackageEvidence.Device): ManualPackageEvidence.Assessment {
            cases++
            return ManualPackageEvidence.assess(id, index[id].orEmpty(), target)
        }

        // Toshiba README: JVC BODRUM_Jvc, same board/device/build,
        // two reboots, hours of subsequent use; unknown full fingerprint.
        val jvc = unit("JVC", "Android TV", "m7332", "BODRUM_Jvc", "finch",
            "UKNV.260428.001", toshiba.primaryPackages + wifiOwner)
        for (id in vestelIds) {
            val result = evaluate(id, jvc)
            check(result.eligible && result.observations.any { it.profileId == toshiba.id && it.rebootChecked }) {
                "JVC lost Toshiba's independently documented telemetry evidence: $id"
            }
        }
        check(!evaluate(wifiOwner, jvc).eligible) { "Saved Wi-Fi ownership must not acquire positive evidence" }
        check(ExactCatalogueProfilePolicy.trustedPackages(profiles, jvc).isEmpty()) {
            "Unrecorded JVC fingerprint must not acquire automatic cleanup"
        }

        // Xiaomi also says finch / Android 14, but uses mt5877 and HyperOS.
        // Inject coincidental Vestel IDs as a stronger negative than absent IDs.
        val falseTwin = unit("Xiaomi", "MiTV-MFFU0", "mt5877", "MiTV-MFFU0", "finch",
            "OS3.0.115.0.UFFMATV", xiaomi.primaryPackages + vestelIds + wifiOwner)
        for (id in vestelIds) {
            check(!evaluate(id, falseTwin).eligible) { "Same device label is not a shared OEM platform: $id" }
        }
        check(ExactCatalogueProfilePolicy.trustedPackages(profiles, falseTwin).isEmpty())

        // Kogan and CHiQ share a Changhong board but have distinct firmware
        // and product codes. Their own reports justify the shared store/help
        // rows; the two IDs alone must not transfer an automatic profile.
        val koganUnit = unit("Kogan", "GTVU65KG", "mt5867", "GTVU65KG", "dangni",
            "UKN3.250415.047.A1", kogan.primaryPackages)
        val chiqUnit = unit("CHiQ", "GTVU65", "mt5867", "GTVU65", "dangni",
            "UKN2.241219.138.A1", chiq.primaryPackages)
        for (id in homweeIds) {
            check(evaluate(id, koganUnit).observations.any { it.profileId == kogan.id })
            check(evaluate(id, chiqUnit).observations.any { it.profileId == chiq.id })
        }
        val unrelatedProduct = chiqUnit.copy(manufacturer = "Fixture", model = "Fixture",
            product = "UNKNOWN_DANGNI", brand = "Fixture", installedPackages = homweeIds)
        check(ExactCatalogueProfilePolicy.trustedPackages(profiles, unrelatedProduct).isEmpty())
        return cases
    }

    /** Public system-only snapshots; anonymous other apps and runtime guards are not inferred. */
    private fun verifySalutePhoneReports(profiles: List<CleanYourTvReferenceDatabase.ProfileReference>): Int {
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        // Clean Your TV phone-app #20822 and #20289 have identical named system IDs.
        // #20699 has that same inventory but six off and another HOME. This fixture uses
        // source assessment only: neither an Off flag nor a HOME change grants authority.
        val baselineIds = setOf(
            "android",
            "android.ext.services",
            "android.ext.shared",
            "com.android.bluetooth",
            "com.android.captiveportallogin",
            "com.android.certinstaller",
            "com.android.contacts",
            "com.android.defcontainer",
            "com.android.externalstorage",
            "com.android.htmlviewer",
            "com.android.inputdevices",
            "com.android.keychain",
            "com.android.location.fused",
            "com.android.packageinstaller",
            "com.android.pacprocessor",
            "com.android.printspooler",
            "com.android.providers.contacts",
            "com.android.providers.downloads",
            "com.android.providers.media",
            "com.android.providers.settings",
            "com.android.providers.tv",
            "com.android.providers.userdictionary",
            "com.android.proxyhandler",
            "com.android.se",
            "com.android.settings.intelligence",
            "com.android.sharedstoragebackup",
            "com.android.shell",
            "com.android.statementservice",
            "com.android.systemui",
            "com.android.tv.settings",
            "com.android.vpndialogs",
            "com.android.wallpaperpicker",
            "com.ctv.android.tvboot",
            "com.ctv.autotest.helper",
            "com.ctv.newfactorytest",
            "com.cultraview.SwipeService",
            "com.cultraview.newfilemanager",
            "com.mediatek.androidbox",
            "com.mediatek.autopair",
            "com.mediatek.hotkey.dispatcher",
            "com.mediatek.loadingequalizer",
            "com.mediatek.tv.agent",
            "com.mediatek.tvinput",
            "com.mediatek.tvinputservice.arbitratorservice",
            "com.mediatek.wwtv.tvcenter",
            "mediatek.factorymenu.ui",
            "org.videolan.vlc",
            "ru.sberdevices.CleanupStub",
            "ru.sberdevices.SberDevicesServiceSystem",
            "ru.sberdevices.TvFactoryHelper",
            "ru.sberdevices.app.setup",
            "ru.sberdevices.app.starkeyboard",
            "ru.sberdevices.assistant",
            "ru.sberdevices.beeperstarter",
            "ru.sberdevices.bugreporter",
            "ru.sberdevices.gamepad.service",
            "ru.sberdevices.huaweicast",
            "ru.sberdevices.rcfupdater",
            "ru.sberdevices.resources",
            "ru.sberdevices.services",
            "ru.sberdevices.services.core",
            "ru.sberdevices.settings",
            "ru.sberdevices.smarthome.promo",
            "ru.sberdevices.starbrowser",
            "ru.sberdevices.starcleaner",
            "ru.sberdevices.starlauncher",
            "ru.sberdevices.starlivetv",
            "ru.sberdevices.starscreensaver",
            "ru.sberdevices.tv",
            "ru.sberdevices.tvinputs",
            "ru.sberdevices.videos",
            "ru.sberdevices.webview"
        )
        check(baselineIds.size == 72)
        val positive = setOf("com.android.printspooler", "ru.sberdevices.bugreporter",
            "ru.sberdevices.gamepad.service", "ru.sberdevices.huaweicast",
            "ru.sberdevices.smarthome.promo", "ru.sberdevices.starbrowser",
            "ru.sberdevices.starcleaner", "ru.sberdevices.starlivetv",
            "ru.sberdevices.starscreensaver", "ru.sberdevices.videos")
        val noAuthority = setOf("android", "ru.sberdevices.starlauncher", "ru.sberdevices.tv",
            "com.mediatek.androidbox", "ru.sberdevices.rcfupdater")
        fun unit(incremental: String, ids: Set<String>) = ManualPackageEvidence.Device(
            "SaluteTV", "SaluteTV", "", listOf("MediaTek/m7332_eu/m7332_eu:9/PPR2.180905.006.A1/$incremental:user/release-keys",
                incremental, "PPR2.180905.006.A1", "PPR2.180905.006.A1.$incremental", "PPR2.180905.006.A1/$incremental"), ids,
            "m7332_eu", 28, "PPR2.180905.006.A1", incremental, "SaluteTV",
            "MediaTek/m7332_eu/m7332_eu:9/PPR2.180905.006.A1/$incremental:user/release-keys", ""
        )
        var cases = 0
        fun verify(device: ManualPackageEvidence.Device, required: Set<String>) {
            check(ExactCatalogueProfilePolicy.trustedPackages(profiles, device).isEmpty()) {
                "An inventory snapshot does not confer exact profile authority"
            }
            val scan = ManualPackageEvidence.Scan(device)
            for (id in required) {
                check(id in device.installedPackages && scan.assess(id, index[id].orEmpty()).eligible) {
                    "Recorded compatible Salute source disappeared: $id"
                }
                cases++
            }
            for (id in noAuthority.intersect(device.installedPackages)) {
                check(!scan.assess(id, index[id].orEmpty()).eligible) {
                    "Unverified observed-off/core row acquired source authorization: $id"
                }
                cases++
            }
        }
        for (inc in listOf("tuz_starosfw_jenkins06181628", "tuz_starosfw_jenkins06220839",
            "tuz_starosfw_jenkins06181844", "tuz_starosfw_jenkins06221251")) {
            verify(unit(inc, baselineIds), positive)
        }
        // #13501: five absent package IDs, #13047: sixteen absent (all positive examples).
        verify(unit("tuz_starosfw_jenkins06220846", baselineIds - setOf("com.android.contacts", "com.cultraview.newfilemanager", "com.mediatek.androidbox", "ru.sberdevices.assistant", "ru.sberdevices.videos")),
            positive - "ru.sberdevices.videos")
        val reduced = unit("tuz_starosfw_jenkins06181727", baselineIds - setOf("com.android.htmlviewer", "com.android.pacprocessor", "com.android.printspooler", "com.android.settings.intelligence", "com.cultraview.newfilemanager", "org.videolan.vlc", "ru.sberdevices.bugreporter", "ru.sberdevices.gamepad.service", "ru.sberdevices.huaweicast", "ru.sberdevices.smarthome.promo", "ru.sberdevices.starbrowser", "ru.sberdevices.starcleaner", "ru.sberdevices.starlivetv", "ru.sberdevices.starscreensaver", "ru.sberdevices.tv", "ru.sberdevices.videos"))
        check(reduced.installedPackages.size == 56 && positive.intersect(reduced.installedPackages).isEmpty())
        verify(reduced, emptySet())
        // #2428 contains two additional system IDs on an older build.
        verify(unit("jenkins01181242", baselineIds + setOf("ru.sberdevices.music", "ru.sberdevices.systemui")), positive + "ru.sberdevices.music")
        // Negative control from #749: different SDK/ROM and manufacturer despite the
        // same fingerprint product codename. Its 118 named system IDs contain no Salute
        // namespace. Inject a single coincidental ID at a time, not an entire Salute stack.
        val akariIds = setOf(
            "android",
            "android.ext.services",
            "android.ext.shared",
            "com.android.backupconfirm",
            "com.android.bluetooth",
            "com.android.captiveportallogin",
            "com.android.certinstaller",
            "com.android.companiondevicemanager",
            "com.android.cts.ctsshim",
            "com.android.cts.priv.ctsshim",
            "com.android.documentsui",
            "com.android.dreams.basic",
            "com.android.dynsystem",
            "com.android.externalstorage",
            "com.android.hotspot2.osulogin",
            "com.android.htmlviewer",
            "com.android.inputdevices",
            "com.android.inputmethod.latin",
            "com.android.keychain",
            "com.android.localtransport",
            "com.android.location.fused",
            "com.android.media.tools",
            "com.android.modulemetadata",
            "com.android.networkstack",
            "com.android.networkstack.permissionconfig",
            "com.android.networkstack.tethering",
            "com.android.networkstack.tethering.inprocess.rro",
            "com.android.networkstack.tethering.rro",
            "com.android.packageinstaller",
            "com.android.pacprocessor",
            "com.android.permissioncontroller",
            "com.android.printspooler",
            "com.android.providers.calendar",
            "com.android.providers.contacts",
            "com.android.providers.downloads",
            "com.android.providers.media",
            "com.android.providers.media.module",
            "com.android.providers.settings",
            "com.android.providers.tv",
            "com.android.providers.userdictionary",
            "com.android.proxyhandler",
            "com.android.se",
            "com.android.sharedstoragebackup",
            "com.android.shell",
            "com.android.soundpicker",
            "com.android.statementservice",
            "com.android.systemui",
            "com.android.traceur",
            "com.android.vending",
            "com.android.vpndialogs",
            "com.android.wallpaperbackup",
            "com.android.wallpaperpicker",
            "com.android.webview",
            "com.android.wifi.resources",
            "com.android.wifi.resources.rro",
            "com.chaoye.rro.OpenBrowser",
            "com.chaoye.rro.bluetoothguide",
            "com.chaoye.rro.globalui",
            "com.chaoye.rro.launcher",
            "com.chaoye.rro.livetvglobal",
            "com.chaoye.rro.maxhubshare",
            "com.chaoye.rro.media",
            "com.chaoye.rro.pictorial",
            "com.chaoye.rro.provision",
            "com.chaoye.rro.settings",
            "com.chaoye.rro.starkstore",
            "com.chaoye.rro.steward",
            "com.chaoye.rro.tvservice",
            "com.chaoye.rro.tvspeechservice",
            "com.chaoye.rro.tvweather",
            "com.chaoye.rro.wfdsinktest",
            "com.cvte.dssshare.dlna",
            "com.cvte.fac.menu",
            "com.cvte.factory.at",
            "com.cvte.factory.service",
            "com.cvte.license.at",
            "com.cvte.settings",
            "com.cvte.tv.api.impl",
            "com.cvte.tv.burn",
            "com.cvte.tv.globalui",
            "com.cvte.tv.launcher.space",
            "com.cvte.tv.launcher.space.skin",
            "com.cvte.tv.media",
            "com.cvte.tv.pictorial",
            "com.cvte.tv.provision",
            "com.cvte.tv.remotedebug",
            "com.cvte.tv.setting",
            "com.cvte.tv.steward",
            "com.cvte.tv.systemupgrade",
            "com.cvte.tv.taskmanager",
            "com.cvte.tv.tools",
            "com.cvte.tv.ucservice",
            "com.cvte.tv.weather",
            "com.cvte.tvservice",
            "com.google.android.apps.restore",
            "com.google.android.apps.wellbeing",
            "com.google.android.ext.shared",
            "com.google.android.feedback",
            "com.google.android.gms",
            "com.google.android.gms.location.history",
            "com.google.android.gsf",
            "com.google.android.onetimeinitializer",
            "com.google.android.partnersetup",
            "com.google.android.syncadapters.contacts",
            "com.maxhub.screenshare.server.tv",
            "com.mediatek.android.boot.appsplashscreen",
            "com.mediatek.android.leanbacklauncher.partnercustomizer",
            "com.mediatek.androidbox",
            "com.mediatek.bootvideo",
            "com.mediatek.loadingequalizer",
            "com.mediatek.network",
            "com.mediatek.tv.service",
            "com.mediatek.tvinput",
            "com.mstar.android.tv.disclaimercustomization",
            "com.screenshare.platform",
            "com.seraphic.openinet.cvte",
            "com.stark.store",
            "fusion.android.tv.demo"
        )
        check(akariIds.size == 118 && akariIds.none { it.startsWith("ru.sberdevices.") })
        val wrongRom = ManualPackageEvidence.Device("PT.Panggung_EC", "SMART_TV_32", "",
            listOf("PPR2.180905.006.A1", "builder06101951"), akariIds,
            "SMART_TV_32", 30, "PPR2.180905.006.A1", "builder06101951", "AKARI",
            "MediaTek/m7332_eu/m7332_eu:11/PPR2.180905.006.A1/builder06101951:userdebug/dev-keys", "")
        check(ExactCatalogueProfilePolicy.trustedPackages(profiles, wrongRom).isEmpty())
        for (id in positive.filter { it.startsWith("ru.sberdevices.") }) {
            val result = ManualPackageEvidence.assess(id, index[id].orEmpty(),
                wrongRom.copy(installedPackages = akariIds + id))
            check(!result.eligible && result.observations.none { it.profileId.startsWith("sber-salute-tv-") }) {
                "Shared fingerprint product label must not transfer Salute donor evidence to AKARI: $id"
            }
            cases++
        }
        return cases
    }

    fun verify(profiles: List<CleanYourTvReferenceDatabase.ProfileReference>): Result {
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val positiveReports = mutableSetOf<String>()
        val productReports = mutableSetOf<String>()
        val prefixReports = mutableSetOf<String>()
        var cases = verifyCrossBrandFixtures(profiles) + verifySalutePhoneReports(profiles)

        for (profile in profiles) {
            val product = profile.primaryProductCode
            if (profile.primaryFingerprintPrefix == null && (product == null || product == profile.device)) continue
            if (profile.device.isNullOrBlank() || profile.rebootCheckedPackages.isEmpty()) continue
            val sdk = (24..36).firstOrNull { ExactCatalogueProfilePolicy.androidMatches(profile.android, it) } ?: continue
            val firmware = profile.primaryFirmwareIdentity
            val fingerprint = firmware?.fingerprint ?: profile.primaryFingerprintPrefix?.plus(":user/release-keys").orEmpty()
            val build = firmware?.buildId ?: fingerprint.split('/').getOrNull(3).orEmpty()
            val incremental = firmware?.incremental ?: fingerprint.split('/').getOrNull(4)?.substringBefore(':').orEmpty()
            val identity = profile.primaryProductIdentity
            val maker = identity?.manufacturer ?: "Fixture ODM"
            val unit = ManualPackageEvidence.Device(maker, identity?.model ?: "Fixture Android TV",
                profile.board.orEmpty(), listOf(fingerprint, build, incremental), emptySet(),
                profile.device.orEmpty(), sdk, build, incremental, maker, fingerprint, product.orEmpty())
            // The classifier itself decides which anchors are non-generic.
            val anchors = profile.rebootCheckedPackages.filterNot {
                it.startsWith("com.android.") || it.startsWith("com.google.") || it.startsWith("android.") ||
                    it.startsWith("com.mediatek.") || it.startsWith("com.realtek.")
            }.sorted()
            for (id in profile.rebootCheckedPackages.sorted()) {
                val sparse = unit.copy(installedPackages = setOf(id))
                val anchorSet = anchors.filter { it != id }.take(2).toSet() + id
                val alternate = unit.copy(installedPackages = anchorSet, incremental = incremental + "_other",
                    fingerprint = fingerprint + "_other")
                val rows = index[id].orEmpty()
                fun evaluate(device: ManualPackageEvidence.Device): ManualPackageEvidence.Assessment {
                    cases++
                    return ManualPackageEvidence.assess(id, rows, device)
                }
                for (fixture in listOf(sparse, alternate)) {
                    val evidence = evaluate(fixture)
                    for (observation in evidence.observations.filter { it.profileId == profile.id }) {
                        val basis = observation.basis
                        if (basis != DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT &&
                            basis != DecisionTrace.MatchBasis.PREFIX_REBOOT) continue
                        check(evidence.eligible && evidence.strictManual && evidence.capabilityFirmwares.isEmpty()) {
                            "${profile.id} / $id: recorded-identity evidence may only justify strict manual review"
                        }
                        if (identity == null) {
                            check(!ExactCatalogueProfilePolicy.matches(profile, fixture)) {
                                "${profile.id} / $id: a synthetic retail alias acquired an exact automatic profile"
                            }
                        }
                        positiveReports += profile.id
                        val negatives = mutableListOf(
                            fixture.copy(deviceCode = "unrelated-fixture"),
                            fixture.copy(sdk = if (sdk == 28) 30 else 28),
                            fixture.copy(installedPackages = fixture.installedPackages - id)
                        )
                        if (profile.board?.isNotBlank() == true)
                            negatives += fixture.copy(board = "unrelated-board")
                        if (basis == DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT) {
                            productReports += profile.id
                            negatives += fixture.copy(product = "UNRELATED_PRODUCT_987")
                            negatives += fixture.copy(installedPackages = setOf(id),
                                incremental = incremental + "_unrelated", fingerprint = fingerprint + "_unrelated")
                        } else {
                            prefixReports += profile.id
                            negatives += fixture.copy(fingerprint = "unrelated/fingerprint")
                        }
                        // Other compatible sources may still recommend an ID.
                        // Reject only the disproven identity route, not every independent observation.
                        for (wrong in negatives) {
                            check(evaluate(wrong).observations.none { it.profileId == profile.id && it.basis == basis }) {
                                "${profile.id} / $id: $basis survived invalid source identity"
                            }
                        }
                    }
                }
            }
        }
        check(cases >= 100 && positiveReports.size >= 8 && productReports.size >= 5 && prefixReports.isNotEmpty()) {
            "The real-catalogue identity regression unexpectedly lost coverage: $cases / ${positiveReports.size} / ${productReports.size} / ${prefixReports.size}"
        }
        return Result(cases, positiveReports.size, productReports.size, prefixReports.size)
    }
}
