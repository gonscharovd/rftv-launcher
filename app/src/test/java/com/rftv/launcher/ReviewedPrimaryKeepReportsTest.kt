package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ReviewedPrimaryKeepReportsTest {
    private val revision = "eb7624ec0eaea2a2d255b114655594d25deb7d63"
    private val source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"
    private val kind = "upstream_owner_debloat_record"

    @Test fun exactPinnedSourceAndHardwareAreRequired() {
        val id = "philips-50pus8517"
        val fp = "Philips/PH1M_EA_9970A/PH1M_EA_9970A:11/RTT2.211108.001/21029:user/release-keys"
        fun check(rev: String = revision, profile: String = id, origin: String = source + id,
                  type: String = kind, fingerprint: String? = fp) =
            ReviewedPrimaryKeepReports.packages(rev, profile, origin, type, fingerprint, null, null, null)
        assertEquals(setOf("org.droidtv.eum", "org.droidtv.aurora"), check())
        assertEquals(check(), check(rev = ReviewedCatalogueRefresh.CURRENT))
        assertTrue(check(rev = "d91ee8b08864e39164218bc880ddebe323ac41c1").isEmpty())
        assertTrue(check(profile = "philips-55oled707").isEmpty())
        assertTrue(check(origin = "https://example.com/").isEmpty())
        assertTrue(check(type = "proposed").isEmpty())
        assertTrue(check(fingerprint = fp.replace("21029", "other")).isEmpty())
    }

    @Test fun newSonyAndJvcHardwareWarningsAreFingerprintScopedAndOnlyExplicitRoles() {
        val reports = mapOf(
            "sony-kd-43x8200e" to Pair("Sony/BRAVIA_ATV2_PA/BRAVIA_ATV2:9/PTT1.190515.001.S54/672201:user/release-keys",
                setOf("com.sony.dtv.tvx", "com.sony.dtv.tvinput.external", "com.sony.dtv.tvinput.tuner",
                    "com.sony.dtv.scrums.action", "com.google.android.tv.remote.service")),
            "jvc-4k-isdb-ktc-hongkong" to Pair("JVC/KTC_JVC_4K_ISDB_22GV1/hongkong:11/RTM7.230903.140/11267555:user/release-keys",
                setOf("ktc.factorymenu.ui", "fusion.android.tv.demo", "com.mediatek.autopair", "com.mediatek.network",
                    "com.mediatek.wwtv.mediaplayer", "com.google.android.tv.remote.service",
                    "com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith")))
        assertEquals(13, reports.values.sumOf { it.second.size })
        for ((id, report) in reports) {
            fun checked(fp: String?) = ReviewedPrimaryKeepReports.packages(revision, id, source + id, kind, fp, null, null, null)
            assertEquals(id, report.second, checked(report.first))
            assertEquals(id, report.second, ReviewedPrimaryKeepReports.packages(ReviewedCatalogueRefresh.CURRENT, id, source + id, kind, report.first, null, null, null))
            assertTrue(checked(report.first + "-other").isEmpty())
            assertTrue(checked(null).isEmpty())
            assertFalse("com.google.android.videos" in checked(report.first))
        }
    }

    @Test fun additionalInputWarningsDoNotCreateBrandWideKeeps() {
        val reports = mapOf(
            "tcl-65x10" to Pair("TCL/BeyondTV2/BeyondTV:9/PPR1.180610.011/AP03:user/release-keys",
                setOf("com.tcl.tv", "com.tcl.tvinput", "com.tcl.tvpassthrough", "com.tcl.sourcemananger",
                    "com.tcl.keycustomfunctionservice", "com.tcl.tcl_bt_rcu_service", "com.tcl.autopair", "com.google.android.tv.remote.service")),
            "tcl-75p635" to Pair("TCL/G07_4K_GB_NF/G07:11/RP1A.200622.001/AR20:user/release-keys", setOf("com.tcl.suspension")),
            "philips-32e1s5900" to Pair("PHILIPS/Hi3751V560_TPV_EBONY/EBONY_V560:9/PPR1.180610.011/10230833:userdebug/dev-keys",
                setOf("com.estrongs.android.pop", "com.tpv.tvinput", "com.tpv.cecframework",
                    "com.hisilicon.tv.service", "com.hisilicon.tv.menu", "com.hisilicon.rmservice")))
        assertEquals(15, reports.values.sumOf { it.second.size })
        for ((id, report) in reports) {
            fun checked(fp: String?) = ReviewedPrimaryKeepReports.packages(revision, id, source + id, kind, fp, null, null, null)
            assertEquals(id, report.second, checked(report.first))
            assertEquals(id, report.second, ReviewedPrimaryKeepReports.packages(ReviewedCatalogueRefresh.CURRENT, id, source + id, kind, report.first, null, null, null))
            assertTrue(checked(report.first + "-other").isEmpty())
            assertTrue(checked(null).isEmpty())
            assertFalse("com.google.android.videos" in checked(report.first))
        }
    }

    @Test fun teliaRequiresTheRecordedProductDeviceAndBoardWithoutInventingFingerprint() {
        val id = "telia-tv-sdmc-dv8919x"
        fun check(product: String? = "Telia-LT-STB", device: String? = "DV8919-KLT", board: String? = "ohm",
                  fp: String? = null) =
            ReviewedPrimaryKeepReports.packages(revision, id, source + id, kind, fp, product, device, board)
        assertEquals(setOf("com.google.android.tv.remote.service", "com.sdmc.GlobalKey",
            "com.sdmc.tms", "com.sdmc.tms.daemon"), check())
        assertEquals(check(), ReviewedPrimaryKeepReports.packages(ReviewedCatalogueRefresh.CURRENT, id, source + id, kind, null, "Telia-LT-STB", "DV8919-KLT", "ohm"))
        assertTrue(check(product = "other").isEmpty())
        assertTrue(check(device = "other").isEmpty())
        assertTrue(check(board = "other").isEmpty())
        assertTrue(check(fp = "invented").isEmpty())
        assertFalse("Owner boot-app choice is not a categorical hard KEEP", "com.sdmc.autorunapp" in check())
    }
}
