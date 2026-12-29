package com.rftv.launcher

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/** The same local selection is consumed by Home and both screensaver paths. */
internal object LocalWallpaperSelection {
    const val KEY = "local_wallpaper_revision"
    private val validRevision = Regex("[0-9a-f]{64}")
    val importLock = Any()
    @Volatile internal var storeOverrideForTest: LocalWallpaperStore? = null

    fun revision(prefs: SharedPreferences): String? =
        runCatching { prefs.getString(KEY, null) }.getOrNull()?.takeIf { it.matches(validRevision) }

    fun select(prefs: SharedPreferences, revision: String) {
        require(revision.matches(validRevision))
        prefs.edit().putString(KEY, revision).apply()
    }

    fun clear(prefs: SharedPreferences) {
        prefs.edit().remove(KEY).apply()
    }

    fun store(context: Context): LocalWallpaperStore = storeOverrideForTest
        ?: LocalWallpaperStore(File(context.filesDir, "local-wallpaper"))
}
