package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LatestTaskSlotTest {
    @Test
    fun replacingQueuedTaskDiscardsItsInputAndRunsOnlyLatestTask() {
        val executor = newExecutor()
        val slot = LatestTaskSlot(executor)
        val blockerStarted = CountDownLatch(1)
        val releaseBlocker = CountDownLatch(1)
        val staleRan = AtomicInteger()
        val staleInputReleased = AtomicInteger()
        val latestRan = CountDownLatch(1)
        val latestInputReleased = AtomicInteger()

        try {
            executor.execute {
                blockerStarted.countDown()
                releaseBlocker.await()
            }
            assertTrue(blockerStarted.await(2, TimeUnit.SECONDS))

            slot.submit(
                onDiscardBeforeStart = { staleInputReleased.incrementAndGet() }
            ) {
                staleRan.incrementAndGet()
            }
            slot.submit(
                onDiscardBeforeStart = { latestInputReleased.incrementAndGet() }
            ) {
                latestRan.countDown()
            }

            assertEquals(1, staleInputReleased.get())
            releaseBlocker.countDown()
            assertTrue(latestRan.await(2, TimeUnit.SECONDS))
            assertEquals(0, staleRan.get())
            assertEquals(0, latestInputReleased.get())
        } finally {
            releaseBlocker.countDown()
            slot.cancel()
            executor.shutdownNow()
            executor.awaitTermination(2, TimeUnit.SECONDS)
        }
    }

    @Test
    fun cancellingRunningTaskInterruptsWorkerButDoesNotReleaseWorkerOwnedInputEarly() {
        val executor = newExecutor()
        val slot = LatestTaskSlot(executor)
        val taskStarted = CountDownLatch(1)
        val taskInterrupted = CountDownLatch(1)
        val allowWorkerToExit = CountDownLatch(1)
        val workerCleanup = CountDownLatch(1)
        val cancelReturned = CountDownLatch(1)
        val discardedBeforeStart = AtomicInteger()

        try {
            slot.submit(
                onDiscardBeforeStart = { discardedBeforeStart.incrementAndGet() }
            ) {
                taskStarted.countDown()
                try {
                    CountDownLatch(1).await()
                } catch (_: InterruptedException) {
                    taskInterrupted.countDown()
                    allowWorkerToExit.await(2, TimeUnit.SECONDS)
                } finally {
                    workerCleanup.countDown()
                }
            }

            assertTrue(taskStarted.await(2, TimeUnit.SECONDS))
            Thread {
                slot.cancel()
                cancelReturned.countDown()
            }.start()

            assertTrue(cancelReturned.await(2, TimeUnit.SECONDS))
            assertTrue(taskInterrupted.await(2, TimeUnit.SECONDS))
            assertEquals(1L, workerCleanup.count)
            allowWorkerToExit.countDown()
            assertTrue(workerCleanup.await(2, TimeUnit.SECONDS))
            assertEquals(0, discardedBeforeStart.get())
        } finally {
            slot.cancel()
            executor.shutdownNow()
            executor.awaitTermination(2, TimeUnit.SECONDS)
        }
    }

    @Test
    fun cancellingQueuedTaskReleasesItsInputExactlyOnceAndPreventsExecution() {
        val executor = newExecutor()
        val slot = LatestTaskSlot(executor)
        val blockerStarted = CountDownLatch(1)
        val releaseBlocker = CountDownLatch(1)
        val blockerFinished = CountDownLatch(1)
        val taskRan = AtomicInteger()
        val inputReleased = AtomicInteger()

        try {
            executor.execute {
                blockerStarted.countDown()
                try {
                    releaseBlocker.await()
                } finally {
                    blockerFinished.countDown()
                }
            }
            assertTrue(blockerStarted.await(2, TimeUnit.SECONDS))

            slot.submit(
                onDiscardBeforeStart = { inputReleased.incrementAndGet() }
            ) {
                taskRan.incrementAndGet()
            }
            slot.cancel()
            assertEquals(1, inputReleased.get())

            releaseBlocker.countDown()
            assertTrue(blockerFinished.await(2, TimeUnit.SECONDS))
            assertTrue(executor.queue.isEmpty())
            assertEquals(0, taskRan.get())
            assertEquals(1, inputReleased.get())
        } finally {
            releaseBlocker.countDown()
            slot.cancel()
            executor.shutdownNow()
            executor.awaitTermination(2, TimeUnit.SECONDS)
        }
    }

    @Test
    fun replacingRunningTaskInvokesItsCancellationHookExactlyOnce() {
        val executor = newExecutor()
        val slot = LatestTaskSlot(executor)
        val started = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        val releaseWorker = CountDownLatch(1)
        val cancelled = AtomicInteger()
        val latestRan = CountDownLatch(1)
        try {
            slot.submit(onDiscardBeforeStart = {}, onCancel = { cancelled.incrementAndGet() }) {
                started.countDown()
                try {
                    CountDownLatch(1).await()
                } catch (_: InterruptedException) {
                    interrupted.countDown()
                    releaseWorker.await(2, TimeUnit.SECONDS)
                }
            }
            assertTrue(started.await(2, TimeUnit.SECONDS))
            slot.submit(onDiscardBeforeStart = {}) { latestRan.countDown() }
            assertTrue(interrupted.await(2, TimeUnit.SECONDS))
            assertEquals(1, cancelled.get())
            releaseWorker.countDown()
            assertTrue(latestRan.await(2, TimeUnit.SECONDS))
            slot.cancel()
            assertEquals(1, cancelled.get())
        } finally {
            releaseWorker.countDown()
            slot.cancel()
            executor.shutdownNow()
            executor.awaitTermination(2, TimeUnit.SECONDS)
        }
    }

    private fun newExecutor() = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()
    )
}
