package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ScreensaverSessionTest {
    @Test
    fun manualAndSystemSessionsCannotOverlap() {
        ScreensaverSession.release()
        assertTrue(ScreensaverSession.tryAcquire())
        assertFalse(ScreensaverSession.tryAcquire())
        ScreensaverSession.release()
        assertTrue(ScreensaverSession.tryAcquire())
        ScreensaverSession.release()
    }
    @Test
    fun concurrentAcquisitionHasExactlyOneOwner() {
        ScreensaverSession.release()
        val workerCount = 8
        val ready = CountDownLatch(workerCount)
        val start = CountDownLatch(1)
        val winners = AtomicInteger()
        val workers = (0 until workerCount).map {
            Thread {
                ready.countDown()
                if (start.await(2, TimeUnit.SECONDS) && ScreensaverSession.tryAcquire()) {
                    winners.incrementAndGet()
                }
            }.apply { start() }
        }

        try {
            assertTrue(ready.await(2, TimeUnit.SECONDS))
            start.countDown()
            workers.forEach { it.join(2_000) }
            assertEquals(1, winners.get())
        } finally {
            start.countDown()
            workers.forEach { it.join(2_000) }
            ScreensaverSession.release()
        }
    }

}
