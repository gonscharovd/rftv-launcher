package com.rftv.launcher

import java.util.concurrent.Callable
import java.util.concurrent.Executor
import java.util.concurrent.FutureTask
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor

internal class LatestRequestTask<T>(
    private val worker: ThreadPoolExecutor,
    private val callbackExecutor: Executor
) {
    private val lock = Any()
    private var generation = 0L
    private var latestTask: FutureTask<Unit>? = null
    private var closed = false

    fun submit(
        load: () -> T,
        onResult: (T) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ): Long = synchronized(lock) {
        if (closed) return@synchronized generation
        generation += 1
        val requestGeneration = generation

        latestTask?.let { previous ->
            latestTask = null
            previous.cancel(true)
            worker.remove(previous)
        }

        val next = object : FutureTask<Unit>(Callable {
            try {
                val result = load()
                if (Thread.currentThread().isInterrupted) return@Callable
                callbackExecutor.execute {
                    if (isCurrent(requestGeneration)) onResult(result)
                }
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (error: Exception) {
                if (!Thread.currentThread().isInterrupted) {
                    callbackExecutor.execute {
                        if (isCurrent(requestGeneration)) onFailure(error)
                    }
                }
            }
        }) {
            override fun done() {
                synchronized(lock) {
                    if (latestTask === this) latestTask = null
                }
            }
        }

        latestTask = next
        try {
            worker.execute(next)
        } catch (_: RejectedExecutionException) {
            next.cancel(false)
        }
        requestGeneration
    }

    fun cancel() {
        synchronized(lock) {
            generation += 1
            latestTask?.let { pending ->
                latestTask = null
                pending.cancel(true)
                worker.remove(pending)
            }
        }
    }

    fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            generation += 1
            latestTask?.let { pending ->
                latestTask = null
                pending.cancel(true)
                worker.remove(pending)
            }
        }
    }

    private fun isCurrent(requestGeneration: Long): Boolean =
        synchronized(lock) { !closed && generation == requestGeneration }
}
