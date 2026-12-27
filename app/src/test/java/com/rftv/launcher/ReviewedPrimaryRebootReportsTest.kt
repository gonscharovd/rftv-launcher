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
                setOf("tv.anoki.acr.controller", "com.google.android.feedback", "com.google.android.partnersetup", "android.autoinstalls.config.caixun", "com.google.android.syncadapters.calendar", "com.android.printspooler", "com.google.android.play.games", "com.google.android.videos", "com.cvte.tv.cvte_help", "com.google.android.onetimeinitializer"))
        )
        assertEquals(31, expected.sumOf { it.ids.size })
        for (row in expected) {
            val result = ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, kind, row.fp)
            assertEquals(row.id, row.ids, result)
            assertTrue(ReviewedPrimaryRebootReports.packages("d91ee8b08864e39164218bc880ddebe323ac41c1",
                row.id, source + row.id, kind, row.fp).isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + "other", kind, row.fp).isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, "proposed", row.fp).isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, kind, row.fp + "-other").isEmpty())
            assertTrue(ReviewedPrimaryRebootReports.packages(revision, row.id, source + row.id, kind, null).isEmpty())
            for (excluded in setOf("com.tcl.usercenter", "com.tcl.overseasappshow",
                "com.tcl.waterfall.overseas", "com.tcl.tv.tclhome_master", "com.google.android.katniss",
                "com.google.android.tvlauncher", "com.google.android.tungsten.setupwraith",
                "com.google.android.apps.nbu.smartconnect.tv", "fusion.android.tv.demo", "com.mediatek.testpq"))
                assertFalse(excluded, excluded in result)
        }
    }
}
