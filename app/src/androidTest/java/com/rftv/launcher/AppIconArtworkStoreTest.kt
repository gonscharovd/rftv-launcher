package com.rftv.launcher

import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor

/** Store-level tests use the installed test target's real icon and an isolated worker queue. */
class AppIconArtworkStoreTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun coalescingSizeInvalidationAndLifecyclePreserveCacheOwnership() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        val store = AppIconArtworkStore(Executor { queue.add(it) }, Handler(Looper.getMainLooper()),
            context.packageManager, ownerAlive = { true }, findFallback = { null })
        val id = context.packageName
        val decoded = mutableListOf<Int>()
        store.beforeDecodeForTest = { pkg, size ->
            assertEquals(id, pkg)
            decoded.add(size)
        }
        try {
            instrumentation.runOnMainSync {
                store.load(id, ImageView(context), 36)
                store.load(id, ImageView(context), 36)
                store.load(id, ImageView(context), 72)
                assertEquals(2, queue.size)
                store.invalidate(id)
                store.load(id, ImageView(context), 36)
                assertEquals(3, queue.size)
            }
            while (true) (queue.poll() ?: break).run()
            instrumentation.waitForIdleSync()
            assertEquals(listOf(36), decoded)
            instrumentation.runOnMainSync {
                val cached = ImageView(context)
                store.load(id, cached, 36)
                val bitmap = (cached.drawable as BitmapDrawable).bitmap
                assertEquals(36, bitmap.width)
                assertEquals(36, bitmap.height)
                assertTrue(queue.isEmpty())
                store.load(id, ImageView(context), 72)
                assertEquals(1, queue.size)
                store.cancelPending()
                // A scale change cancels delivery, not the already cached smaller size.
                val reused = ImageView(context)
                store.load(id, reused, 36)
                assertSame(bitmap, (reused.drawable as BitmapDrawable).bitmap)
                store.evictCache()
                assertFalse(bitmap.isRecycled)
                store.load(id, ImageView(context), 36)
                assertEquals(2, queue.size)
                store.close()
                store.load(id, ImageView(context), 36)
                assertEquals(2, queue.size)
            }
            while (true) (queue.poll() ?: break).run()
            instrumentation.waitForIdleSync()
            assertEquals(listOf(36), decoded)
        } finally {
            store.close()
        }
    }
}
