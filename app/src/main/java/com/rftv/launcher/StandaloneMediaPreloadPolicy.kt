package com.rftv.launcher

import android.content.pm.ApplicationInfo

/** Local eligibility for package-only cross-brand evidence. Not a safety verdict. */
internal object StandaloneMediaPreloadPolicy {
    // Reviewed public standalone media clients in the pinned upstream primary lists.
    // These identities only describe purpose; source evidence and all runtime checks
    // are still required. Middleware, account/token managers and OEM TV functions
    // cannot use this route by declaring a media category.
    private val reviewedMediaClients = setOf("com.amazon.amazonvideo.livingroom", "com.netflix.ninja",
        "com.disney.disneyplus", "com.apple.atve.androidtv.appletv", "com.spotify.tv.android",
        "com.jio.media.stb.ondemand", "com.google.android.videos", "com.google.android.youtube.tvmusic")
    private val reviewedGoogleMedia = setOf("com.google.android.videos", "com.google.android.youtube.tvmusic")
    fun isReviewedGoogleMedia(id: String) = id in reviewedGoogleMedia
    private val ordinaryPreloadPath = Regex("^/(?:system|product|system/product|system_ext|system/system_ext|vendor|odm)/app/[^/]+(?:/[^/]+)?\\.apk$")
    @android.annotation.TargetApi(26) // sdk is the current Build.VERSION.SDK_INT at the only production call site.
    fun matches(app: ApplicationInfo, sdk: Int, exportedLauncher: () -> Boolean): Boolean {
        if (sdk < 26 || app.packageName !in reviewedMediaClients ||
            app.uid !in 10000..19999 ||
            app.flags and ApplicationInfo.FLAG_SYSTEM == 0 ||
            app.flags and (ApplicationInfo.FLAG_PERSISTENT or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 ||
            !ordinaryPreloadPath.matches(app.sourceDir.orEmpty())) return false
        if (isReviewedGoogleMedia(app.packageName) && app.category !in setOf(ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO)) return false
        if (app.category !in setOf(ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO))
            return false
        return runCatching { exportedLauncher() }.getOrDefault(false)
    }
}

