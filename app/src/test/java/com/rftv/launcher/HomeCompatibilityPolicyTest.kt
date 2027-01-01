package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class HomeCompatibilityPolicyTest {
    private val stock = HomeCompatibilityPolicy.Component("stock.android.tv", "stock.android.tv.HomeActivity")
    @Test fun resolvedStockOrSingleCandidateWithoutGuessing() {
        val other = stock.copy(packageName = "other.system", className = "other.system.Home")
        assertEquals(stock, HomeCompatibilityPolicy.choose(listOf(stock, other), stock))
        assertEquals(stock, HomeCompatibilityPolicy.choose(listOf(stock), null))
        assertNull(HomeCompatibilityPolicy.choose(listOf(stock, other), null))
        assertNull(HomeCompatibilityPolicy.choose(emptyList(), stock))
    }
    @Test fun onlyExactSelectedWindowWhenArmed() {
        assertTrue(HomeCompatibilityPolicy.matches(stock, stock, true, true, 200))
        assertFalse(HomeCompatibilityPolicy.matches(null, stock, true, true, 200))
        assertFalse(HomeCompatibilityPolicy.matches(stock, stock.copy(className = "stock.android.tv.Settings"), true, true, 200))
        assertFalse(HomeCompatibilityPolicy.matches(stock, stock, false, true, 200))
        assertFalse(HomeCompatibilityPolicy.matches(stock, stock, true, false, 200))
        assertFalse(HomeCompatibilityPolicy.matches(stock, stock, true, true, 2001))
    }

    @Test fun unsafeOrSharedHomesAreNotCandidates() {
        assertTrue(HomeCompatibilityPolicy.eligible(stock, "rftv", true, false))
        assertFalse(HomeCompatibilityPolicy.eligible(stock, "rftv", false, false))
        assertFalse(HomeCompatibilityPolicy.eligible(stock, "rftv", true, true))
        assertFalse(HomeCompatibilityPolicy.eligible(stock, stock.packageName, true, false))
        assertFalse(HomeCompatibilityPolicy.eligible(stock.copy(className = "vendor.FallbackHome"), "rftv", true, false))
    }

    @Test fun duplicateEventsIgnoredAndLoopStops() {
        val gate = HomeCompatibilityPolicy.RateLimit()
        assertEquals(HomeCompatibilityPolicy.RateLimit.Decision.REDIRECT, gate.decide(1000))
        assertEquals(HomeCompatibilityPolicy.RateLimit.Decision.IGNORE, gate.decide(1100))
        assertEquals(HomeCompatibilityPolicy.RateLimit.Decision.REDIRECT, gate.decide(3000))
        assertEquals(HomeCompatibilityPolicy.RateLimit.Decision.REDIRECT, gate.decide(5000))
        assertEquals(HomeCompatibilityPolicy.RateLimit.Decision.STOP, gate.decide(7000))
        assertEquals(HomeCompatibilityPolicy.RateLimit.Decision.REDIRECT, gate.decide(30000))
    }
}
