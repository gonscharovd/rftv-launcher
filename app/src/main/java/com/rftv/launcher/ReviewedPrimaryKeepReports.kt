package com.rftv.launcher

/** Explicit primary contraindications omitted by the generic commented-row importer.
 * Pinned report/identity only; never infer a brand-wide restriction or a positive.
 */
internal object ReviewedPrimaryKeepReports {
    private const val SOURCE = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"
    private data class Report(val fingerprint: String?, val packages: Set<String>,
                              val product: String? = null, val device: String? = null, val board: String? = null)
    private val reports = mapOf(
        // December 29 source correction: disabling setupwraith loses phone casting.
        "toshiba-55m550" to Report("Toshiba/songshan_emT_FFM/songshan:11/RTT2.220118.001/01.03.05.04:user/release-keys",
            setOf("com.google.android.tungsten.setupwraith")),
        // Primary report documents SOURCES drawer failure and persistent xtv retry loops.
        "philips-50pus8517" to Report("Philips/PH1M_EA_9970A/PH1M_EA_9970A:11/RTT2.211108.001/21029:user/release-keys",
            setOf("org.droidtv.eum", "org.droidtv.aurora")),
        // C1 primary report: projector optics, remote, Wi-Fi owner, HOME, factory and input roles; demo kept because same board's BenQ input key needs it.
        "tcl-projectorc1" to Report("TCL/TCL_ProjectorC1/himalaya:14/UKNV.260928.001/16461313:user/release-keys",
            setOf("com.sdmc.kt", "com.sdmc.service", "com.sdmc.btservice", "com.sdmc.remotecontrolservice", "fusion.android.tv.demo", "com.google.android.tungsten.setupwraith", "com.google.android.apps.tv.launcherx", "com.dangs.factorytest", "com.sdmc.sdmcfactory", "com.sdmc.keyburn", "mediatek.factorymenu.ui", "com.mediatek.tvinput", "com.mediatek.tv.service", "com.google.android.tv.inputplayer")),
        // KAGIS primary KEEP: remote/inputs/overlays/network and never launch factory; demo explicitly NOT KEEP on this device.
        "kagis-4k-android-tv-yeongdeungpo" to Report("KAGIS/KAGIS_4K_ATV/yeongdeungpo:11/RTO3.250807.001/13896893:user/release-keys",
            setOf("com.google.android.leanbacklauncher.partnercustomizer", "com.mediatek.hotkey.dispatcher", "com.mediatek.tvinput", "com.mediatek.tv.service", "com.mediatek.wwtv.tvcenter", "com.cvte.overlay.liveTV", "com.cvte.overlay.TvSettings", "com.mediatek.network", "com.cvte.fac.menu", "com.cvte.tv.at", "com.cvte.caixun.factory.at", "com.at.factory.factorymanager", "com.mediatek.testpq")),
        // JVC Input-key service and partner widget kept because related TV service can crash-loop.
        "jvc-uk-4k-sadang" to Report("JVC/MTCMSD6886UK/sadang:11/RTO8.250915.001/14107831:user/release-keys",
            setOf("fusion.android.tv.demo", "com.google.android.leanbacklauncher.partnercustomizer")),
        // Telia physical remote/mic/IME bridge, global key and system-UID management. No full fingerprint, require exact recorded product/device/board.
        "telia-tv-sdmc-dv8919x" to Report(null,
            setOf("com.google.android.tv.remote.service", "com.sdmc.GlobalKey", "com.sdmc.tms", "com.sdmc.tms.daemon"), "Telia-LT-STB", "DV8919-KLT", "ohm"),
        // Sony report explicitly retains Live TV/HDMI, the Action Menu and mic.
        "sony-kd-43x8200e" to Report("Sony/BRAVIA_ATV2_PA/BRAVIA_ATV2:9/PTT1.190515.001.S54/672201:user/release-keys",
            setOf("com.sony.dtv.tvx", "com.sony.dtv.tvinput.external", "com.sony.dtv.tvinput.tuner",
                "com.sony.dtv.scrums.action", "com.google.android.tv.remote.service")),
        // KTC JVC kept remote-key receivers, input button activities, pairing,
        // network/USB playback, casting and the stock Google HOME/recovery.
        "jvc-4k-isdb-ktc-hongkong" to Report("JVC/KTC_JVC_4K_ISDB_22GV1/hongkong:11/RTM7.230903.140/11267555:user/release-keys",
            setOf("ktc.factorymenu.ui", "fusion.android.tv.demo", "com.mediatek.autopair",
                "com.mediatek.network", "com.mediatek.wwtv.mediaplayer", "com.google.android.tv.remote.service", "com.google.android.apps.tv.launcherx",
                "com.google.android.tungsten.setupwraith")),
        // AP03 report explicitly retains load-bearing input/remote services on this
        // board. Scope to the recorded product/device and Android build family.
        "tcl-65x10" to Report("TCL/BeyondTV2/BeyondTV:9/PPR1.180610.011/AP03:user/release-keys",
            setOf("com.tcl.tv", "com.tcl.tvinput", "com.tcl.tvpassthrough", "com.tcl.sourcemananger",
                "com.tcl.keycustomfunctionservice", "com.tcl.tcl_bt_rcu_service", "com.tcl.autopair", "com.google.android.tv.remote.service")),
        // G07 report: suspension owns the real Source-key menu. Fingerprint says
        // AR20 but actual incremental is AR07; this is a contraindication, never
        // positive proof for that build, and the recorded device/product scope applies.
        "tcl-75p635" to Report("TCL/G07_4K_GB_NF/G07:11/RP1A.200622.001/AR20:user/release-keys",
            setOf("com.tcl.suspension")),
        // China-market EBONY: ES File Explorer actually opens HDMI/AV inputs;
        // the five named tuner/CEC/system services are explicitly load-bearing.
        "philips-32e1s5900" to Report("PHILIPS/Hi3751V560_TPV_EBONY/EBONY_V560:9/PPR1.180610.011/10230833:userdebug/dev-keys",
            setOf("com.estrongs.android.pop", "com.tpv.tvinput", "com.tpv.cecframework",
                "com.hisilicon.tv.service", "com.hisilicon.tv.menu", "com.hisilicon.rmservice"))
    )

    /** One documented G07 exception for a negative observation only. The
     * reported fingerprint says AR20 while ro.build.version.incremental is AR07.
     * Do not turn a short device code or conflicting build into positive evidence.
     */
    fun matchesG07ReportedIdentity(profile: CleanYourTvReferenceDatabase.ProfileReference,
                                   device: ManualPackageEvidence.Device): Boolean =
        profile.id == "tcl-75p635" && profile.source == SOURCE + profile.id &&
            profile.primaryProductCode == "G07_4K_GB_NF" && profile.device == "G07" &&
            profile.primaryFirmwareIdentity?.fingerprint == "TCL/G07_4K_GB_NF/G07:11/RP1A.200622.001/AR20:user/release-keys" &&
            device.fingerprint == "TCL/G07_4K_GB_NF/G07:11/RP1A.200622.001/AR20:user/release-keys" &&
            device.buildId == "RP1A.200622.001" && device.incremental == "AR07" &&
            device.product == "G07_4K_GB_NF" && device.deviceCode == "G07" && device.sdk == 30

    fun packages(revision: String, id: String, source: String, type: String, fingerprint: String?,
                 product: String?, device: String?, board: String?): Set<String> {
        if (!ReviewedCatalogueRefresh.carriesForward(revision) || source != SOURCE + id || type != "upstream_owner_debloat_record") return emptySet()
        if (id == "toshiba-55m550" && revision != ReviewedCatalogueRefresh.CURRENT) return emptySet()
        val r = reports[id] ?: return emptySet()
        val matches = if (r.fingerprint != null) fingerprint == r.fingerprint
            else fingerprint == null && product == r.product && device == r.device && board == r.board
        return if (matches) r.packages else emptySet()
    }
}
