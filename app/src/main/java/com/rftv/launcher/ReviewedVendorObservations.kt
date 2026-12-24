package com.rftv.launcher

/**
 * Reviewed firmware-specific observations outside the primary debloat.txt.
 * Manual-only donor observations, not independent RFTV certification.
 * Source: CleanYourTV MIT, pinned revision 2e51b2920d3c1162cdc1cbbcb760ff745a34e29a,
 * examples/xiaomi-mi-tv-4a/README.md. Provisional: one session, one reboot each.
 */
internal object ReviewedVendorObservations {
    private const val SOURCE =
        "https://github.com/Gathin23/cleanyourtv/blob/2e51b2920d3c1162cdc1cbbcb760ff745a34e29a/examples/xiaomi-mi-tv-4a/README.md"
    private val android11 = setOf(
        "com.miui.tv.analytics", "com.xiaomi.statistic", "com.google.android.feedback",
        "com.xm.webcontent", "android.autoinstalls.config.xiaomi.amelie", "com.mitv.tvhome.michannel",
        "com.xiaomi.mitv.tvmanager", "com.mitv.dream", "fusion.android.tv.demo",
        "com.mstar.android.tv.disclaimercustomization", "com.mediatek.wwtv.webview",
        "com.mitv.tvhome.atv", "com.mitv.tvhome.mitvplus", "com.mitv.milinkservice",
        "com.xiaomi.mitv.smartshare", "com.xiaomi.wfdsinkhelperservice"
    )
    private val additional8277 = setOf(
        "com.xiaomo.tv.milegal", "com.google.android.tvrecommendations", "com.mitv.tvlock",
        "com.google.android.youtube.tvmusic", "com.google.android.videos",
        "com.google.android.play.games", "com.xiaomi.mimusic2"
    )
    // Explicit inspected KEEP table in the Android TV 11 / 9021 README section.
    // Do not infer this table applies to the separate 8277 observation, and do
    // not treat the owner's choice to keep the assistant as a role conflict.
    private val kept9021 = setOf(
        "com.mediatek.tvinput", "com.mediatek.tv.service", "com.mediatek.wwtv.tvcenter",
        "mitv.service", "com.mitv.livetv.ci_mediatek", "com.xiaomi.android.tvsetup.partnercustomizer",
        "com.mi.bluetooth", "com.android.bluetooth", "com.mitv.overseaservice",
        "com.xiaomi.tvqs.overseas", "com.google.android.apps.mediashell",
        "com.google.android.tv.remote.service", "mediatek.factorymenu.ui"
    )

    // Updater/Chromecast were kept on 9021 and switched off by owner choice on
    // 8277. Neither is affirmative transferable cleaning evidence.


    fun profiles(): List<CleanYourTvReferenceDatabase.ProfileReference> =
        listOf("9021" to android11, "8277" to (android11 + additional8277)).map { (build, packages) ->
            CleanYourTvReferenceDatabase.ProfileReference(
                id = "reviewed-xiaomi-mooq1-android11-$build",
                title = "Xiaomi Mi TV 4A (MiTV-MOOQ1, tarzan)",
                manufacturer = "Xiaomi", model = "MiTV-MOOQ1", board = null,
                firmware = "RTM4.220307.164.$build", android = "Android TV 11",
                source = SOURCE, device = "tarzan",
                packages = packages.sorted().map {
                    CleanYourTvReferenceDatabase.PackageReference(it, it, "", "", "")
                },
                rebootCheckedPackages = packages, primaryPackages = packages,
                keepPackages = if (build == "9021") kept9021 else emptySet(),
                provisional = true
            )
        }
}

