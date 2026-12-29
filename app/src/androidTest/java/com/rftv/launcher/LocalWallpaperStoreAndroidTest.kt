package com.rftv.launcher

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalWallpaperStoreAndroidTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun approvedLocalImportIsBoundedOfflineAndNormalizesOrientation() {
        val dir = newDirectory()
        val source = File(dir, "source.jpg")
        try {
            source.writeBytes(photo(320, 180))
            ExifInterface(source.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            val store = LocalWallpaperStore(dir)
            val revision = store.importImage { source.inputStream() }
            assertNotNull(revision)
            assertTrue(revision!!.matches(Regex("[0-9a-f]{64}")))
            assertTrue(source.delete())
            // The input provider and original file are no longer available.
            val rendered = LocalWallpaperStore(dir).decode()
            assertNotNull(rendered)
            try {
                assertEquals(180, rendered!!.width)
                assertEquals(320, rendered.height)
                assertTrue(WallpaperDecodePolicy.fits(rendered.width.toLong(), rendered.height.toLong(),
                    WallpaperDecodePolicy.Target.FULL))
            } finally { rendered?.recycle() }
            assertEquals(listOf("custom-wallpaper.jpg"), dir.listFiles()?.map { it.name }?.sorted())
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun incompleteOversizedInvalidAndDeniedImportsPreserveLastGoodImage() {
        val dir = newDirectory()
        try {
            val store = LocalWallpaperStore(dir, maxInputBytes = 32_768)
            assertNull(store.decode())
            assertNull(store.importImage { "not an image".byteInputStream() })
            assertNull(store.decode())
            assertNotNull(store.importImage { photo(320, 180).inputStream() })
            val saved = File(dir, "custom-wallpaper.jpg")
            val original = saved.readBytes()
            assertNull(store.importImage { ByteArray(32_769).inputStream() })
            assertNull(store.importImage { null })
            assertNull(store.importImage { throw SecurityException("permission revoked") })
            assertNull(store.importImage { "invalid".byteInputStream() })
            assertNull(store.importImage {
                object : java.io.InputStream() {
                    private var first = true
                    override fun read(): Int = throw IOException("fixture")
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        if (!first) throw IOException("provider interrupted")
                        first = false
                        val count = minOf(len, 512)
                        b.fill(42, off, off + count)
                        return count
                    }
                }
            })
            assertArrayEquals(original, saved.readBytes())
            assertNotNull(store.decode()?.also { it.recycle() })
            assertEquals(listOf("custom-wallpaper.jpg"), dir.listFiles()?.map { it.name }?.sorted())
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun manualAndSystemScreensaverLoaderUsesLocalPhotoAndFallsBackOffline() {
        val dir = newDirectory()
        val prefName = "rftv-local-wallpaper-test-" + java.util.UUID.randomUUID()
        val prefs = context.getSharedPreferences(prefName, android.content.Context.MODE_PRIVATE)
        val store = LocalWallpaperStore(dir)
        try {
            val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
            val bytes = try {
                bitmap.eraseColor(Color.MAGENTA)
                ByteArrayOutputStream().use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
                    out.toByteArray()
                }
            } finally { bitmap.recycle() }
            val revision = requireNotNull(store.importImage { bytes.inputStream() })
            LocalWallpaperSelection.select(prefs, revision)
            prefs.edit().putInt("theme_mode", 0).putInt("wallpaper_light", 0).commit()
            val emptyCache = File(dir, "no-cache")
            val local = requireNotNull(ScreensaverWallpaperLoader.loadCurrent(context, prefs, store, emptyCache))
            try {
                assertEquals(480, local.width)
                assertEquals(270, local.height)
                val center = local.getPixel(240, 135)
                assertTrue(Color.red(center) > 200 && Color.blue(center) > 200 && Color.green(center) < 40)
            } finally { local.recycle() }
            assertTrue(File(dir, "custom-wallpaper.jpg").delete())
            val fallback = requireNotNull(ScreensaverWallpaperLoader.loadCurrent(context, prefs, store, emptyCache))
            try {
                val expected = requireNotNull(ScreensaverWallpaperLoader.load(context, false, 0, emptyCache))
                try {
                    assertEquals(expected.getPixel(240, 135), fallback.getPixel(240, 135))
                } finally { expected.recycle() }
            } finally { fallback.recycle() }
            assertEquals(revision, LocalWallpaperSelection.revision(prefs))
            assertEquals(0, prefs.getInt("wallpaper_light", -1))
        } finally {
            prefs.edit().clear().commit()
            context.deleteSharedPreferences(prefName)
            dir.deleteRecursively()
        }
    }

    private fun newDirectory(): File = File(context.cacheDir,
        "rftv-local-wallpaper-" + java.util.UUID.randomUUID().toString()).also {
        check(it.mkdir())
    }

    private fun photo(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            bitmap.eraseColor(Color.rgb(38, 91, 150))
            ByteArrayOutputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
                out.toByteArray()
            }
        } finally { bitmap.recycle() }
    }
}
