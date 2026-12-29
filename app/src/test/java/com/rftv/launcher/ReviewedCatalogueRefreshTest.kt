package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ReviewedCatalogueRefreshTest {
    private val source = "https://github.com/Gathin23/cleanyourtv/tree/main/examples/"
    private val kind = "upstream_owner_debloat_record"
    private val current = ReviewedCatalogueRefresh.CURRENT

    @Test fun onlyTwoAuditedRevisionsRetainReviewAuthority() {
        assertTrue(ReviewedCatalogueRefresh.carriesForward(ReviewedCatalogueRefresh.PREVIOUS))
        assertTrue(ReviewedCatalogueRefresh.carriesForward(current))
        assertFalse(ReviewedCatalogueRefresh.carriesForward("1111111111111111111111111111111111111111"))
    }

    @Test fun primaryAndroidVersionDoesNotInheritTheMotorolaVariant() {
        val id = "karbonn-swtv-20ae"
        fun label(revision: String = current, origin: String = source + id, type: String = kind,
                  firmware: String? = "QTG3.200617.002") = ReviewedCatalogueRefresh.primaryAndroidLabel(
            revision, id, origin, type, "Android TV 10 and 11", "Android TV 10", firmware)
        assertEquals("Android TV 10", label())
        assertTrue(ExactCatalogueProfilePolicy.androidMatches(label(), 29))
        assertFalse(ExactCatalogueProfilePolicy.androidMatches(label(), 30))
        assertEquals("Android TV 10 and 11", label(revision = "other"))
        assertEquals("Android TV 10 and 11", label(origin = source + "other"))
        assertEquals("Android TV 10 and 11", label(type = "proposed"))
        assertEquals("Android TV 10 and 11", label(firmware = "other"))
    }

    @Test fun sourceSpecificKeepsNeverCreatePositiveEvidence() {
        val id = "imc660-projector"
        val keep = ReviewedCatalogueRefresh.sourceKeeps(current, id, source + id, kind)
        assertTrue(keep.containsAll(setOf("com.yccx.bootscreen", "com.yccx.automatic", "com.yccx.set_yccx",
            "com.org.magic.af", "com.softwinner.vis", "com.peasun.btautopair")))
        assertFalse("com.yccx.vipstore" in keep)
        assertTrue(ReviewedCatalogueRefresh.sourceKeeps("other", id, source + id, kind).isEmpty())
        assertTrue(ReviewedCatalogueRefresh.sourceKeeps(current, id, source + "other", kind).isEmpty())
        assertTrue(ReviewedCatalogueRefresh.sourceConditions(current, id, source + id, kind)
            .containsAll(setOf("com.softwinner.update", "com.yccx.otaupdate", "com.bozee.usbdisplay")))
        assertTrue(ReviewedCatalogueRefresh.sourceKeeps(current, "nobel-plus-cvte-m7332", source + "nobel-plus-cvte-m7332", kind)
            .containsAll(setOf("com.cvte.tv.launcher.drift", "com.mediatek.tvinput", "com.cvte.tv.globalui")))
        assertFalse("com.google.android.feedback" in ReviewedCatalogueRefresh.sourceKeeps(current, "nobel-plus-cvte-m7332", source + "nobel-plus-cvte-m7332", kind))
    }

    @Test fun toshibaCastingContraindicationIsNewAndFingerprintScoped() {
        val id = "toshiba-55m550"
        val fp = "Toshiba/songshan_emT_FFM/songshan:11/RTT2.220118.001/01.03.05.04:user/release-keys"
        fun check(revision: String = current, fingerprint: String = fp) = ReviewedPrimaryKeepReports.packages(
            revision, id, source + id, kind, fingerprint, null, null, null)
        assertEquals(setOf("com.google.android.tungsten.setupwraith"), check())
        assertTrue(check(ReviewedCatalogueRefresh.PREVIOUS).isEmpty())
        assertTrue(check(fingerprint = fp + "other").isEmpty())
    }
}
