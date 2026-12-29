package com.rftv.launcher

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * Private, bounded copy of one user-selected image. The caller opens the
 * selected content URI and runs this blocking work off the UI thread.
 * A failed import never removes or replaces the last valid image.
 */
internal class LocalWallpaperStore(private val directory: File,
                                   private val maxInputBytes: Long = MAX_INPUT_BYTES) {
    init { require(maxInputBytes in 1..MAX_INPUT_BYTES) }

    private val image get() = File(directory, "custom-wallpaper.jpg")

    fun decode(target: WallpaperDecodePolicy.Target = WallpaperDecodePolicy.Target.FULL): Bitmap? {
        if (!image.isFile || image.length() !in 1..MAX_OUTPUT_BYTES) return null
        return BoundedWallpaperDecoder.file(image, 1, target)
    }

    /** Returns the new content revision only after an atomic replacement. */
    fun importImage(open: () -> InputStream?): String? {
        var inputCopy: File? = null
        var encoded: File? = null
        var original: Bitmap? = null
        var oriented: Bitmap? = null
        try {
            if (Thread.currentThread().isInterrupted) return null
            if (!directory.isDirectory && !directory.mkdirs()) return null
            val source = File.createTempFile("custom-source-", ".part", directory)
            inputCopy = source
            open()?.use { input ->
                FileOutputStream(source).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) return null
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) return null // Unresponsive/invalid provider stream.
                        total += count.toLong()
                        if (total > maxInputBytes) return null
                        output.write(buffer, 0, count)
                    }
                    if (total == 0L) return null
                }
            } ?: return null

            val decoded = BoundedWallpaperDecoder.file(source, 1, WallpaperDecodePolicy.Target.FULL)
                ?: return null
            original = decoded
            val orientation = runCatching {
                ExifInterface(source.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val rotated = orient(decoded, orientation)
            oriented = rotated
            val part = File.createTempFile("custom-wallpaper-", ".part", directory)
            encoded = part
            FileOutputStream(part).use { output ->
                if (!rotated.compress(Bitmap.CompressFormat.JPEG, 90, output)) return null
                output.fd.sync()
            }
            if (part.length() !in 1..MAX_OUTPUT_BYTES) return null
            if (rotated !== decoded) rotated.recycle()
            decoded.recycle()
            oriented = null
            original = null

            // Reopen the encoded image before commit. No unchecked allocation
            // and no URI permission is needed for subsequent offline display.
            val verified = BoundedWallpaperDecoder.file(part, 1, WallpaperDecodePolicy.Target.FULL)
                ?: return null
            verified.recycle()
            val digest = MessageDigest.getInstance("SHA-256")
            part.inputStream().use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    if (Thread.currentThread().isInterrupted) return null
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val revision = digest.digest().joinToString("") { "%02x".format(it) }
            if (Thread.currentThread().isInterrupted) return null
            // Same-directory POSIX rename atomically replaces the old image;
            // no delete-first gap, and a failed rename preserves it.
            Os.rename(part.absolutePath, image.absolutePath)
            return revision
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        } finally {
            oriented?.takeIf { it !== original && !it.isRecycled }?.recycle()
            original?.takeIf { !it.isRecycled }?.recycle()
            inputCopy?.delete()
            encoded?.delete()
        }
    }

    private fun orient(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    companion object {
        const val MAX_INPUT_BYTES = 24L * 1024 * 1024
        const val MAX_OUTPUT_BYTES = 8L * 1024 * 1024
    }
}
