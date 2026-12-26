package com.rftv.launcher

/**
 * Additional immutable, independently reviewed owner observations.
 * Only for the local standalone-media, individual-warning fallback.
 * Do not add these to the catalogue, normal model matching, or automatic decisions.
 */
internal object ReviewedStandaloneMediaReports {
    private const val NETFLIX = "com.netflix.ninja"
    private const val SOURCE = "https://github.com/Alex777x/android-tv-debloat/blob/f5abfc67e9c8ebe1218f0827170728bbbb510841/"
    // The pinned before/after/reboot logs show 28 disabled after reboot, of which
    // 3 were disabled initially. Only Netflix is reviewed here as an ordinary
    // media client. The newly disabled set identifies the observation, NOT
    // additional positive recommendations. It must not be used by other routes.
    private val aquaman = CleanYourTvReferenceDatabase.ProfileReference(
        id = "external-alex777x-aquaman-2055-netflix",
        title = "Mi TV Stick aquaman (независимый отчёт Alex777x)",
        manufacturer = "Xiaomi", model = "MiTV-AESP0", board = "aquaman",
        firmware = "PI.2055", android = "Android TV 9",
        source = SOURCE + "backup/packages-disabled-post-reboot.txt",
        packages = listOf(CleanYourTvReferenceDatabase.PackageReference(NETFLIX, "Netflix", "", "", "Не оценён")),
        device = "aquaman", rebootCheckedPackages = setOf(NETFLIX),
        primaryPackages = setOf(
            "android.autoinstalls.config.xiaomi.mibox3",
            "android.autoinstalls.config.xioami.mibox3",
            "com.google.android.feedback",
            "com.google.android.katniss",
            "com.google.android.play.games",
            "com.google.android.speech.pumpkin",
            "com.google.android.tts",
            "com.google.android.tv.bugreportsender",
            "com.google.android.tvrecommendations",
            "com.google.android.videos",
            "com.google.android.youtube.tvmusic",
            "com.mitv.download.service",
            "com.mitv.dream",
            "com.mitv.milinkservice",
            "com.mitv.tvhome.atv",
            "com.mitv.tvhome.michannel",
            "com.mitv.tvhome.mitvplus",
            "com.mitv.videoplayer",
            "com.miui.tv.analytics",
            "com.netflix.ninja",
            "com.xiaomi.mitv.tvmanager",
            "com.xiaomi.mitv.updateservice",
            "com.xiaomo.tv.milegal",
            "com.xm.webcontent",
            "tv.alphonso.alphonso_eula"
        ),
        ownerListedPackages = setOf(NETFLIX), ownerTestedPackages = setOf(NETFLIX),
        exactOwnerProfile = false, primaryAndroidModel = "MiTV-AESP0",
        primaryFirmwareIdentity = CleanYourTvReferenceDatabase.FirmwareIdentity(
            "PI", "2055", "Xiaomi/aquaman/aquaman:9/PI/2055:user/release-keys")
    )

    fun reports(packageId: String, sdk: Int): List<CleanYourTvReferenceDatabase.ProfileReference> =
        if (packageId == NETFLIX && sdk == 28) listOf(aquaman) else emptyList()
}

