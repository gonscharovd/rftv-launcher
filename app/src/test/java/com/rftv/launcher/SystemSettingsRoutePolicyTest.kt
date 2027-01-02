package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class SystemSettingsRoutePolicyTest {
    @Test fun wifiUsesDirectBeforeFallbackAndStopsAtFirstSuccess() {
        val seen = mutableListOf<SystemSettingsRoutePolicy.Route>()
        val result = SystemSettingsRoutePolicy.open(true) {
            seen.add(it); it == SystemSettingsRoutePolicy.Route.WIRELESS
        }
        assertEquals(SystemSettingsRoutePolicy.Result.FALLBACK, result)
        assertEquals(listOf(SystemSettingsRoutePolicy.Route.WIFI, SystemSettingsRoutePolicy.Route.WIRELESS), seen)
    }

    @Test fun wifiFallsBackToGeneralOrReportsUnavailable() {
        val seen = mutableListOf<SystemSettingsRoutePolicy.Route>()
        assertEquals(SystemSettingsRoutePolicy.Result.FALLBACK, SystemSettingsRoutePolicy.open(true) {
            seen.add(it); it == SystemSettingsRoutePolicy.Route.GENERAL
        })
        assertEquals(SystemSettingsRoutePolicy.Route.entries.toList(), seen)
        assertEquals(SystemSettingsRoutePolicy.Result.UNAVAILABLE, SystemSettingsRoutePolicy.open(true) { false })
    }

    @Test fun generalSettingsDoesNotTryUnrelatedActions() {
        val seen = mutableListOf<SystemSettingsRoutePolicy.Route>()
        assertEquals(SystemSettingsRoutePolicy.Result.DIRECT, SystemSettingsRoutePolicy.open(false) {
            seen.add(it); true
        })
        assertEquals(listOf(SystemSettingsRoutePolicy.Route.GENERAL), seen)
        assertEquals(SystemSettingsRoutePolicy.Result.UNAVAILABLE, SystemSettingsRoutePolicy.open(false) { false })
    }

    @Test fun onlyVerifiedDefaultOrUniqueCandidateIsSelected() {
        assertEquals("a", SystemSettingsRoutePolicy.select(listOf("a", "b"), "a"))
        assertEquals("a", SystemSettingsRoutePolicy.select(listOf("a"), "stub"))
        assertNull(SystemSettingsRoutePolicy.select(listOf("a", "b"), "stub"))
        assertNull(SystemSettingsRoutePolicy.select(emptyList<String>(), "stub"))
    }
}
