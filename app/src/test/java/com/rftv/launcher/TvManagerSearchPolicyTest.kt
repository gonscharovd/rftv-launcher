package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvManagerSearchPolicyTest {
    @Test fun matchesLabelAndIdCaseInsensitive() {
        assertTrue(TvManagerSearchPolicy.matches("YouTube", "Com.Example.Video", "video"))
        assertTrue(TvManagerSearchPolicy.matches("YouTube", "com.example.video", " YOUTUBE "))
        assertTrue(TvManagerSearchPolicy.matches("Телевидение", "com.example.tv", "ТЕЛЕВИД"))
        assertFalse(TvManagerSearchPolicy.matches("YouTube", "com.example.video", "launcher"))
    }

    @Test fun blankAndBoundedQuery() {
        assertTrue(TvManagerSearchPolicy.matches("x", "y", "  "))
        assertEquals(128, TvManagerSearchPolicy.normalize("a".repeat(256)).length)
    }
}
