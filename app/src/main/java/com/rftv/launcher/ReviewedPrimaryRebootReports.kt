package com.rftv.launcher

/**
 * Individual, manually reviewed owner observations from the pinned CleanYourTV
 * primary lists. They do not certify a complete list, confer an exact automatic
 * profile, or substitute for local role/UID/dependency/feature/journal checks.
 */
internal object ReviewedPrimaryRebootReports {
    private const val REVISION = "eb7624ec0eaea2a2d255b114655594d25deb7d63"
    private const val SOURCE = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"
    private data class Report(val fingerprint: String, val packages: Set<String>, val androidModel: String? = null)
    private val g08Ordinary = setOf("com.google.android.feedback", "com.tcl.logkit", "com.tcl.esticker", "com.tcl.repairguide")
    private val reports = mapOf(
        // AS34 AU readback after reboot; exact same Android model and fingerprint as the
        // EU report, but regional preloads differ. Only ordinary rows verified independently.
        "tcl-g08-au-android12" to Report(
            "TCL/G08_4K_GB/G08:12/STT2.221228.001/AS34:user/release-keys",
            g08Ordinary, "Smart TV Pro"),
        // French AS34 third unit: feedback/sticker and the primary help/log rows
        // stayed disabled through two reboots. Do not review AS36-only or role-bearing rows.
        "tcl-g08-eu-android12" to Report(
            "TCL/G08_4K_GB/G08:12/STT2.221228.001/AS34:user/release-keys",
            g08Ordinary, "Smart TV Pro"),
        // AU02 primary: two weeks of use, no re-enable, actual HDMI/remote;
        // the Portugal unit also read back after two reboots. Not a complete automatic list.
        "tcl-g08-au-android14" to Report(
            "TCL/G08_4K_GB/G08:14/UTT2.250416.001/AU02:user/release-keys",
            g08Ordinary, "Smart TV Pro"),
        // Primary EU set, seven batches, two reboots and real remote/HDMI; account re-enabled. Do not review HOME, voice, cleaner, input or account.
        "tcl-es560" to Report(
            "TCL/UnionTV/UnionTV:9/PPR2.180905.006.A1/builder.20201115.105034:user/release-keys",
            setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.tv.bugreportsender", "com.tcl.esticker", "com.tcl.cyberui", "com.google.android.music")),
        // Primary unit after a reboot, HDMI/remote/Wi-Fi; same-day only. Exclude waterfall updater re-enable, sticker uncertainty, setup and casting.
        "tcl-55c815" to Report(
            "TCL/BeyondTV2/BeyondTV:11/PPR1.180610.011/AR05:user/release-keys",
            setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.partnersetup", "com.tcl.messagebox", "com.google.android.videos", "com.google.android.play.games", "com.google.android.onetimeinitializer", "com.google.android.syncadapters.calendar", "com.hbo_android_tv", "com.hbo.hbonow")),
        // Primary AR05 and rebadged Hitachi verified after reboots. Exclude system-UID promo enabler, HOME, voice, mirror, VPN, and conditional rows.
        "tcl-beyondtv2-android-11" to Report(
            "TCL/BeyondTV2/BeyondTV:11/PPR1.180610.011/AR05:user/release-keys",
            setOf("com.tcl.bi", "com.tcl.messagebox", "com.tcl.esticker", "com.google.android.feedback", "com.google.android.partnersetup")),
        // Primary unit, five batches, two reboots, real remote/power and Ethernet. Exclude StoreMode/input ambiguity, VPN, voice, HOME and factory/middleware.
        "kagis-4k-android-tv-yeongdeungpo" to Report(
            "KAGIS/KAGIS_4K_ATV/yeongdeungpo:11/RTO3.250807.001/13896893:user/release-keys",
            setOf("tv.anoki.acr.controller", "com.google.android.feedback", "com.google.android.partnersetup", "android.autoinstalls.config.caixun", "com.google.android.syncadapters.calendar", "com.android.printspooler", "com.google.android.play.games", "com.google.android.videos", "com.cvte.tv.cvte_help", "com.google.android.onetimeinitializer")),
        // APAC Sony primary 2017 set, 23 entries read back after two reboots,
        // Home/Wi-Fi/Input/Action Menu checked. Only ordinary apps, tracking,
        // feedback and help/content rows. Not the system agents, SDDP, stock
        // HOME customization, screensaver or untested regional/optional rows.
        "sony-kd-43x8200e" to Report(
            "Sony/BRAVIA_ATV2_PA/BRAVIA_ATV2:9/PTT1.190515.001.S54/672201:user/release-keys",
            setOf("tv.samba.ssm", "com.sony.dtv.sonyselect", "com.sony.dtv.discovery", "com.sony.dtv.bivlinfo",
                "android.autoinstalls.config.sony.bravia", "com.sony.dtv.sonybugreportsys", "com.google.android.tv.bugreportsender",
                "com.google.android.feedback", "com.sony.dtv.customersupport", "com.sony.dtv.smarthelp",
                "com.sony.dtv.imanual", "com.google.android.youtube.tvmusic", "com.google.android.videos", "com.google.android.play.games")),
        // KTC JVC kept Google TV as HOME, tested 11 days and several cold
        // boots. Only the two ordinary apps; Ambient requires another
        // screensaver, and Assistant/TalkBack re-enable on every boot.
        "jvc-4k-isdb-ktc-hongkong" to Report(
            "JVC/KTC_JVC_4K_ISDB_22GV1/hongkong:11/RTM7.230903.140/11267555:user/release-keys",
            setOf("com.google.android.play.games", "com.google.android.videos")),
        // France AP03 primary, actual group readback/reboot and Home/Input/streaming
        // checked. Five OEM entries re-enable at every reboot; never review them.
        // Leave stock HOME/Input customization, voice, provider, cleaner,
        // updater, contacts and screensaver outside this ordinary subset.
        "tcl-65x10" to Report(
            "TCL/BeyondTV2/BeyondTV:9/PPR1.180610.011/AP03:user/release-keys",
            setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.tv.bugreportsender",
                "com.google.android.partnersetup", "com.google.android.onetimeinitializer", "android.autoinstalls.config.tcl.device",
                "com.tcl.messagebox", "com.tcl.esticker", "com.google.android.videos", "com.google.android.play.games",
                "com.google.android.music", "com.android.printspooler", "com.google.android.syncadapters.calendar"))
    )

    fun model(revision: String, id: String, source: String, type: String, fingerprint: String?): String? =
        if (packages(revision, id, source, type, fingerprint).isNotEmpty()) reports[id]?.androidModel else null

    fun packages(revision: String, id: String, source: String, type: String, fingerprint: String?): Set<String> {
        if (revision != REVISION || source != SOURCE + id || type != "upstream_owner_debloat_record") return emptySet()
        val report = reports[id] ?: return emptySet()
        return if (fingerprint == report.fingerprint) report.packages else emptySet()
    }
}
