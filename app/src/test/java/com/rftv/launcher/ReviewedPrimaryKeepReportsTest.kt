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
        assertTrue(check(rev = "d91ee8b08864e39164218bc880ddebe323ac41c1").isEmpty())
        assertTrue(check(profile = "philips-55oled707").isEmpty())
        assertTrue(check(origin = "https://example.com/").isEmpty())
        assertTrue(check(type = "proposed").isEmpty())
        assertTrue(check(fingerprint = fp.replace("21029", "other")).isEmpty())
    }

    @Test fun teliaRequiresTheRecordedProductDeviceAndBoardWithoutInventingFingerprint() {
        val id = "telia-tv-sdmc-dv8919x"
        fun check(product: String? = "Telia-LT-STB", device: String? = "DV8919-KLT", board: String? = "ohm",
                  fp: String? = null) =
            ReviewedPrimaryKeepReports.packages(revision, id, source + id, kind, fp, product, device, board)
        assertEquals(setOf("com.google.android.tv.remote.service", "com.sdmc.GlobalKey",
            "com.sdmc.tms", "com.sdmc.tms.daemon"), check())
        assertTrue(check(product = "other").isEmpty())
        assertTrue(check(device = "other").isEmpty())
        assertTrue(check(board = "other").isEmpty())
        assertTrue(check(fp = "invented").isEmpty())
        assertFalse("Owner boot-app choice is not a categorical hard KEEP", "com.sdmc.autorunapp" in check())
    }
}
