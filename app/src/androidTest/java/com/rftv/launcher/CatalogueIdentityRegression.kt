package com.rftv.launcher

/**
 * Exercise the real bundled source rather than a single hand-authored donor.
 * These are synthetic read-only inventories, not claimed physical TV results.
 */
internal object CatalogueIdentityRegression {
    data class Result(val cases: Int, val positiveReports: Int, val productReports: Int, val prefixReports: Int)

    fun verify(profiles: List<CleanYourTvReferenceDatabase.ProfileReference>): Result {
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val positiveReports = mutableSetOf<String>()
        val productReports = mutableSetOf<String>()
        val prefixReports = mutableSetOf<String>()
        var cases = 0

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
