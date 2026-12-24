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

    private fun androidMatches(label: String, sdk: Int): Boolean {
        val versions = Regex("(?:Android(?:\\s+TV)?|Google\\s+TV)\\s+(\\d+)(?:\\.(\\d+))?",
            RegexOption.IGNORE_CASE).findAll(label).mapNotNull { m ->
            val major = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val minor = m.groupValues[2].toIntOrNull() ?: 0
            when {
                major == 7 && minor == 1 -> 25
                major == 8 && minor == 1 -> 27
                major == 12 && minor == 1 -> 32
                else -> sdkForAndroid[major]
            }
        }.toSet()
        if (Regex("\\b(?:and|or)\\s+\\d+\\b", RegexOption.IGNORE_CASE).containsMatchIn(label)) return false
        return versions == setOf(sdk)
    }

    fun matches(profile: CleanYourTvReferenceDatabase.ProfileReference,
                device: ManualPackageEvidence.Device): Boolean {
        if (!profile.exactOwnerProfile || profile.provisional || profile.rebootCheckedPackages.isEmpty()) return false
        if (!equal(profile.manufacturer, device.manufacturer) || !sameModel(profile.model, device.model)) return false
        if (!androidMatches(profile.android, device.sdk)) return false
        val codename = profile.device?.takeIf { codenameToken.matches(it) }
        val board = profile.board?.takeIf { codenameToken.matches(it) }
        // A model token plus full build alone is insufficient without a second hardware identity.
        if (codename != null && !equal(codename, device.deviceCode)) return false
        if (board != null && !equal(board, device.board)) return false
        if (codename == null && board == null &&
            (device.model.length < 5 || device.model.none { it.isDigit() })) return false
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
    fun trustedPackages(profiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
                        device: ManualPackageEvidence.Device): Set<String> {
        val exact = profiles.filter { matches(it, device) }
        if (exact.isEmpty()) return emptySet()
        return exact.map { it.rebootCheckedPackages - it.keepPackages }.reduce { a, b -> a intersect b }
    }
}
