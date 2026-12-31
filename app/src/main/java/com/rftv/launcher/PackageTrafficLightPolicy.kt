package com.rftv.launcher

/**
 * Deterministic package traffic-light classification.
 *
 * RED is the locked group, which includes protected and unconfirmed packages.
 * GREEN requires an exact model/firmware profile, package membership in that profile,
 * and independent safety/dependency verification. YELLOW identifies corroborated donor evidence. Local checks separately gate changes.
 *
 * This policy only classifies packages; it does not authorize or execute package changes.
 */
internal object PackageTrafficLightPolicy {
    enum class Status { RED, YELLOW, GREEN }

    data class Facts(
        val isRftv: Boolean = false,
        val isHomeLauncher: Boolean = false,
        val isSystemUi: Boolean = false,
        val isSettings: Boolean = false,
        val isPackageInstallerOrManager: Boolean = false,
        val isNetworkOrConnectivity: Boolean = false,
        val isBluetooth: Boolean = false,
        val isRemoteOrInput: Boolean = false,
        val isInputMethod: Boolean = false,
        val providesTvInputService: Boolean = false,
        val sharedUserId: String? = null,
        val isPersistent: Boolean = false,
        val isActiveScreensaver: Boolean = false,
        val isCriticalOemOrSoc: Boolean = false,
        val hardProtectedByPlatformPolicy: Boolean = false,

        /** True only when manufacturer, model and firmware match a tv_profiles.json profile. */
        val exactModelFirmwareProfileMatched: Boolean = false,

        /** True only when this package is in that exact profile's package list. */
        val packageInExactProfile: Boolean = false,

        /** Independent RFTV validation; upstream observations alone must not set these. */
        val verifiedOptional: Boolean = false,
        val confidenceHigh: Boolean = false,
        val dependenciesVerified: Boolean = false,
        val corroboratedManualObservation: Boolean = false,
        val conflictingEvidence: Boolean = false,

    )

    fun classify(facts: Facts): Status {
        if (isProtected(facts) || facts.conflictingEvidence) return Status.RED

        val exactProfilePackageVerified =
            facts.exactModelFirmwareProfileMatched &&
                facts.packageInExactProfile &&
                facts.verifiedOptional &&
                facts.confidenceHigh &&
                facts.dependenciesVerified

        return when {
            exactProfilePackageVerified -> Status.GREEN
            !facts.packageInExactProfile && facts.corroboratedManualObservation -> Status.YELLOW
            else -> Status.RED
        }
    }

    fun isProtected(facts: Facts): Boolean =
        facts.isRftv ||
            facts.isHomeLauncher ||
            facts.isSystemUi ||
            facts.isSettings ||
            facts.isPackageInstallerOrManager ||
            facts.isNetworkOrConnectivity ||
            facts.isBluetooth ||
            facts.isRemoteOrInput ||
            facts.isInputMethod ||
            facts.providesTvInputService ||
            facts.sharedUserId.equals("android.uid.system", ignoreCase = true) ||
            facts.isPersistent ||
            facts.isActiveScreensaver ||
            facts.isCriticalOemOrSoc ||
            facts.hardProtectedByPlatformPolicy

    /** Evidence color does not grant an operation. Unknown local checks lock actions separately. */
    @Suppress("UNUSED_PARAMETER")
    fun displayStatus(local: Status, locallyEligible: Boolean, accessVerified: Boolean,
                      canChange: Boolean): Status = local

    /**
     * User-facing manual inventory: while access is available, a blocked row
     * must not promise a usable yellow/green switch. Keep raw source evidence
     * separately in Preview/DecisionTrace. Offline mode is explicitly read-only.
     */
    fun manualActionStatus(evidence: Status, channelReady: Boolean, editable: Boolean): Status =
        if (channelReady && !editable) Status.RED else evidence

    // Missing evidence never means verified or protected. Known platform flags
    // and the launcher itself remain authoritative even when the store fails.
    fun inventoryStatus(protected: Boolean, observed: Status?): Status =
        if (protected) Status.RED else observed ?: Status.RED

    fun matchesFilter(status: Status, filter: String): Boolean = when (filter) {
        "Зелёные" -> status == Status.GREEN
        "Жёлтые" -> status == Status.YELLOW
        "Красные" -> status == Status.RED
        else -> true
    }

    fun sortOrder(status: Status): Int = when (status) {
        Status.GREEN -> 0
        Status.YELLOW -> 1
        Status.RED -> 2
    }

    fun label(status: Status): String = when (status) {
        Status.RED -> "Красный"
        Status.YELLOW -> "Жёлтый"
        Status.GREEN -> "Зелёный"
    }
}
