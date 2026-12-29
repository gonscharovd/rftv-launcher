package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ReviewedPrimaryConditionalReportsTest {
    private val revision = "eb7624ec0eaea2a2d255b114655594d25deb7d63"
    private val source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"
    private val kind = "upstream_owner_debloat_record"

    @Test fun prerequisitesAndRebootDriftAreDistinctAndPinned() {
        val reports = mapOf(
            "philips-65oled807" to Pair("Philips/PH1M_EA_9970A/PH1M_EA_9970A:11/RTT2.211108.001/21029:user/release-keys",
                ReviewedPrimaryConditionalReports.Evidence(setOf("org.droidtv.candeebug", "org.droidtv.gel",
                    "org.droidtv.nettvrecommender", "org.droidtv.recommendation", "com.google.android.tungsten.setupwraith",
                    "com.google.android.tvrecommendations"))),
            "tcl-65x10" to Pair("TCL/BeyondTV2/BeyondTV:9/PPR1.180610.011/AP03:user/release-keys",
                ReviewedPrimaryConditionalReports.Evidence(setOf("com.tcl.partnercustomizer", "com.tcl.tvweishi",
                    "com.tcl.appmarket2", "com.google.android.backdrop", "com.google.android.tvlauncher"))),
            "tcl-75p635" to Pair("TCL/G07_4K_GB_NF/G07:11/RP1A.200622.001/AR20:user/release-keys",
                ReviewedPrimaryConditionalReports.Evidence(setOf("com.google.android.tungsten.setupwraith"), setOf("com.tcl.notereminder"))),
            "philips-32e1s5900" to Pair("PHILIPS/Hi3751V560_TPV_EBONY/EBONY_V560:9/PPR1.180610.011/10230833:userdebug/dev-keys",
                ReviewedPrimaryConditionalReports.Evidence(setOf("tv.fun.tvupgrade", "com.tpv.xmic.ota", "com.bestv.ott"))))
        assertEquals(15, reports.values.sumOf { it.second.conditional.size })
        assertEquals(1, reports.values.sumOf { it.second.nonPersistent.size })
        val empty = ReviewedPrimaryConditionalReports.Evidence()
        for ((id, report) in reports) {
            fun checked(rev: String = revision, origin: String = source + id, type: String = kind,
                        fp: String? = report.first) =
                ReviewedPrimaryConditionalReports.evidence(rev, id, origin, type, fp)
            assertEquals(id, report.second, checked())
            assertEquals(id, report.second, checked(rev = ReviewedCatalogueRefresh.CURRENT))
            assertEquals(empty, checked(rev = "d91ee8b08864e39164218bc880ddebe323ac41c1"))
            assertEquals(empty, checked(origin = source + "other"))
            assertEquals(empty, checked(type = "proposed"))
            assertEquals(empty, checked(fp = null))
            assertEquals(empty, checked(fp = report.first + "-other"))
            assertTrue(report.second.conditional.intersect(report.second.nonPersistent).isEmpty())
            assertFalse("com.google.android.feedback" in report.second.conditional)
        }
    }
}
