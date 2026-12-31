package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class BluetoothSettingsRoutePolicyTest {
    @Test fun usesTvPairingBeforePhoneSettingsAndStopsAtFirstSuccess() {
        val attempts = mutableListOf<BluetoothSettingsRoutePolicy.Route>()
        val routes = BluetoothSettingsRoutePolicy.Route.entries
        for ((index, selected) in routes.withIndex()) {
            attempts.clear()
            val result = BluetoothSettingsRoutePolicy.open { attempts.add(it); it == selected }
            assertEquals(routes.take(index + 1), attempts)
            assertEquals(if (selected == BluetoothSettingsRoutePolicy.Route.GENERAL_SETTINGS)
                BluetoothSettingsRoutePolicy.Result.GENERAL_SETTINGS else BluetoothSettingsRoutePolicy.Result.PAIRING, result)
        }
        attempts.clear()
        assertEquals(BluetoothSettingsRoutePolicy.Result.UNAVAILABLE,
            BluetoothSettingsRoutePolicy.open { attempts.add(it); false })
        assertEquals(routes.toList(), attempts)
    }

    @Test fun doesNotChooseAmbiguousOrUntrustedDefault() {
        assertEquals("tv", BluetoothSettingsRoutePolicy.select(listOf("tv", "oem"), "tv"))
        assertEquals("tv", BluetoothSettingsRoutePolicy.select(listOf("tv"), "third-party"))
        assertNull(BluetoothSettingsRoutePolicy.select(listOf("tv", "oem"), "third-party"))
        assertNull(BluetoothSettingsRoutePolicy.select(emptyList<String>(), "third-party"))
    }
}
