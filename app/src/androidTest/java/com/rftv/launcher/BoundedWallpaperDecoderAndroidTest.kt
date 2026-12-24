package com.rftv.launcher

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class BoundedWallpaperDecoderAndroidTest {
    @Test fun actualJpegFileAndAssetDecodeWithinTargetBounds() {
        val source = Bitmap.createBitmap(1024, 512, Bitmap.Config.RGB_565)
        val bytes = ByteArrayOutputStream().use {
            assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 85, it))
            it.toByteArray()
        }
        source.recycle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("bounded-wallpaper-", ".jpg", context.cacheDir)
        try {
            file.writeBytes(bytes)
            val fileResult = BoundedWallpaperDecoder.file(file, 1, WallpaperDecodePolicy.Target.THUMBNAIL)
            val assetResult = BoundedWallpaperDecoder.asset({ ByteArrayInputStream(bytes) }, 1,
                WallpaperDecodePolicy.Target.THUMBNAIL)
            try {
                assertNotNull(fileResult)
                assertNotNull(assetResult)
                for (result in listOf(requireNotNull(fileResult), requireNotNull(assetResult))) {
                    assertTrue(WallpaperDecodePolicy.fits(result.width.toLong(), result.height.toLong(),
                        WallpaperDecodePolicy.Target.THUMBNAIL))
                    assertEquals(result.width, result.height * 2)
                }
            } finally {
                fileResult?.recycle()
                assetResult?.recycle()
            }
            file.writeBytes(byteArrayOf(1, 2, 3))
            assertNull(BoundedWallpaperDecoder.file(file, 1, WallpaperDecodePolicy.Target.FULL))
        } finally {
            file.delete()
        }
    }
}