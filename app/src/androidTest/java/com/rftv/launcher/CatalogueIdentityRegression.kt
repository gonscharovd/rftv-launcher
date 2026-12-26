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

    fun verify(profiles: List<CleanYourTvReferenceDatabase.ProfileReference>): Result {
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val positiveReports = mutableSetOf<String>()
        val productReports = mutableSetOf<String>()
        val prefixReports = mutableSetOf<String>()
        var cases = verifyCrossBrandFixtures(profiles)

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
