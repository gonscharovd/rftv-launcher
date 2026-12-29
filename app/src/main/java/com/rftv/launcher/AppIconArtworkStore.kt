package com.rftv.launcher

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.util.LruCache
import android.widget.ImageView
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

/** Owns the size-keyed raster cache and coalesced weak-target delivery, not the shared executor. */
internal class AppIconArtworkStore(
    private val executor: Executor,
    private val handler: Handler,
    private val packageManager: PackageManager,
    private val ownerAlive: () -> Boolean,
    private val findFallback: (String) -> ImageView?
) {
    private data class Key(val packageId: String, val pixels: Int) {
        val imageTag: String get() = "rftv-app-icon:$packageId@${pixels}px"
    }
    private class Request {
        // Access only under lock; do not retain old overlay/catalog views during decoding.
        val targets = mutableListOf<WeakReference<ImageView>>()
    }
    private val cache = object : LruCache<Key, Bitmap>(4 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val requests = ConcurrentHashMap<Key, Request>()
    private val lock = Any()
    @Volatile private var closed = false
    @Volatile internal var beforeDecodeForTest: ((String, Int) -> Unit)? = null

    fun invalidate(packageId: String) = synchronized(lock) {
        cache.snapshot().keys.filter { it.packageId == packageId }.forEach { cache.remove(it) }
        requests.keys.filter { it.packageId == packageId }.forEach { requests.remove(it) }
    }

    // Existing attached icons own the backing bitmap; never recycle a delivered/cached raster.
    fun evictCache() = synchronized(lock) { cache.evictAll() }
    fun cancelPending() = synchronized(lock) { requests.clear() }
    fun close() = synchronized(lock) {
        closed = true
        requests.clear()
        cache.evictAll()
    }
    private fun alive() = !closed && ownerAlive()

    fun load(packageId: String, target: ImageView, pixels: Int) {
        val size = pixels.coerceAtLeast(1)
        val key = Key(packageId, size)
        val imageTag = key.imageTag
        target.tag = imageTag
        val token = synchronized(lock) {
            if (!alive()) return
            val cached = cache.get(key)
            if (cached != null && !cached.isRecycled) {
                target.setImageBitmap(cached)
                return
            }
            val pending = requests[key]
            if (pending != null) {
                pending.targets.removeAll { it.get() == null }
                if (pending.targets.none { it.get() === target }) pending.targets.add(WeakReference(target))
                return
            }
            Request().also {
                it.targets.add(WeakReference(target))
                requests[key] = it
            }
        }
        try {
            executor.execute {
                if (!alive() || requests[key] !== token) return@execute
                val bitmap = try {
                    beforeDecodeForTest?.invoke(packageId, size)
                    val drawable = packageManager.getApplicationIcon(packageId)
                    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { output ->
                        val canvas = Canvas(output)
                        drawable.setBounds(0, 0, size, size)
                        drawable.draw(canvas)
                    }
                } catch (_: Exception) {
                    null
                }
                if (bitmap == null) {
                    requests.remove(key, token)
                    return@execute
                }
                val accepted = synchronized(lock) {
                    if (!alive() || requests[key] !== token) false
                    else {
                        cache.put(key, bitmap)
                        true
                    }
                }
                if (!accepted) {
                    if (!bitmap.isRecycled) bitmap.recycle()
                    requests.remove(key, token)
                    return@execute
                }
                val posted = handler.post {
                    val targets = synchronized(lock) {
                        if (!alive() || bitmap.isRecycled || requests[key] !== token) {
                            requests.remove(key, token)
                            return@post
                        }
                        requests.remove(key, token)
                        token.targets.mapNotNull { it.get() }
                    }
                    var delivered = false
                    targets.forEach { image ->
                        if (image.isAttachedToWindow && image.tag == imageTag) {
                            image.setImageBitmap(bitmap)
                            delivered = true
                        }
                    }
                    if (!delivered) findFallback(imageTag)
                        ?.takeIf { it.isAttachedToWindow }?.setImageBitmap(bitmap)
                }
                if (!posted) requests.remove(key, token)
            }
        } catch (_: RejectedExecutionException) {
            requests.remove(key, token)
        }
    }
}
