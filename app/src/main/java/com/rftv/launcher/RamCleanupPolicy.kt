package com.rftv.launcher

/** Report actual available-memory movement, not an estimated amount of killed apps. */
internal object RamCleanupPolicy {
    enum class Outcome { COMPLETED, NO_ACCESS, FAILED }
    data class Memory(val totalBytes: Long, val availableBytes: Long) {
        val hasValidMeasurement: Boolean get() = totalBytes > 0L && availableBytes in 0L..totalBytes
        val usedBytes: Long get() = (totalBytes.coerceAtLeast(0L) - availableBytes.coerceIn(0L, totalBytes.coerceAtLeast(0L)))
        val usedPercent: Int get() = if (totalBytes > 0L) (usedBytes.toDouble() * 100.0 / totalBytes).toInt().coerceIn(0, 100) else 0
    }
    data class Result(val outcome: Outcome, val before: Memory?, val after: Memory?) {
        val deltaBytes: Long? get() = if (outcome == Outcome.COMPLETED && before != null && after != null &&
            before.hasValidMeasurement && after.hasValidMeasurement && before.totalBytes == after.totalBytes)
            after.availableBytes - before.availableBytes else null
    }

    fun run(readMemory: () -> Memory, clean: () -> Outcome, settle: () -> Unit): Result {
        val before = runCatching(readMemory).getOrNull()
        val outcome = runCatching(clean).getOrDefault(Outcome.FAILED)
        if (outcome == Outcome.COMPLETED) {
            try { settle() } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return Result(outcome, before, null)
            }
        }
        return Result(outcome, before, runCatching(readMemory).getOrNull())
    }
}
