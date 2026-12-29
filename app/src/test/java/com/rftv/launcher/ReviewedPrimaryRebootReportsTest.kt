package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ReviewedPrimaryRebootReportsTest {
    private val revision = "eb7624ec0eaea2a2d255b114655594d25deb7d63"
    private val source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"
    private val kind = "upstream_owner_debloat_record"

    @Test fun exactPinnedSourceAndFingerprintAreRequiredForTheReviewedOrdinaryRows() {
        data class Expected(val id: String, val fp: String, val ids: Set<String>)
        val expected = listOf(
            Expected("tcl-es560", "TCL/UnionTV/UnionTV:9/PPR2.180905.006.A1/builder.20201115.105034:user/release-keys",
                setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.tv.bugreportsender", "com.tcl.esticker", "com.tcl.cyberui", "com.google.android.music")),
            Expected("tcl-55c815", "TCL/BeyondTV2/BeyondTV:11/PPR1.180610.011/AR05:user/release-keys",
                setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.partnersetup", "com.tcl.messagebox", "com.google.android.videos", "com.google.android.play.games", "com.google.android.onetimeinitializer", "com.google.android.syncadapters.calendar", "com.hbo_android_tv", "com.hbo.hbonow")),
            Expected("tcl-beyondtv2-android-11", "TCL/BeyondTV2/BeyondTV:11/PPR1.180610.011/AR05:user/release-keys",
                setOf("com.tcl.bi", "com.tcl.messagebox", "com.tcl.esticker", "com.google.android.feedback", "com.google.android.partnersetup")),
            Expected("kagis-4k-android-tv-yeongdeungpo", "KAGIS/KAGIS_4K_ATV/yeongdeungpo:11/RTO3.250807.001/13896893:user/release-keys",
                setOf("tv.anoki.acr.controller", "com.google.android.feedback", "com.google.android.partnersetup", "android.autoinstalls.config.caixun", "com.google.android.syncadapters.calendar", "com.android.printspooler", "com.google.android.play.games", "com.google.android.videos", "com.cvte.tv.cvte_help", "com.google.android.onetimeinitializer")),
            Expected("sony-kd-43x8200e", "Sony/BRAVIA_ATV2_PA/BRAVIA_ATV2:9/PTT1.190515.001.S54/672201:user/release-keys",
                setOf("tv.samba.ssm", "com.sony.dtv.sonyselect", "com.sony.dtv.discovery", "com.sony.dtv.bivlinfo",
                    "android.autoinstalls.config.sony.bravia", "com.sony.dtv.sonybugreportsys", "com.google.android.tv.bugreportsender",
                    "com.google.android.feedback", "com.sony.dtv.customersupport", "com.sony.dtv.smarthelp", "com.sony.dtv.imanual",
                    "com.google.android.youtube.tvmusic", "com.google.android.videos", "com.google.android.play.games")),
            Expected("jvc-4k-isdb-ktc-hongkong", "JVC/KTC_JVC_4K_ISDB_22GV1/hongkong:11/RTM7.230903.140/11267555:user/release-keys",
                setOf("com.google.android.play.games", "com.google.android.videos")),
            Expected("tcl-65x10", "TCL/BeyondTV2/BeyondTV:9/PPR1.180610.011/AP03:user/release-keys",
                setOf("com.tcl.bi", "com.google.android.feedback", "com.google.android.tv.bugreportsender",
                    "com.google.android.partnersetup", "com.google.android.onetimeinitializer", "android.autoinstalls.config.tcl.device",
                    "com.tcl.messagebox", "com.tcl.esticker", "com.google.android.videos", "com.google.android.play.games",
                    "com.google.android.music", "com.android.printspooler", "com.google.android.syncadapters.calendar"))
        )
        assertEquals(60, expected.sumOf { it.ids.size })
        for (row in expected) {
            val result = ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, kind, row.fp)
            assertEquals(row.id, row.ids, result)
            assertEquals(row.id, result, ReviewedPrimaryRebootReports.packages(ReviewedCatalogueRefresh.CURRENT, row.id, source + row.id, kind, row.fp))
            assertTrue(ReviewedPrimaryRebootReports.packages("d91ee8b08864e39164218bc880ddebe323ac41c1",
                row.id, source + row.id, kind, row.fp).isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + "other", kind, row.fp).isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, "proposed", row.fp).isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, kind, row.fp + "-other").isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, kind, null).isEmpty())
            for (excluded in setOf("com.tcl.usercenter", "com.tcl.overseasappshow",
                "com.tcl.waterfall.overseas", "com.tcl.tv.tclhome_master", "com.google.android.katniss",
                "com.google.android.tvlauncher", "com.google.android.tungsten.setupwraith",
                "com.google.android.apps.nbu.smartconnect.tv", "fusion.android.tv.demo", "com.mediatek.testpq",
                "com.google.android.apps.tv.dreamx", "com.google.android.backdrop", "com.sony.dtv.da.service",
                "com.qterics.da.product", "com.sony.dtv.b2b.vendorprotocol", "com.sony.dtv.tvlaunchercustomizer",
                "com.google.android.tv.remote.service", "com.google.android.marvin.talkback",
                "com.tcl.notereminder", "com.tcl.smartalexa", "tv.wuaki.apptv", "com.tcl.partnercustomizer"))
                assertFalse(excluded, excluded in result)
        }
    }
}
