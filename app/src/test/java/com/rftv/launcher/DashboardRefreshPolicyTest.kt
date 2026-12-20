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


class RequestExecutionGateTest {
    @Test
    fun concurrentRefreshCallersRecheckCacheInsideSerializedSection() {
        val gate = RequestExecutionGate()
        val executor = java.util.concurrent.Executors.newFixedThreadPool(2)
        val start = java.util.concurrent.CountDownLatch(1)
        val firstRefreshStarted = java.util.concurrent.CountDownLatch(1)
        val finishFirstRefresh = java.util.concurrent.CountDownLatch(1)
        val cached = java.util.concurrent.atomic.AtomicBoolean(false)
        val networkCalls = java.util.concurrent.atomic.AtomicInteger()

        try {
            val first = executor.submit {
                start.await()
                gate.run {
                    if (!cached.get()) {
                        networkCalls.incrementAndGet()
                        firstRefreshStarted.countDown()
                        finishFirstRefresh.await()
                        cached.set(true)
                    }
                }
            }
            val second = executor.submit {
                start.await()
                gate.run {
                    if (!cached.get()) {
                        networkCalls.incrementAndGet()
                        cached.set(true)
                    }
                }
            }

            start.countDown()
            assertTrue(firstRefreshStarted.await(2, java.util.concurrent.TimeUnit.SECONDS))
            finishFirstRefresh.countDown()
            first.get(2, java.util.concurrent.TimeUnit.SECONDS)
            second.get(2, java.util.concurrent.TimeUnit.SECONDS)

            assertEquals(1, networkCalls.get())
            assertTrue(cached.get())
        } finally {
            finishFirstRefresh.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun cancelledWaiterDoesNotEnterRefreshBlock() {
        val gate = RequestExecutionGate()
        val attempted = java.util.concurrent.CountDownLatch(1)
        val entered = java.util.concurrent.atomic.AtomicBoolean(false)
        val interrupted = java.util.concurrent.atomic.AtomicBoolean(false)
        lateinit var waiter: Thread

        gate.run {
            waiter = Thread {
                attempted.countDown()
                try {
                    gate.run { entered.set(true) }
                } catch (_: InterruptedException) {
                    interrupted.set(true)
                }
            }
            waiter.start()
            assertTrue(attempted.await(2, java.util.concurrent.TimeUnit.SECONDS))
            waiter.interrupt()
            waiter.join(2_000)
        }

        assertFalse(waiter.isAlive)
        assertTrue(interrupted.get())
        assertFalse(entered.get())
    }
}
