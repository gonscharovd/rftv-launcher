package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperCarouselPolicyTest {
    @Test
    fun carouselSkipsDisabledWallpapersAndWrapsAround() {
        assertEquals(4, WallpaperCarouselPolicy.nextEnabledIndex(1, setOf(0, 4, 7), 10))
        assertEquals(0, WallpaperCarouselPolicy.nextEnabledIndex(7, setOf(0, 4, 7), 10))
    }

    @Test
    fun cannotDisableTheLastWallpaper() {
        assertEquals(setOf(3), WallpaperCarouselPolicy.toggleEnabled(setOf(3), 3, 10))
    }

    @Test
    fun enabledWallpaperSetCanBeExpandedAndReduced() {
        assertEquals(setOf(1, 2, 4), WallpaperCarouselPolicy.toggleEnabled(setOf(1, 2), 4, 10))
        assertEquals(setOf(2), WallpaperCarouselPolicy.toggleEnabled(setOf(1, 2), 1, 10))
    }

    @Test
    fun missingPreferenceDefaultsToAllWallpapers() {
        assertEquals((0 until 10).toSet(), WallpaperCarouselPolicy.parseEnabledIndices(null, 10))
    }

    @Test
    fun emptyOrInvalidPreferenceAlsoFallsBackToAllWallpapers() {
        assertEquals((0 until 10).toSet(), WallpaperCarouselPolicy.parseEnabledIndices(emptySet(), 10))
        assertEquals((0 until 10).toSet(), WallpaperCarouselPolicy.parseEnabledIndices(setOf("bad", "20"), 10))
    }

    @Test
    fun migrationPreservesStaticWallpaperOrExplicitMembership() {
        assertEquals(setOf(7), WallpaperCarouselPolicy.initialEnabledIndices(null, false, 7, 10))
        assertEquals((0 until 10).toSet(), WallpaperCarouselPolicy.initialEnabledIndices(null, true, 7, 10))
        assertEquals(setOf(2, 8), WallpaperCarouselPolicy.initialEnabledIndices(setOf("2", "8"), false, 7, 10))
    }

    @Test
    fun intervalChoicesAreExactlyTheRequestedOptions() {
        assertEquals(listOf(1, 5, 10, 30, 60), WallpaperCarouselPolicy.INTERVAL_OPTIONS_MINUTES)
    }
}
