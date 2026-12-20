package com.rftv.launcher

import java.util.Collections
import java.util.IdentityHashMap

/**
 * Tracks resources transferred to asynchronous delivery callbacks.
 * The callback takes ownership with takeAll; lifecycle teardown takes all remaining
 * resources with drain.
 */
internal class PendingResourceRegistry<T : Any> {
    private val lock = Any()
    private val pending = Collections.newSetFromMap(IdentityHashMap<T, Boolean>())

    fun registerAll(resources: Collection<T>): Boolean = synchronized(lock) {
        if (resources.any { it in pending }) return@synchronized false
        pending.addAll(resources)
        true
    }

    fun takeAll(resources: Collection<T>): Boolean = synchronized(lock) {
        if (!resources.all { it in pending }) return@synchronized false
        resources.forEach(pending::remove)
        true
    }

    fun drain(): List<T> = synchronized(lock) {
        pending.toList().also { pending.clear() }
    }

    fun size(): Int = synchronized(lock) { pending.size }
}
