package com.rftv.launcher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/** Decode only after inspecting the header; never allocate an unchecked full-size bitmap. */
internal object BoundedWallpaperDecoder {
    fun file(file: File, minimumSample: Int, target: WallpaperDecodePolicy.Target): Bitmap? =
        decodeSafely {
            // Keep the same file descriptor for both passes even if another reader
            // sees the cache file replaced concurrently by the wallpaper worker.
            FileInputStream(file).use { input ->
                val bounds = header(input)
                val sample = WallpaperDecodePolicy.sampleSize(bounds.outWidth, bounds.outHeight,
                    minimumSample, target) ?: return@use null
                input.channel.position(0)
                decode(input, sample, target)
            }
        }

    fun asset(open: () -> InputStream, minimumSample: Int, target: WallpaperDecodePolicy.Target): Bitmap? =
        decodeSafely {
            val bounds = open().use(::header)
            val sample = WallpaperDecodePolicy.sampleSize(bounds.outWidth, bounds.outHeight,
                minimumSample, target) ?: return@decodeSafely null
            open().use { input -> decode(input, sample, target) }
        }

    private fun header(input: InputStream) = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeStream(input, null, this)
    }

    private fun decode(input: InputStream, sample: Int, target: WallpaperDecodePolicy.Target): Bitmap? {
        if (Thread.currentThread().isInterrupted) return null
        val bitmap = BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = sample
        }) ?: return null
        if (Thread.currentThread().isInterrupted ||
            !WallpaperDecodePolicy.fits(bitmap.width.toLong(), bitmap.height.toLong(), target)) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return null
        }
        return bitmap
    }

    private inline fun decodeSafely(block: () -> Bitmap?): Bitmap? {
        if (Thread.currentThread().isInterrupted) return null
        return try {
            block()
        } catch (_: OutOfMemoryError) {
            // The bounded decode can still fail under external memory pressure.
            // Keep the existing displayed image and let the normal fallback retry.
            null
        } catch (_: Exception) {
            null
        }
    }
}