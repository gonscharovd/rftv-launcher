package com.rftv.launcher

/** Settings navigation is not a permission grant. Do not select ambiguous or uncallable handlers. */
internal object HomePermissionSettingsRoutePolicy {
    enum class Route { TV_ACCESSIBILITY, ACCESSIBILITY, GENERAL_SETTINGS }
    enum class Result { ACCESSIBILITY, GENERAL_SETTINGS, UNAVAILABLE }

    fun <T> select(candidates: List<T>, default: T?): T? =
        default?.takeIf { it in candidates } ?: candidates.singleOrNull()

    fun open(generalOnly: Boolean, tryRoute: (Route) -> Boolean): Result {
        val routes = if (generalOnly) listOf(Route.GENERAL_SETTINGS) else Route.entries
        for (route in routes) {
            if (tryRoute(route)) return if (route == Route.GENERAL_SETTINGS) Result.GENERAL_SETTINGS else Result.ACCESSIBILITY
        }
        return Result.UNAVAILABLE
    }
}
