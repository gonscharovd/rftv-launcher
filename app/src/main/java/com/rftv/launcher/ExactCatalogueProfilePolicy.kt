package com.rftv.launcher

/**
 * Exact owner-tested catalogue profile. Fuzzy identity can only be manual.
 * PackageManager role, UID, dependency, access and rollback checks are separate.
 */
internal object ExactCatalogueProfilePolicy {
    private val versionToken = Regex("[A-Za-z0-9][A-Za-z0-9._/-]{4,}")
    private val codenameToken = Regex("[A-Za-z0-9][A-Za-z0-9._-]{3,}")
    private val sdkForAndroid = mapOf(7 to 24, 8 to 26, 9 to 28, 10 to 29, 11 to 30,
        12 to 31, 13 to 33, 14 to 34, 15 to 35, 16 to 36)

    private fun equal(a: String?, b: String) = !a.isNullOrBlank() && b.isNotBlank() &&
        a.trim().equals(b.trim(), true)

    fun sameModel(model: String?, deviceModel: String): Boolean {
        if (equal(model, deviceModel)) return true
        val token = deviceModel.trim()
        if (token.length < 5 || token.none { it.isDigit() } || model.isNullOrBlank()) return false
        return Regex("(?<![A-Za-z0-9_-])${Regex.escape(token)}(?![A-Za-z0-9_-])",
            RegexOption.IGNORE_CASE).containsMatchIn(model)
    }

    private val androidVersionLabel = Regex("(?:Android(?:\\s+TV)?|Google\\s+TV)\\s+(\\d+)(?:\\.(\\d+))?",
        RegexOption.IGNORE_CASE)
    private val ambiguousVersionLabel = Regex("\\b(?:and|or)\\s+\\d+\\b", RegexOption.IGNORE_CASE)

    internal fun androidMatches(label: String, sdk: Int): Boolean {
        if (ambiguousVersionLabel.containsMatchIn(label)) return false
        var matched = false
        for (m in androidVersionLabel.findAll(label)) {
            val major = m.groupValues[1].toIntOrNull() ?: continue
            val minor = m.groupValues[2].toIntOrNull() ?: 0
            val candidate = when {
                major == 7 && minor == 1 -> 25
                major == 8 && minor == 1 -> 27
                major == 12 && minor == 1 -> 32
                else -> sdkForAndroid[major]
            } ?: continue
            if (candidate != sdk) return false
            matched = true
        }
        return matched
    }

    // A primary report can name the actual Android model separately from
    // the retail SKU. Never accept an alias from DISPLAY or a donor list.
    private fun reportedIdentity(profile: CleanYourTvReferenceDatabase.ProfileReference,
                                 device: ManualPackageEvidence.Device): Boolean {
        val model = profile.primaryAndroidModel ?: return false
        val firmware = profile.primaryFirmwareIdentity ?: return false
        val fingerprint = firmware.fingerprint ?: return false
        if (model != device.model || fingerprint != device.fingerprint ||
            firmware.buildId != device.buildId || firmware.incremental != device.incremental ||
            device.deviceCode.isBlank() || device.buildId.isBlank() || device.incremental.isBlank()) return false
        val parts = fingerprint.split('/')
        if (parts.size != 6 || parts[2].substringBefore(':') != device.deviceCode ||
            parts[3] != device.buildId || parts[4].substringBefore(':') != device.incremental) return false
        val product = profile.primaryProductIdentity
        if (product != null) {
            if (product.model != model || product.device != device.deviceCode ||
                !equal(product.manufacturer, device.manufacturer)) return false
        } else {
            // "reports as" supplies a model, never a manufacturer override.
            if (!equal(profile.manufacturer, device.manufacturer) ||
                !equal(parts.first(), device.manufacturer)) return false
        }
        // Preserve a real board constraint, not legacy prose such as
        // ".platform merak". The full fingerprint and actual device code are still mandatory.
        val board = profile.board?.takeIf { codenameToken.matches(it) }
        return (profile.device.isNullOrBlank() || equal(profile.device, device.deviceCode)) &&
            (board == null || equal(board, device.board))
    }

    fun matches(profile: CleanYourTvReferenceDatabase.ProfileReference,
                device: ManualPackageEvidence.Device): Boolean {
        // A separately identified alternate owner run can never turn its parent
        // into an exact automatic profile, even if a legacy firmware label overlaps.
        if (!profile.exactOwnerProfile || profile.provisional || profile.rebootCheckedPackages.isEmpty()) return false
        if (profile.variantManualReports.any { it.matches(device) }) return false
        // Reject unrelated identities before parsing firmware's Android version label.
        // Both exact identity and unambiguous SDK are still required.
        if (profile.primaryAndroidModel != null)
            return reportedIdentity(profile, device) && androidMatches(profile.android, device.sdk)
        if (!equal(profile.manufacturer, device.manufacturer) || !sameModel(profile.model, device.model)) return false
        if (!androidMatches(profile.android, device.sdk)) return false
        val codename = profile.device?.takeIf { codenameToken.matches(it) }
        val board = profile.board?.takeIf { codenameToken.matches(it) }
        // A model token plus full build alone is insufficient without a second hardware identity.
        if (codename != null && !equal(codename, device.deviceCode)) return false
        if (board != null && !equal(board, device.board)) return false
        if (codename == null && board == null &&
            (device.model.length < 5 || device.model.none { it.isDigit() })) return false
        // The importer can preserve a complete Android build from the primary list even
        // when the human-readable firmware contains spaces, "(incremental …)", or
        // "build …". Never treat the shared build ID alone as that firmware.
        // When an explicit fingerprint was observed it is authoritative, not a fuzzy match.
        profile.primaryFirmwareIdentity?.let { primary ->
            if (!equal(primary.buildId, device.buildId) || !equal(primary.incremental, device.incremental)) return false
            if (primary.fingerprint != null)
                return device.firmware.any { it == primary.fingerprint }
            // Without fingerprint require separately recorded hardware identity.
            return codename != null || board != null
        }
        val firmware = profile.firmware?.trim() ?: return false
        // A shared Android build ID without its vendor incremental is not an exact firmware.
        if (firmware.equals(device.buildId, true) && device.incremental.isNotBlank() &&
            !device.incremental.equals(device.buildId, true)) return false
        if (firmware.matches(Regex("\\d{4}[-.]\\d{2}[-.]\\d{2}"))) return false
        if (!versionToken.matches(firmware) || firmware.none { it.isDigit() } ||
            firmware.none { it == '.' || it == '/' || it == '-' }) return false
        val token = Regex("(?<![A-Za-z0-9._/-])${Regex.escape(firmware)}(?![A-Za-z0-9._/-])",
            RegexOption.IGNORE_CASE)
        return device.firmware.any { candidate ->
            candidate.equals(firmware, true) || token.containsMatchIn(candidate)
        }
    }

    /** If multiple exact reports differ, only common positive IDs are automatic. */
    fun trustedPackages(rawProfiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
                        device: ManualPackageEvidence.Device): Set<String> {
        val profiles = rawProfiles.map { it.forDevice(device) }
        val exact = profiles.filter { matches(it, device) }
        if (exact.isEmpty()) return emptySet()
        // Multiple retail SKUs can expose the very same Android model, device
        // and full fingerprint. Unresolved siblings (even uncertified ones)
        // prevent a single list from becoming the automatic profile.
        if (exact.any { it.primaryAndroidModel != null } && profiles.any {
                it.primaryFirmwareIdentity?.fingerprint == device.fingerprint && it !in exact
            }) return emptySet()
        return exact.map { it.rebootCheckedPackages - it.keepPackages - it.conditionalBatchPackages }
            .reduce { a, b -> a intersect b }
    }
}
