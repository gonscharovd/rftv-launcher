package com.rftv.launcher

import java.util.concurrent.atomic.AtomicInteger

/**
 * Monotonic token gate for asynchronous work whose owner can pause or be destroyed.
 * Invalidating a generation makes all previously submitted completions stale.
 */
internal class RequestGeneration {
    private val current = AtomicInteger(0)

    fun next(): Int = current.incrementAndGet()

    fun invalidate(): Int = current.incrementAndGet()

    fun isCurrent(generation: Int): Boolean = current.get() == generation
}
