package com.rftv.launcher

/**
 * Hide only confirmed system information-only entry points from the everyday grid.
 * An ordinary/Leanback entry, user-installed package, or unavailable evidence is
 * visible. This is presentation only, not a package safety/cleanup decision.
 */
internal object AppCatalogPresentationPolicy {
    fun shouldProbe(system: Boolean, infoOnly: Boolean): Boolean = system && infoOnly

    fun ordinaryVisible(system: Boolean, infoOnly: Boolean, hasNormalLauncher: Boolean?): Boolean =
        !(shouldProbe(system, infoOnly) && hasNormalLauncher == false)
}
