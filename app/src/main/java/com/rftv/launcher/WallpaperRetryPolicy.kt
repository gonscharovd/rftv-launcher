package com.rftv.launcher

/**
 * Per-key bounded retry state. UI callers pass monotonic elapsedRealtime so clock
 * and timezone changes cannot bypass cooldown. A successful load or explicit
 * selection resets the sequence; idle clock ticks do not.
 */
internal class WallpaperRetryPolicy {
    private data class Failure(val count: Int, val retryAt: Long)
    private val failures = mutableMapOf<String, Failure>()
    private val delays = longArrayOf(30_000L, 120_000L, 300_000L)

    fun canAttempt(key: String, now: Long): Boolean {
        val failure = failures[key] ?: return true
        return failure.count <= delays.size && now >= failure.retryAt
    }

    fun recordFailure(key: String, now: Long) {
        val count = ((failures[key]?.count ?: 0) + 1).coerceAtMost(delays.size + 1)
        val retryAt = if (count <= delays.size) now + delays[count - 1] else Long.MAX_VALUE
        failures[key] = Failure(count, retryAt)
    }

    fun isExhausted(key: String): Boolean = (failures[key]?.count ?: 0) > delays.size
    fun recordSuccess(key: String) = reset(key)
    fun reset(key: String) { failures.remove(key) }
}
