package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class HomePermissionSettingsRoutePolicyTest {
    @Test fun prefersVerifiedAospScreenAndStopsAfterSuccessfulLaunch() {
        val seen = mutableListOf<HomePermissionSettingsRoutePolicy.Route>()
        val result = HomePermissionSettingsRoutePolicy.open(false) {
            seen.add(it); it == HomePermissionSettingsRoutePolicy.Route.AOSP_TV_ACCESSIBILITY
        }
        assertEquals(HomePermissionSettingsRoutePolicy.Result.ACCESSIBILITY, result)
        assertEquals(listOf(HomePermissionSettingsRoutePolicy.Route.AOSP_TV_ACCESSIBILITY), seen)
    }

    @Test fun standardAccessibilityPrecedesOemIfAospScreenUnavailable() {
        val seen = mutableListOf<HomePermissionSettingsRoutePolicy.Route>()
        val result = HomePermissionSettingsRoutePolicy.open(false) {
            seen.add(it); it == HomePermissionSettingsRoutePolicy.Route.ACCESSIBILITY
        }
        assertEquals(HomePermissionSettingsRoutePolicy.Result.ACCESSIBILITY, result)
        assertEquals(listOf(HomePermissionSettingsRoutePolicy.Route.AOSP_TV_ACCESSIBILITY,
            HomePermissionSettingsRoutePolicy.Route.ACCESSIBILITY), seen)
        assertTrue(HomePermissionSettingsRoutePolicy.manualGuide.contains("на пульте"))
        assertTrue(HomePermissionSettingsRoutePolicy.manualGuide.contains("RFTV — кнопка Home"))
    }

    @Test fun unsupportedDirectRoutesFallBackToSettings() {
        val seen = mutableListOf<HomePermissionSettingsRoutePolicy.Route>()
        val result = HomePermissionSettingsRoutePolicy.open(false) {
            seen.add(it); it == HomePermissionSettingsRoutePolicy.Route.GENERAL_SETTINGS
        }
        assertEquals(HomePermissionSettingsRoutePolicy.Route.entries.toList(), seen)
        assertEquals(HomePermissionSettingsRoutePolicy.Result.GENERAL_SETTINGS, result)
    }

    @Test fun explicitManualFallbackNeverRetriesBrokenDeepLink() {
        val seen = mutableListOf<HomePermissionSettingsRoutePolicy.Route>()
        val result = HomePermissionSettingsRoutePolicy.open(true) { seen.add(it); false }
        assertEquals(listOf(HomePermissionSettingsRoutePolicy.Route.GENERAL_SETTINGS), seen)
        assertEquals(HomePermissionSettingsRoutePolicy.Result.UNAVAILABLE, result)
    }

    @Test fun onlySelectVerifiedDefaultOrUniqueCandidate() {
        assertEquals("a", HomePermissionSettingsRoutePolicy.select(listOf("a", "b"), "a"))
        assertEquals("a", HomePermissionSettingsRoutePolicy.select(listOf("a"), "stub"))
        assertNull(HomePermissionSettingsRoutePolicy.select(listOf("a", "b"), "stub"))
        assertNull(HomePermissionSettingsRoutePolicy.select(emptyList<String>(), "stub"))
    }
}
