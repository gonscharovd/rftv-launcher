package com.rftv.launcher

/** Android TV exposes a pairing action distinct from the phone Bluetooth settings action. */
internal object BluetoothSettingsRoutePolicy {
    enum class Route { TV_PAIRING, AOSP_PAIRING, BLUETOOTH_SETTINGS, GENERAL_SETTINGS }
    enum class Result { PAIRING, GENERAL_SETTINGS, UNAVAILABLE }

    fun <T> select(candidates: List<T>, default: T?): T? =
        default?.takeIf { it in candidates } ?: candidates.singleOrNull()

    fun open(tryRoute: (Route) -> Boolean): Result {
        for (route in Route.entries) {
            if (tryRoute(route)) return if (route == Route.GENERAL_SETTINGS) Result.GENERAL_SETTINGS else Result.PAIRING
        }
        return Result.UNAVAILABLE
    }
}
