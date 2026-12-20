package com.rftv.launcher

import java.util.concurrent.locks.ReentrantLock

/**
 * Serializes refreshes for a shared repository without owning a worker thread.
 * Interruptible acquisition lets a cancelled caller leave without starting I/O.
 */
internal class RequestExecutionGate {
    private val lock = ReentrantLock()

    fun <T> run(block: () -> T): T {
        lock.lockInterruptibly()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}
