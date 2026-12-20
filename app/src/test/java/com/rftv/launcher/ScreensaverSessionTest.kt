package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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
        val workers = Executors.newFixedThreadPool(workerCount)

        try {
            val attempts = (0 until workerCount).map {
                workers.submit<Boolean> {
                    ready.countDown()
                    start.await()
                    ScreensaverSession.tryAcquire()
                }
            }
            assertTrue(ready.await(2, TimeUnit.SECONDS))
            start.countDown()
            val winners = attempts.count { it.get(2, TimeUnit.SECONDS) }
            assertEquals(1, winners)
        } finally {
            start.countDown()
            workers.shutdownNow()
            workers.awaitTermination(2, TimeUnit.SECONDS)
            ScreensaverSession.release()
        }
    }
}
