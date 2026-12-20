package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardRefreshPolicyTest {
    @Test
    fun freshSourcesAreNotScheduledAgainWhenAnotherSourceExpires() {
        val plan = DashboardRefreshPolicy.create(
            force = false,
            weatherFresh = true,
            ratesFresh = true,
            russiaFresh = false,
            worldFresh = true
        )

        assertFalse(plan.weather)
        assertFalse(plan.rates)
        assertTrue(plan.russia)
        assertFalse(plan.world)
        assertTrue(plan.any)
    }

    @Test
    fun missingSourcesAreScheduledIndividually() {
        val plan = DashboardRefreshPolicy.create(
            force = false,
            weatherFresh = false,
            ratesFresh = true,
            russiaFresh = false,
            worldFresh = true
        )

        assertTrue(plan.weather)
        assertFalse(plan.rates)
        assertTrue(plan.russia)
        assertFalse(plan.world)
    }

    @Test
    fun forcedRefreshSchedulesEverySource() {
        val plan = DashboardRefreshPolicy.create(
            force = true,
            weatherFresh = true,
            ratesFresh = true,
            russiaFresh = true,
            worldFresh = true
        )

        assertTrue(plan.weather)
        assertTrue(plan.rates)
        assertTrue(plan.russia)
        assertTrue(plan.world)
        assertTrue(plan.any)
    }

    @Test
    fun allFreshSourcesProduceNoWork() {
        val plan = DashboardRefreshPolicy.create(
            force = false,
            weatherFresh = true,
            ratesFresh = true,
            russiaFresh = true,
            worldFresh = true
        )

        assertFalse(plan.any)
    }
}
