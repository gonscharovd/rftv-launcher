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
        } + mssp2Reports()

    // Two separate Android 9 units reported an explicit post-reboot disabled
    // package table, with Xiaomi / MiTV-MSSP2 / volver and display builds
    // PI.6305 and PI.5514. The primary PI.4621 list is NOT the proof for them.
    // No full fingerprint was published: exact model, device, SDK, build and
    // incremental only; never grant ordinary donor or automatic authority.
    // HDMI/tuner playback was not verified. Exclude content/launcher/cleaner,
    // screensaver, updater, media player and owner-selected applications.
    private const val MSSP2_SOURCE =
        "https://github.com/Gathin23/cleanyourtv/blob/eb7624ec0eaea2a2d255b114655594d25deb7d63/examples/xiaomi-mitv-mssp2/README.md"
    private val mssp2Ordinary = setOf(
        "com.miui.tv.analytics", "com.xiaomi.statistic",
        "com.google.android.feedback", "com.google.android.tv.bugreportsender"
    )

    private fun mssp2Reports(): List<CleanYourTvReferenceDatabase.ProfileReference> =
        listOf("6305", "5514").map { build ->
            val id = "reviewed-xiaomi-mssp2-android9-$build"
            CleanYourTvReferenceDatabase.ProfileReference(
                id = id, title = "Xiaomi MiTV-MSSP2 (volver) PI.$build",
                manufacturer = "Xiaomi", model = "MiTV-MSSP2", board = null,
                firmware = "PI.$build", android = "Android TV 9",
                source = MSSP2_SOURCE, device = "volver", provisional = true,
                packages = mssp2Ordinary.sorted().map {
                    CleanYourTvReferenceDatabase.PackageReference(it, it, "", "", "")
                },
                variantManualReports = listOf(CleanYourTvReferenceDatabase.VariantManualReport(
                    "$id--owner-readback", "Xiaomi", "MiTV-MSSP2", "volver", 28,
                    "PI.$build", null, mssp2Ordinary, emptySet()))
            )
        }
}
