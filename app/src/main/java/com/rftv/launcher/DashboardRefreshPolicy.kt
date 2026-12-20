package com.rftv.launcher

/**
 * Selects only dashboard sources whose cached values are missing or expired.
 * A forced refresh intentionally requests every source.
 */
internal data class DashboardRefreshPlan(
    val weather: Boolean,
    val rates: Boolean,
    val russia: Boolean,
    val world: Boolean
) {
    val any: Boolean
        get() = weather || rates || russia || world
}

internal object DashboardRefreshPolicy {
    fun create(
        force: Boolean,
        weatherFresh: Boolean,
        ratesFresh: Boolean,
        russiaFresh: Boolean,
        worldFresh: Boolean
    ): DashboardRefreshPlan = DashboardRefreshPlan(
        weather = force || !weatherFresh,
        rates = force || !ratesFresh,
        russia = force || !russiaFresh,
        world = force || !worldFresh
    )
}
