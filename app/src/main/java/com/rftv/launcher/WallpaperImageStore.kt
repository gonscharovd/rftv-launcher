package com.rftv.launcher

import android.content.res.AssetManager
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

/**
 * One wallpaper request's blocking cache, asset, decode and download operations.
 * Scheduling, stale-result rejection, bitmap delivery and UI remain in the Activity.
 */
internal class WallpaperImageStore(
    private val assets: AssetManager,
    private val directory: File,
    private val thumbnail: Boolean
) {
    private val activeConnection = AtomicReference<HttpURLConnection?>()

    fun cancelActiveConnection() {
        activeConnection.getAndSet(null)?.disconnect()
    }

    fun decode(file: File, sampleSize: Int): Bitmap? {
        if (!file.exists() || file.length() <= 10_000L) return null
        // Picker requests are always capped to the small thumbnail profile.
        val destination = if (thumbnail) WallpaperDecodePolicy.Target.THUMBNAIL
            else WallpaperDecodePolicy.Target.FULL
        return BoundedWallpaperDecoder.file(file, sampleSize, destination)
    }

    fun fetch(file: File, address: String, maxBytes: Long, sampleSize: Int): Bitmap? {
        decode(file, sampleSize)?.let { return it }
        if (file.exists()) file.delete()

        var connection: HttpURLConnection? = null
        var tempFile: File? = null
        try {
            connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                useCaches = true
                setRequestProperty("User-Agent", "RFTV-Launcher/0.7")
                setRequestProperty("Accept", "image/jpeg,image/*;q=0.8,*/*;q=0.5")
            }
            activeConnection.set(connection)
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Wallpaper request cancelled")
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Wallpaper HTTP ${connection.responseCode}")
            }
            val contentType = connection.contentType.orEmpty()
            if (contentType.isNotBlank() && !contentType.startsWith("image/", ignoreCase = true)) {
                throw IllegalStateException("Wallpaper returned non-image content: $contentType")
            }
            val part = File(directory, file.name + ".part")
            tempFile = part
            connection.inputStream.use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedException("Wallpaper request cancelled")
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > maxBytes) throw IllegalStateException("Wallpaper exceeds size limit")
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (part.length() <= 10_000L) throw IllegalStateException("Wallpaper response is empty")
            if (file.exists()) file.delete()
            if (!part.renameTo(file)) throw IllegalStateException("Could not commit wallpaper cache")
            return decode(file, sampleSize) ?: run {
                file.delete()
                throw IllegalStateException("Wallpaper bitmap decode failed: $address")
            }
        } finally {
            tempFile?.takeIf { it.exists() }?.delete()
            activeConnection.compareAndSet(connection, null)
            connection?.disconnect()
        }
    }

    /**
     * Restores a packaged photograph to the normal on-device wallpaper cache.
     * The build downloads and verifies the 20 real Unsplash photos once; playback
     * on the TV is then offline-safe and no longer depends on the TV's DNS/TLS path.
     */
    fun restoreBundledWallpaper(file: File, dark: Boolean, index: Int): Boolean {
        val part = File(file.parentFile, file.name + ".asset.part")
        return try {
            assets.open(WallpaperImageUrls.assetPath(dark, index)).use { input ->
                FileOutputStream(part).use { output -> input.copyTo(output) }
            }
            if (part.length() <= 10_000L) throw IllegalStateException("Bundled wallpaper asset is empty")
            if (file.exists()) file.delete()
            if (!part.renameTo(file)) throw IllegalStateException("Could not restore bundled wallpaper")
            true
        } catch (error: Exception) {
            part.delete()
            android.util.Log.w("RFTVWallpaper", "Bundled wallpaper unavailable: ${WallpaperImageUrls.assetPath(dark, index)}", error)
            false
        }
    }

}
