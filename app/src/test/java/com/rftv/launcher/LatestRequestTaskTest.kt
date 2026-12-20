package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class LatestRequestTaskTest {
    @Test
    fun loadsOnWorkerAndDeliversResultThroughCallbackExecutor() {
        val worker = newExecutor(1)
        val callbackQueue = LinkedBlockingQueue<Runnable>()
        val task = LatestRequestTask<String>(worker, Executor { callbackQueue.put(it) })
        val caller = Thread.currentThread()
        val loadThread = AtomicReference<Thread>()
        val delivered = AtomicReference<String>()
        try {
            task.submit(
                load = { loadThread.set(Thread.currentThread()); "ready" },
                onResult = { delivered.set(it) }
            )
            val callback = callbackQueue.poll(2, TimeUnit.SECONDS)
            assertTrue(callback != null)
            assertTrue(loadThread.get() !== caller)
            callback!!.run()
            assertEquals("ready", delivered.get())
        } finally {
            task.close()
            worker.shutdownNow()
        }
    }

    @Test
    fun replacingQueuedRequestCancelsOldWorkAndRunsOnlyLatest() {
        val worker = newExecutor(1)
        val blockerStarted = CountDownLatch(1)
        val releaseBlocker = CountDownLatch(1)
        val delivered = AtomicReference<String>()
        val task = LatestRequestTask<String>(worker, Executor { it.run() })
        try {
            worker.execute {
                blockerStarted.countDown()
                releaseBlocker.await()
            }
            assertTrue(blockerStarted.await(2, TimeUnit.SECONDS))
            task.submit({ "stale" }, { delivered.set(it) })
            task.submit({ "latest" }, { delivered.set(it) })
            releaseBlocker.countDown()
            awaitValue(delivered, "latest")
            assertEquals("latest", delivered.get())
        } finally {
            releaseBlocker.countDown()
            task.close()
            worker.shutdownNow()
        }
    }

    @Test
    fun alreadyQueuedStaleCallbackCannotOverwriteNewerResult() {
        val worker = newExecutor(2)
        val callbacks = LinkedBlockingQueue<Runnable>()
        val task = LatestRequestTask<String>(worker, Executor { callbacks.put(it) })
        val delivered = AtomicReference<String>()
        try {
            task.submit({ "old" }, { delivered.set(it) })
            val oldCallback = callbacks.poll(2, TimeUnit.SECONDS)
            assertTrue(oldCallback != null)
            task.submit({ "new" }, { delivered.set(it) })
            val newCallback = callbacks.poll(2, TimeUnit.SECONDS)
            assertTrue(newCallback != null)
            oldCallback!!.run()
            assertEquals(null, delivered.get())
            newCallback!!.run()
            assertEquals("new", delivered.get())
        } finally {
            task.close()
            worker.shutdownNow()
        }
    }

    @Test
    fun failureIsDeliveredWithoutReplacingTheExistingUiState() {
        val worker = newExecutor(1)
        val task = LatestRequestTask<String>(worker, Executor { it.run() })
        val failure = AtomicReference<Exception>()
        try {
            task.submit(
                load = { throw IllegalStateException("PackageManager unavailable") },
                onResult = { error("Unexpected result") },
                onFailure = { failure.set(it) }
            )
            awaitCondition { failure.get() != null }
            assertEquals("PackageManager unavailable", failure.get().message)
        } finally {
            task.close()
            worker.shutdownNow()
        }
    }

    @Test
    fun closeInterruptsRunningWorkAndSuppressesDelivery() {
        val worker = newExecutor(1)
        val started = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        val delivered = AtomicInteger()
        val task = LatestRequestTask<String>(worker, Executor { it.run() })
        try {
            task.submit(
                load = {
                    started.countDown()
                    try {
                        CountDownLatch(1).await()
                    } catch (_: InterruptedException) {
                        interrupted.countDown()
                        throw InterruptedException("cancelled")
                    }
                    "late"
                },
                onResult = { delivered.incrementAndGet() }
            )
            assertTrue(started.await(2, TimeUnit.SECONDS))
            task.close()
            assertTrue(interrupted.await(2, TimeUnit.SECONDS))
            assertEquals(0, delivered.get())
        } finally {
            task.close()
            worker.shutdownNow()
        }
    }

    @Test
    fun submitDoesNotWaitForSlowPackageInventory() {
        val worker = newExecutor(1)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val task = LatestRequestTask<String>(worker, Executor { it.run() })
        val submitReturned = CountDownLatch(1)
        try {
            Thread {
                task.submit(
                    load = { started.countDown(); release.await(); "done" },
                    onResult = {}
                )
                submitReturned.countDown()
            }.start()
            assertTrue("submit must return while PackageManager work is still running", submitReturned.await(1, TimeUnit.SECONDS))
            assertTrue(started.await(2, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            task.close()
            worker.shutdownNow()
        }
    }

    private fun newExecutor(threads: Int) = ThreadPoolExecutor(
        threads, threads, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()
    )

    private fun awaitValue(value: AtomicReference<String>, expected: String) {
        awaitCondition { value.get() == expected }
    }

    private fun awaitCondition(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue(condition())
    }
}
