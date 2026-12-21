package com.rftv.launcher

/**
 * Deterministic three-state package policy. RED always wins; donor/reference
 * records can never override a platform protection signal.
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
        val exactProfileMatched: Boolean = false,
        val verifiedOptional: Boolean = false,
        val confidenceHigh: Boolean = false,
        val dependenciesVerified: Boolean = false,
        val verifiedSafeBloatware: Boolean = false,
        val knownOnOtherModels: Boolean = false,
        val isSystemPackage: Boolean = false
    )

    fun classify(facts: Facts): Status {
        if (facts.isRftv ||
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
        ) return Status.RED

        val exactProfileSafe = facts.exactProfileMatched &&
            facts.verifiedOptional &&
            facts.confidenceHigh &&
            facts.dependenciesVerified
        val reviewedBloatwareSafe = facts.verifiedSafeBloatware &&
            facts.dependenciesVerified
        if (exactProfileSafe || reviewedBloatwareSafe) return Status.GREEN

        // Any imported observation on a different model and any unknown system
        // package is explicitly cautionary, never silently safe.
        return Status.YELLOW
    }

    fun label(status: Status): String = when (status) {
        Status.RED -> "Красный"
        Status.YELLOW -> "Жёлтый"
        Status.GREEN -> "Зелёный"
    }
}
