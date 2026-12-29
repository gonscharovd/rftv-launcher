package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

/** Exercise the real packaged image and cache boundary without a network or preferences. */
class WallpaperImageStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun bundledImageRestoresToCacheAndBothDecodeProfilesAreBounded() {
        val dir = File(context.cacheDir, "wallpaper-store-test-${UUID.randomUUID()}")
        check(dir.mkdir())
        val full = File(dir, WallpaperImageUrls.cacheFileName(false, 0, false))
        val partial = File(dir, full.name + ".asset.part")
        val store = WallpaperImageStore(context.assets, dir, thumbnail = false)
        val picker = WallpaperImageStore(context.assets, dir, thumbnail = true)
        try {
            assertTrue(store.restoreBundledWallpaper(full, false, 0))
            assertTrue(full.length() > 10_000L)
            assertFalse(partial.exists())
            val wallpaper = checkNotNull(store.fetch(full, "invalid-cached-url", 1L, 2))
            try {
                assertTrue(WallpaperDecodePolicy.fits(wallpaper.width.toLong(), wallpaper.height.toLong(),
                    WallpaperDecodePolicy.Target.FULL))
            } finally { wallpaper.recycle() }
            val preview = checkNotNull(picker.decode(full, 4))
            try {
                assertTrue(WallpaperDecodePolicy.fits(preview.width.toLong(), preview.height.toLong(),
                    WallpaperDecodePolicy.Target.THUMBNAIL))
            } finally { preview.recycle() }
            val before = full.readBytes()
            assertFalse(store.restoreBundledWallpaper(full, false, 99999))
            assertArrayEquals(before, full.readBytes())
            assertFalse(partial.exists())
            assertFalse(File(dir, full.name + ".part").exists())
            store.cancelActiveConnection()
        } finally {
            partial.delete()
            full.delete()
            dir.delete()
        }
    }

    @Test
    fun missingAndSmallCacheFilesDoNotDecode() {
        val dir = File(context.cacheDir, "wallpaper-store-test-${UUID.randomUUID()}")
        check(dir.mkdir())
        val file = File(dir, "cache.jpg")
        val store = WallpaperImageStore(context.assets, dir, thumbnail = true)
        try {
            assertNull(store.decode(file, 1))
            file.writeText("not an image")
            assertNull(store.decode(file, 1))
            assertTrue(file.exists())
        } finally {
            file.delete()
            dir.delete()
        }
    }
}
