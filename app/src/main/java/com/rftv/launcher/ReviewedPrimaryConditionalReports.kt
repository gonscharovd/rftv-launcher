package com.rftv.launcher

/**
 * A reviewed active row is not automatically a transferable disable observation.
 * Keep actual primary footprint, but separate explicit prerequisites and reboot
 * persistence failures from ordinary positive evidence. Strict pinned source
 * and full fingerprint; no device-wide permission, no new KEEP classification.
 */
internal object ReviewedPrimaryConditionalReports {
    private const val REVISION = "eb7624ec0eaea2a2d255b114655594d25deb7d63"
    private const val SOURCE = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"
    data class Evidence(val conditional: Set<String> = emptySet(), val nonPersistent: Set<String> = emptySet())
    private data class Report(val fingerprint: String, val evidence: Evidence)
    private val reports = mapOf(
        // Pair/order requirements in the Philips primary list, Wi-Fi/factory
        // reset prerequisites for setupwraith, and HOME-provider dependency.
        "philips-65oled807" to Report(
            "Philips/PH1M_EA_9970A/PH1M_EA_9970A:11/RTT2.211108.001/21029:user/release-keys",
            Evidence(setOf("org.droidtv.candeebug", "org.droidtv.gel", "org.droidtv.nettvrecommender",
                "org.droidtv.recommendation", "com.google.android.tungsten.setupwraith", "com.google.android.tvrecommendations"))),
        // AP03: stock HOME Inputs icon supplied by partnercustomizer; group 7
        // was only applied after launcher install, backdrop needs another dream.
        "tcl-65x10" to Report(
            "TCL/BeyondTV2/BeyondTV:9/PPR1.180610.011/AP03:user/release-keys",
            Evidence(setOf("com.tcl.partnercustomizer", "com.tcl.tvweishi", "com.tcl.appmarket2",
                "com.google.android.backdrop", "com.google.android.tvlauncher"))),
        // G07: explicit HOME order and post-reboot casting failure; reminder
        // re-enables after every reboot. Conflicting AR07/AR20 build properties
        // are not used to establish any positive evidence.
        "tcl-75p635" to Report(
            "TCL/G07_4K_GB_NF/G07:11/RP1A.200622.001/AR20:user/release-keys",
            Evidence(setOf("com.google.android.tungsten.setupwraith"), setOf("com.tcl.notereminder"))),
        // China-market EBONY: two updater rows deliberately sacrifice firmware
        // OTA, and BestV HOME must never be treated as an ordinary preload.
        "philips-32e1s5900" to Report(
            "PHILIPS/Hi3751V560_TPV_EBONY/EBONY_V560:9/PPR1.180610.011/10230833:userdebug/dev-keys",
            Evidence(setOf("tv.fun.tvupgrade", "com.tpv.xmic.ota", "com.bestv.ott")))
    )

    fun evidence(revision: String, id: String, source: String, type: String, fingerprint: String?): Evidence {
        if (revision != REVISION || source != SOURCE + id || type != "upstream_owner_debloat_record") return Evidence()
        val report = reports[id] ?: return Evidence()
        return if (fingerprint == report.fingerprint) report.evidence else Evidence()
    }
}
