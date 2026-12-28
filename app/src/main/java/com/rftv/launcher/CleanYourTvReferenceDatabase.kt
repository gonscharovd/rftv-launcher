package com.rftv.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Read-only CleanYourTV reference data. Malformed or missing data yields no trusted entries. */
internal object CleanYourTvReferenceDatabase {
    data class PackageReference(
        val packageName: String,
        val label: String,
        val group: String,
        val description: String,
        val observedRisk: String
    )

    /** Android properties explicitly recorded in the primary owner list, not retail model guesses. */
    data class ProductIdentity(val manufacturer: String, val model: String, val device: String)

    /** Explicit full Android build of the primary unit; never a retail/date alias. */
    data class FirmwareIdentity(val buildId: String, val incremental: String, val fingerprint: String? = null)

    /** Primary observations restored only on the separately identified primary firmware.
     * All other targets retain the conservative union of variant contraindications. */
    data class PrimaryEvidenceProjection(
        val checked: Set<String>, val ownerTested: Set<String>, val listed: Set<String>,
        val keep: Set<String>, val usage: Set<String>
    )

    /** Independent variant evidence is manual-only and cannot corroborate another model. */
    data class VariantManualReport(
        val id: String, val manufacturer: String, val model: String, val device: String,
        val sdk: Int, val combinedFirmware: String, val fingerprint: String?,
        val positive: Set<String>, val negative: Set<String>
    ) {
        fun matches(target: ManualPackageEvidence.Device): Boolean =
            target.manufacturer.trim().equals(manufacturer, true) && target.model == model &&
                target.deviceCode == device && target.sdk == sdk && target.buildId.isNotBlank() &&
                target.incremental.isNotBlank() && target.buildId + "." + target.incremental == combinedFirmware &&
                (fingerprint == null || fingerprint == target.fingerprint)
    }

    data class ProfileReference(
        val id: String,
        val title: String,
        val manufacturer: String?,
        val model: String?,
        val board: String?,
        val firmware: String?,
        val android: String,
        val source: String,
        val packages: List<PackageReference>,
        val device: String? = null,
        val rebootCheckedPackages: Set<String> = emptySet(),
        val primaryPackages: Set<String> = emptySet(),
        val keepPackages: Set<String> = emptySet(),
        val ownerTestedPackages: Set<String> = emptySet(),
        val provisional: Boolean = false,
        val ownerListedPackages: Set<String> = emptySet(),
        val exactOwnerProfile: Boolean = false,
        val primaryProductIdentity: ProductIdentity? = null,
        val primaryFirmwareIdentity: FirmwareIdentity? = null,
        // Subset of KEEP. Never a positive row, even in an otherwise verified list.
        val keepIfUsedPackages: Set<String> = emptySet(),
        val primaryAndroidModel: String? = null,
        val conditionalBatchPackages: Set<String> = emptySet(),
        val primaryProjection: PrimaryEvidenceProjection? = null,
        val variantManualReports: List<VariantManualReport> = emptyList(),
        val primaryFingerprintPrefix: String? = null,
        val primaryProductCode: String? = null,
        // Explicit primary KEEP observations scoped to recorded hardware, not
        // a brand-wide veto on unrelated models sharing a package name.
        val identityScopedKeepPackages: Set<String> = emptySet(),
        // Separately reviewed source model for strict manual identification only.
        // Never feed this value to exact automatic matching or primary projections.
        val reviewedAndroidModel: String? = null,
        val reviewedModelPackages: Set<String> = emptySet()
    ) {
        fun forDevice(target: ManualPackageEvidence.Device): ProfileReference {
            val projection = primaryProjection ?: return this
            val fw = primaryFirmwareIdentity ?: return this
            val fingerprint = fw.fingerprint ?: return this
            if (target.fingerprint != fingerprint || target.buildId != fw.buildId || target.incremental != fw.incremental ||
                !ExactCatalogueProfilePolicy.androidMatches(android, target.sdk) ||
                manufacturer.isNullOrBlank() || !manufacturer.equals(target.manufacturer.trim(), true) ||
                device.isNullOrBlank() || device != target.deviceCode ||
                !(primaryAndroidModel == target.model || ExactCatalogueProfilePolicy.sameModel(model, target.model)) ||
                (!board.isNullOrBlank() && !board.equals(target.board.trim(), true))) return this
            return copy(rebootCheckedPackages = projection.checked, ownerTestedPackages = projection.ownerTested,
                ownerListedPackages = projection.listed, keepPackages = projection.keep,
                keepIfUsedPackages = projection.usage, primaryProjection = null)
        }

        /**
         * A donor profile matches only when its explicit manufacturer, model and firmware
         * are present on this device. Missing profile metadata fails closed.
         */

    }

    fun load(context: Context, onRevision: (String) -> Unit = {}): List<ProfileReference> {
        return try {
            val assets = context.applicationContext.assets
            val names = assets.list("tv_manager")?.toSet().orEmpty()
            // The generated v2 catalogue does not contain the two curated Sber profiles
            // from v1. Load both sources so those device-specific observations remain visible.
            val assetNames = listOf("tv_profiles.json", "cleanyourtv-reference.json")
                .filter { it in names }
            val commonPackages = mutableMapOf<String, PackageReference>()
            val catalogues = mutableListOf<List<ProfileReference>>()

            assetNames.forEach { assetName ->
                try {
                    val raw = assets.open("tv_manager/$assetName")
                        .bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val root = JSONObject(raw)
                    val schemaVersion = root.optInt("schemaVersion")
                    if (schemaVersion !in setOf(1, 2) ||
                        root.optString("license") != "MIT" ||
                        !root.optString("source").startsWith("https://github.com/Gathin23/cleanyourtv")
                    ) return@forEach

                    appendObjectPackages(root.optJSONArray("commonPackages"), commonPackages)
                    val profiles = root.optJSONArray("profiles") ?: return@forEach
                    val parsedProfiles = buildList<ProfileReference> {
                        for (index in 0 until profiles.length()) {
                            val profile = profiles.optJSONObject(index) ?: continue
                            val entries = mutableListOf<PackageReference>()
                            appendPackages(profile.optJSONArray("packages"), entries, commonPackages)
                            val primary = entries.mapTo(mutableSetOf()) { it.packageName }
                            // An active line in a prerequisite/owner-choice block is
                            // still hardware footprint evidence, but not a standalone
                            // positive disable observation or a universal KEEP.
                            val conditionalBatch = profile.packageIds("conditionalBatchPackages").intersect(primary).toMutableSet()
                            val excluded = profile.packageIds("nonPositivePrimaryPackages").toMutableSet()
                            val manualOnly = (profile.packageIds("manualOnlyPrimaryPackages") +
                                profile.packageIds("ownerChoiceKeepPackages")).intersect(primary)
                            val keep = profile.packageIds("keepPackages").toMutableSet()
                            val revisioned = schemaVersion == 2 && root.optString("sourceRevision").matches(Regex("[0-9a-f]{40}"))
                            val usage = profile.packageIds("keepIfUsedPackages").intersect(primary).intersect(keep).toMutableSet()
                            val primaryRebootObserved = revisioned && profile.optBoolean("primaryRebootObserved")
                            val product = if (revisioned) profile.optJSONObject("primaryProductIdentity") else null
                            val productIdentity = product?.let {
                                val manufacturer = it.optionalString("manufacturer")
                                val model = it.optionalString("model")
                                val device = it.optionalString("device")
                                if (manufacturer == null || model == null || device == null) null
                                else ProductIdentity(manufacturer, model, device)
                            }
                            val primaryFirmwareIdentity = if (revisioned) profile.optJSONObject("primaryFirmwareIdentity")?.let {
                                val buildId = it.optionalString("buildId")
                                val incremental = it.optionalString("incremental")
                                if (buildId == null || incremental == null) null
                                else FirmwareIdentity(buildId, incremental, it.optionalString("fingerprint"))
                            } else null
                            val reviewedConditions = if (revisioned) ReviewedPrimaryConditionalReports.evidence(
                                root.optString("sourceRevision"), profile.optString("id"), profile.optString("source"),
                                profile.optString("evidenceType"), primaryFirmwareIdentity?.fingerprint)
                                else ReviewedPrimaryConditionalReports.Evidence()
                            conditionalBatch += reviewedConditions.conditional.intersect(primary)
                            excluded += reviewedConditions.nonPersistent.intersect(primary)
                            // Both reviewed source revisions contain byte-identical primary README, tv.json and list.
                            val reviewedSonyPrimary = if (revisioned && root.optString("sourceRevision") in setOf(
                                "d91ee8b08864e39164218bc880ddebe323ac41c1",
                                "eb7624ec0eaea2a2d255b114655594d25deb7d63") &&
                                profile.optString("source") == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/sony-kd-55xf7596" &&
                                profile.optString("evidenceType") == "upstream_owner_debloat_record")
                                ManualPackageEvidence.reviewedSonyPrimaryPackages(profile.optString("id"), primaryFirmwareIdentity?.fingerprint)
                                else emptySet()
                            val reviewedToshibaPrimary = if (revisioned && root.optString("sourceRevision") ==
                                "eb7624ec0eaea2a2d255b114655594d25deb7d63" &&
                                profile.optString("source") == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/toshiba-55m550" &&
                                profile.optString("evidenceType") == "upstream_owner_debloat_record")
                                ManualPackageEvidence.reviewedToshibaPrimaryPackages(profile.optString("id"), primaryFirmwareIdentity?.fingerprint)
                                else emptySet()
                            val reviewedAdditionalPrimary = if (revisioned)
                                ReviewedPrimaryRebootReports.packages(root.optString("sourceRevision"),
                                    profile.optString("id"), profile.optString("source"),
                                    profile.optString("evidenceType"), primaryFirmwareIdentity?.fingerprint)
                                else emptySet()
                            // The importer preserves explicitly reported Android models separately
                            // from exact automatic identity. Only independently reviewed reboot rows
                            // can use the manual model route. A conflicting curated value fails closed.
                            val observedAndroidModel = if (revisioned)
                                profile.optionalString("primaryReportedAndroidModel") else null
                            val curatedAndroidModel = if (revisioned)
                                ReviewedPrimaryRebootReports.model(root.optString("sourceRevision"),
                                    profile.optString("id"), profile.optString("source"),
                                    profile.optString("evidenceType"), primaryFirmwareIdentity?.fingerprint) else null
                            val individuallyReviewedModelRows = reviewedAdditionalPrimary + reviewedToshibaPrimary
                            val reviewedAndroidModel = when {
                                individuallyReviewedModelRows.isEmpty() -> null
                                curatedAndroidModel != null && observedAndroidModel != null &&
                                    curatedAndroidModel != observedAndroidModel -> null
                                curatedAndroidModel != null -> curatedAndroidModel
                                else -> observedAndroidModel
                            }
                            val scopedKeep = if (revisioned) ReviewedPrimaryKeepReports.packages(
                                root.optString("sourceRevision"), profile.optString("id"), profile.optString("source"),
                                profile.optString("evidenceType"), primaryFirmwareIdentity?.fingerprint,
                                profile.optionalString("primaryProductCode"), profile.optionalString("device"),
                                profile.optionalString("board")) - keep else emptySet()
                            keep += scopedKeep
                            val primaryExcluded = excluded.toMutableSet()
                            val primaryKeep = keep.toMutableSet()
                            val primaryUsage = usage.toMutableSet()
                            var separatedVariant = false
                            val variantManualReports = mutableListOf<VariantManualReport>()
                            // Additional lists are not the primary configuration the author tested.
                            val checked = if (schemaVersion == 2) {
                                val id = profile.optString("id")
                                val source = profile.optString("source")
                                val kind = profile.optString("evidenceType")
                                val firmware = profile.optionalString("firmware")
                                val notes = profile.optString("notes")
                                when {
                                    ManualPackageEvidence.acceptsReport(id, source, kind, firmware, notes) -> primary
                                    primaryRebootObserved && ManualPackageEvidence.acceptsOwnerList(id, source, kind, notes, primaryRebootObserved = true) -> primary
                                    source == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/$id" &&
                                        kind == "upstream_owner_debloat_record" &&
                                        // These independently reviewed revisions have byte-identical pb766 README,
                                        // tv.json and primary list. A future revision needs independent review.
                                        root.optString("sourceRevision") in setOf(
                                            "2e51b2920d3c1162cdc1cbbcb760ff745a34e29a",
                                            "d91ee8b08864e39164218bc880ddebe323ac41c1",
                                            "eb7624ec0eaea2a2d255b114655594d25deb7d63") ->
                                        primary.intersect(ManualPackageEvidence.reviewedReportPackages(id, firmware, notes))
                                    else -> emptySet()
                                } + primary.intersect(reviewedSonyPrimary + reviewedToshibaPrimary + reviewedAdditionalPrimary)
                            } else emptySet()
                            if (schemaVersion >= 2) {
                                val variants = profile.optJSONArray("additionalLists")
                                for (variantIndex in 0 until (variants?.length() ?: 0)) {
                                    val variant = variants?.optJSONObject(variantIndex) ?: continue
                                    appendPackages(variant.optJSONArray("packages"), entries, commonPackages)
                                    // Additional lists remain visible as references; their positive
                                    // rows do not belong to the primary model/firmware. A separately
                                    // verified variant has its own identity-bound manual route.
                                    val variantExcluded = variant.packageIds("nonPositivePrimaryPackages")
                                    val variantKeep = variant.packageIds("keepPackages")
                                    val variantId = variant.optionalString("id")
                                    val proof = if (revisioned) variant.optJSONObject("manualEvidence") else null
                                    if (variantId != null && variantId.matches(Regex("[A-Za-z0-9_-]+")) && proof != null &&
                                        variant.optString("sourceFile") == "debloat-$variantId.txt") {
                                        val maker = proof.optionalString("manufacturer")
                                        val model = proof.optionalString("model")
                                        val code = proof.optionalString("device")
                                        val sdk = proof.optInt("sdk")
                                        val combined = proof.optionalString("combinedFirmware")
                                        val fingerprint = proof.optionalString("fingerprint")
                                        val positive = proof.packageIds("rebootCheckedPackages").intersect(variant.packageIds("packages")) -
                                            variantExcluded - variantKeep - variant.packageIds("manualOnlyPrimaryPackages") - variant.packageIds("ownerChoiceKeepPackages")
                                        if (maker != null && model != null && code != null && sdk in 24..36 && combined != null &&
                                            combined.matches(Regex("[A-Za-z0-9._-]{12,120}")) && positive.isNotEmpty()) {
                                            variantManualReports += VariantManualReport("${profile.optString("id")}--$variantId", maker,
                                                model, code, sdk, combined, fingerprint, positive, variantExcluded + variantKeep)
                                        }
                                    }
                                    // Require revisioned provenance, the exact primary fingerprint and a
                                    // distinct labelled Android SDK. Variant-only packages are not primary positives.
                                    val separateSdk = variant.optInt("separateAndroidSdk")
                                    val separate = revisioned && primaryFirmwareIdentity?.fingerprint != null &&
                                        !profile.optionalString("device").isNullOrBlank() &&
                                        separateSdk in 24..36 && !ExactCatalogueProfilePolicy.androidMatches(profile.optString("android"), separateSdk) &&
                                        variant.optString("sourceFile").matches(Regex("debloat-android[0-9]+\\.txt"))
                                    if (separate) {
                                        separatedVariant = true
                                    } else {
                                        primaryExcluded += variantExcluded
                                        primaryKeep += variantKeep
                                        primaryUsage.removeAll(variantKeep)
                                    }
                                    // Default / unknown targets still see every contraindication.
                                    excluded += variantExcluded
                                    keep += variantKeep
                                    usage.removeAll(variantKeep)
                                }
                            }
                            val id = profile.optString("id")
                            val source = profile.optString("source")
                            val kind = profile.optString("evidenceType")
                            val firmware = profile.optionalString("firmware")
                            val notes = profile.optString("notes")
                            val ownerListAccepted = schemaVersion == 2 &&
                                ManualPackageEvidence.acceptsOwnerList(id, source, kind, notes, primaryRebootObserved)
                            val ownerRunAccepted = schemaVersion == 2 && ManualPackageEvidence.acceptsOwnerRun(id, source, kind, firmware, notes)
                            // Never let an unverified alternate retail model, firmware or
                            // owner-choice list provide positive evidence for the primary.
                            val listedIds = if (ownerListAccepted) primary else emptySet()
                            val listed = listedIds - excluded - keep - conditionalBatch
                            val projection = if (separatedVariant) PrimaryEvidenceProjection(
                                checked - primaryExcluded - primaryKeep - manualOnly - conditionalBatch,
                                if (ownerRunAccepted) primary - primaryExcluded - primaryKeep - manualOnly - conditionalBatch else emptySet(),
                                listedIds - primaryExcluded - primaryKeep - conditionalBatch, primaryKeep,
                                if (revisioned && ownerListAccepted) primaryUsage - primaryExcluded - manualOnly else emptySet()
                            ) else null
                            add(ProfileReference(
                                id = profile.optString("id"),
                                title = profile.optString("title"),
                                manufacturer = profile.optionalString("manufacturer"),
                                model = profile.optionalString("model"),
                                board = profile.optionalString("board"),
                                // The reviewed Sony primary lists the full fingerprint; the
                                // generic importer display value is a product line, not a
                                // firmware. Use the same key as the sibling report so it
                                // cannot count as a second independent firmware.
                                firmware = if (reviewedSonyPrimary.isNotEmpty() || reviewedToshibaPrimary.isNotEmpty() ||
                                    reviewedAdditionalPrimary.isNotEmpty())
                                    primaryFirmwareIdentity?.fingerprint else firmware,
                                android = profile.optString("android"),
                                source = profile.optString("source"),
                                packages = entries.distinctBy { it.packageName },
                                device = profile.optionalString("device"),
                                rebootCheckedPackages = checked - excluded - keep - manualOnly - conditionalBatch,
                                primaryPackages = primary,
                                keepPackages = keep,
                                ownerTestedPackages = if (ownerRunAccepted) primary - excluded - keep - manualOnly - conditionalBatch else emptySet(),
                                ownerListedPackages = listed,
                                exactOwnerProfile = schemaVersion == 2 && root.optString("sourceRevision").matches(Regex("[0-9a-f]{40}")) && ManualPackageEvidence.acceptsExactReport(
                                    id, source, kind, firmware, notes),
                                primaryProductIdentity = productIdentity,
                                primaryFirmwareIdentity = primaryFirmwareIdentity,
                                primaryAndroidModel = if (primaryFirmwareIdentity?.fingerprint != null)
                                    profile.optionalString("primaryAndroidModel") else null,
                                conditionalBatchPackages = conditionalBatch,
                                primaryProjection = projection,
                                variantManualReports = variantManualReports,
                                primaryFingerprintPrefix = if (revisioned && primaryFirmwareIdentity == null)
                                    profile.optionalString("primaryFingerprintPrefix") else null,
                                primaryProductCode = if (revisioned) profile.optionalString("primaryProductCode") else null,
                                identityScopedKeepPackages = scopedKeep,
                                reviewedAndroidModel = reviewedAndroidModel,
                                reviewedModelPackages = if (reviewedAndroidModel != null)
                                    individuallyReviewedModelRows.intersect(primary) -
                                        excluded - keep - manualOnly - conditionalBatch else emptySet(),
                                keepIfUsedPackages = if (revisioned && usage.isNotEmpty() &&
                                    ManualPackageEvidence.acceptsOwnerList(id, source, kind, notes, primaryRebootObserved))
                                    usage - excluded - manualOnly else emptySet()
                            ))
                        }
                    }
                    catalogues += parsedProfiles
                    if (schemaVersion == 2) root.optString("sourceRevision")
                        .takeIf { it.matches(Regex("[a-f0-9]{40}")) }?.let(onRevision)
                } catch (_: Exception) {
                    // One malformed reference asset must not hide the other catalogue.
                }
            }
            mergeProfiles(catalogues + listOf(ReviewedVendorObservations.profiles()))
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Keep curated model profiles that are absent from the newer generated catalogue. */
    internal fun mergeProfiles(catalogues: List<List<ProfileReference>>): List<ProfileReference> =
        catalogues.flatten().distinctBy { it.id }

    private fun appendObjectPackages(
        array: JSONArray?,
        target: MutableMap<String, PackageReference>
    ) {
        for (index in 0 until (array?.length() ?: 0)) {
            val item = array?.optJSONObject(index) ?: continue
            val packageName = item.optString("packageName")
            if (!PACKAGE_NAME.matches(packageName)) continue
            target[packageName] = PackageReference(
                packageName = packageName,
                label = item.optString("label", packageName),
                group = item.optString("group"),
                description = item.optString("description"),
                observedRisk = item.optString("risk", "Не оценён")
            )
        }
    }

    private fun appendPackages(
        array: JSONArray?,
        target: MutableList<PackageReference>,
        commonPackages: Map<String, PackageReference>
    ) {
        for (index in 0 until (array?.length() ?: 0)) {
            when (val item = array?.opt(index)) {
                is String -> {
                    if (PACKAGE_NAME.matches(item)) {
                        target += commonPackages[item] ?: PackageReference(
                            packageName = item,
                            label = item,
                            group = "Другое",
                            description = "Назначение не установлено по справочнику.",
                            observedRisk = "Не оценён"
                        )
                    }
                }
                is JSONObject -> {
                    val packageName = item.optString("packageName")
                    if (PACKAGE_NAME.matches(packageName)) {
                        target += PackageReference(
                            packageName = packageName,
                            label = item.optString("label", packageName),
                            group = item.optString("group"),
                            description = item.optString("description"),
                            observedRisk = item.optString("risk", "Не оценён")
                        )
                    }
                }
            }
        }
    }

    private fun JSONObject.packageIds(key: String): Set<String> {
        val values = optJSONArray(key) ?: return emptySet()
        return (0 until values.length()).map { values.optString(it) }.filter(PACKAGE_NAME::matches).toSet()
    }

    private fun JSONObject.optionalString(key: String): String? =
        optString(key).takeUnless { it.isBlank() || it == "null" }

    private val PACKAGE_NAME = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")
}
