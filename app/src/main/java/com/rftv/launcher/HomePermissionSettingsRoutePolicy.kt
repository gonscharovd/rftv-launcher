package com.rftv.launcher

/** Settings navigation is not a permission grant. Do not select ambiguous or uncallable handlers. */
internal object HomePermissionSettingsRoutePolicy {
    enum class Route { AOSP_TV_ACCESSIBILITY, ACCESSIBILITY, TV_ACCESSIBILITY, GENERAL_SETTINGS }

    const val manualGuide = "Включи «RFTV — кнопка Home» в специальных возможностях ТВ.\n\n" +
        "Если кнопка ниже не открывает нужный экран, нажми кнопку настроек на пульте → Настройки устройства (или Система) → Специальные возможности → RFTV — кнопка Home.\n\n" +
        "После включения вернись в RFTV, закрой это окно и проверь Home из другого приложения. RFTV ничего не включает автоматически."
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
