package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseVersionPolicyTest {
    @Test
    fun comparesNumericSegmentsInsteadOfLexicographicText() {
        assertEquals(1, ReleaseVersionPolicy.compare("v0.9.17", "0.9.16"))
        assertEquals(-1, ReleaseVersionPolicy.compare("v0.9.9", "0.9.16"))
        assertEquals(0, ReleaseVersionPolicy.compare("v0.9.16", "0.9.16"))
    }

    @Test
    fun missingTrailingSegmentsAreTreatedAsZero() {
        assertEquals(0, ReleaseVersionPolicy.compare("v1.2", "1.2.0"))
        assertEquals(1, ReleaseVersionPolicy.compare("v1.2.1", "1.2"))
    }
}
