package com.rftv.launcher

/** Settings routing only; no permission or Wi-Fi state changes. */
internal object SystemSettingsRoutePolicy {
    enum class Route { WIFI, WIRELESS, GENERAL }
    enum class Result { DIRECT, FALLBACK, UNAVAILABLE }

    fun <T> select(candidates: List<T>, default: T?): T? =
        default?.takeIf { it in candidates } ?: candidates.singleOrNull()

    fun open(wifi: Boolean, tryRoute: (Route) -> Boolean): Result {
        val routes = if (wifi) Route.entries else listOf(Route.GENERAL)
        for ((index, route) in routes.withIndex()) {
            if (tryRoute(route)) return if (index == 0) Result.DIRECT else Result.FALLBACK
        }
        return Result.UNAVAILABLE
    }
}
