package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean

class PendingResourceRegistryTest {
    @Test
    fun deliveryTakesOwnershipExactlyOnce() {
        val registry = PendingResourceRegistry<Any>()
        val first = Any()
        assertTrue(registry.registerAll(listOf(first)))
        assertTrue(registry.takeAll(listOf(first)))
        assertFalse(registry.takeAll(listOf(first)))
        assertEquals(0, registry.size())
    }

    @Test
    fun teardownDrainsOnlyResourcesStillAwaitingDelivery() {
        val registry = PendingResourceRegistry<Any>()
        val delivered = Any()
        val pending = Any()
        assertTrue(registry.registerAll(listOf(delivered, pending)))
        assertTrue(registry.takeAll(listOf(delivered)))
        assertEquals(listOf(pending), registry.drain())
        assertTrue(registry.drain().isEmpty())
    }

    @Test
    fun duplicateRegistrationCannotCreateTwoOwners() {
        val registry = PendingResourceRegistry<Any>()
        val resource = Any()
        assertTrue(registry.registerAll(listOf(resource)))
        assertFalse(registry.registerAll(listOf(resource)))
        assertEquals(1, registry.size())
    }

    @Test
    fun deliveryAndTeardownCannotBothClaimTheSameResource() {
        val registry = PendingResourceRegistry<Any>()
        val resource = Any()
        assertTrue(registry.registerAll(listOf(resource)))

        val start = CountDownLatch(1)
        val deliveryWon = AtomicBoolean(false)
        val teardownWon = AtomicBoolean(false)
        val delivery = Thread {
            start.await()
            deliveryWon.set(registry.takeAll(listOf(resource)))
        }
        val teardown = Thread {
            start.await()
            teardownWon.set(registry.drain().isNotEmpty())
        }

        delivery.start()
        teardown.start()
        start.countDown()
        delivery.join()
        teardown.join()

        assertNotEquals(deliveryWon.get(), teardownWon.get())
        assertEquals(0, registry.size())
    }
}
