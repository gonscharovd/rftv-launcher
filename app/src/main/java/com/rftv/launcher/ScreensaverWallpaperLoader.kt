package com.rftv.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.Calendar

/** Shared, local-only wallpaper path for the manual and system screensavers. */
internal object ScreensaverWallpaperLoader {
    fun loadCurrent(context: Context): Bitmap? {
        val prefs = context.getSharedPreferences("rftv_preferences", Context.MODE_PRIVATE)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val dark = when (prefs.getInt("theme_mode", 2)) {
            1 -> true
            0 -> false
            else -> hour >= 19 || hour < 7
        }
        val index = prefs.getInt(if (dark) "wallpaper_dark" else "wallpaper_light", 0)
        return load(context, dark, index, File(context.filesDir, "wallpapers"))
    }

    /** Cache is optional: the selected full-size photograph is bundled in the APK. */
    internal fun load(context: Context, dark: Boolean, index: Int, cacheDirectory: File): Bitmap? {
        val photos = if (dark) WallpaperCatalog.darkPhotos else WallpaperCatalog.lightPhotos
        val safeIndex = index.coerceIn(0, photos.lastIndex)
        fun options() = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = 2
        }
        fun decodeFile(file: File, minBytes: Long): Bitmap? {
            if (Thread.currentThread().isInterrupted || !file.isFile || file.length() <= minBytes) return null
            return try { BitmapFactory.decodeFile(file.absolutePath, options()) } catch (_: Exception) { null }
        }
        fun decodeBundled(): Bitmap? {
            if (Thread.currentThread().isInterrupted) return null
            return try {
                context.assets.open(WallpaperImageUrls.assetPath(dark, safeIndex)).use { input ->
                    BitmapFactory.decodeStream(input, null, options())
                }
            } catch (error: Exception) {
                android.util.Log.w("RFTVScreensaver", "Bundled wallpaper decode failed", error)
                null
            }
        }
        val full = File(cacheDirectory, WallpaperImageUrls.cacheFileName(dark, safeIndex, false))
        val preview = File(cacheDirectory, WallpaperImageUrls.cacheFileName(dark, safeIndex, true))
        val source = decodeFile(full, 10_000L) ?: decodeBundled() ?: decodeFile(preview, 5_000L) ?: return null
        try {
            if (Thread.currentThread().isInterrupted) return null
            return GlassBackdrop.createBlurredSnapshot(source, 480, 270, radius = 10, passes = 3)
        } catch (error: Exception) {
            if (!Thread.currentThread().isInterrupted) {
                android.util.Log.w("RFTVScreensaver", "Wallpaper blur failed", error)
            }
            return null
        } finally {
            if (!source.isRecycled) source.recycle()
        }
    }
}
