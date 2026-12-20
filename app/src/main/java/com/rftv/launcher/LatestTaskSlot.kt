package com.rftv.launcher

import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps at most one queued task per visual target on a shared executor.
 *
 * A task claims its input resources only when its callable actually starts. If it is
 * cancelled while still queued, [onDiscardBeforeStart] releases those resources. If it
 * has started, the task itself remains responsible for cleanup in its own finally block.
 */
internal class LatestTaskSlot(private val executor: ThreadPoolExecutor) {
    private val lock = Any()
    private var latestTask: FutureTask<Unit>? = null
    private var latestOnCancel: (() -> Unit)? = null

    fun submit(
        onDiscardBeforeStart: () -> Unit,
        onCancel: () -> Unit = {},
        task: () -> Unit
    ) {
        val ownsInput = AtomicBoolean(false)
        val next = object : FutureTask<Unit>(Callable {
            if (ownsInput.compareAndSet(false, true)) task()
        }) {
            override fun done() {
                try {
                    if (isCancelled && ownsInput.compareAndSet(false, true)) {
                        onDiscardBeforeStart()
                    }
                } finally {
                    synchronized(lock) {
                        if (latestTask === this) {
                            latestTask = null
                            latestOnCancel = null
                        }
                    }
                }
            }
        }

        synchronized(lock) {
            latestTask?.let { previous ->
                val previousOnCancel = latestOnCancel
                latestTask = null
                latestOnCancel = null
                if (previous.cancel(true)) {
                    executor.remove(previous)
                    previousOnCancel?.invoke()
                }
            }
            latestTask = next
            latestOnCancel = onCancel
            try {
                executor.execute(next)
            } catch (_: RejectedExecutionException) {
                // Cancellation invokes done(), which releases an input not yet claimed.
                next.cancel(false)
            }
        }
    }

    fun cancel() {
        synchronized(lock) {
            val pending = latestTask
            val onCancel = latestOnCancel
            latestTask = null
            latestOnCancel = null
            if (pending != null && pending.cancel(true)) {
                executor.remove(pending)
                onCancel?.invoke()
            }
        }
    }
}
