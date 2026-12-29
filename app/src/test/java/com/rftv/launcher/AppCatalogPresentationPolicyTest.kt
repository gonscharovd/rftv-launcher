package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class AppCatalogPresentationPolicyTest {
    @Test fun onlyConfirmedInformationOnlySystemShortcutIsExcluded() {
        assertFalse(AppCatalogPresentationPolicy.ordinaryVisible(true, true, false))
        assertTrue(AppCatalogPresentationPolicy.ordinaryVisible(true, true, true))
        assertTrue(AppCatalogPresentationPolicy.ordinaryVisible(true, true, null))
        assertTrue(AppCatalogPresentationPolicy.ordinaryVisible(true, false, false))
        assertTrue(AppCatalogPresentationPolicy.ordinaryVisible(false, true, false))
        assertTrue(AppCatalogPresentationPolicy.ordinaryVisible(false, false, null))
    }

    @Test fun extraPackageManagerQueriesAreLimitedToSystemInfoCandidates() {
        assertTrue(AppCatalogPresentationPolicy.shouldProbe(true, true))
        assertFalse(AppCatalogPresentationPolicy.shouldProbe(false, true))
        assertFalse(AppCatalogPresentationPolicy.shouldProbe(true, false))
    }
}
