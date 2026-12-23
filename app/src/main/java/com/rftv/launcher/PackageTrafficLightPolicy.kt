package com.rftv.launcher

/**
 * Deterministic package traffic-light classification.
 *
 * RED is an absolute platform protection state. Reference data can never override it.
 * GREEN requires an exact model/firmware profile, package membership in that profile,
 * and independent safety/dependency verification. All other packages remain YELLOW.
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

    )

    fun classify(facts: Facts): Status {
        if (isRed(facts)) return Status.RED

        val exactProfilePackageVerified =
            facts.exactModelFirmwareProfileMatched &&
                facts.packageInExactProfile &&
                facts.verifiedOptional &&
                facts.confidenceHigh &&
                facts.dependenciesVerified

        return if (exactProfilePackageVerified) Status.GREEN else Status.YELLOW
    }

    private fun isRed(facts: Facts): Boolean =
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

    // Missing evidence never means verified or protected. Known platform flags
    // and the launcher itself remain authoritative even when the store fails.
    fun inventoryStatus(protected: Boolean, observed: Status?): Status =
        if (protected) Status.RED else observed ?: Status.YELLOW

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
