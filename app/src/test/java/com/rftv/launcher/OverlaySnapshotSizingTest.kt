package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlaySnapshotSizingTest {
    @Test
    fun oldWallpaperCannotBeCachedUnderNewSelection() {
        assertFalse(OverlaySnapshotSizing.matchesSelection("night:1", "day:1"))
        assertFalse(OverlaySnapshotSizing.matchesSelection(null, null))
        assertFalse(OverlaySnapshotSizing.matchesSelection("night:1", null))
        assertTrue(OverlaySnapshotSizing.matchesSelection("night:1", "night:1"))
    }

    @Test
    fun dockCropKeyChangesForNewPixelsOrGeometry() {
        val key = DockBackdropKey("day:1", 10, 0, 0, 400, 60, OverlaySnapshotSize(400, 60))
        assertEquals(key, key.copy())
        assertNotEquals(key, key.copy(bitmapGeneration = 11))
        assertNotEquals(key, key.copy(right = 420))
        assertNotEquals(key, key.copy(selection = "night:1"))
        assertNotEquals(key, key.copy(outputSize = OverlaySnapshotSize(300, 45)))
    }

    @Test
    fun fullHdIsRenderedDirectlyAtQuarterLinearResolution() {
        assertEquals(OverlaySnapshotSize(480, 270), OverlaySnapshotSizing.fit(1920, 1080))
    }

    @Test
    fun hdAndSmallerSourcesAreNotUpscaled() {
        assertEquals(OverlaySnapshotSize(480, 270), OverlaySnapshotSizing.fit(1280, 720))
        assertEquals(OverlaySnapshotSize(384, 216), OverlaySnapshotSizing.fit(384, 216))
    }

    @Test
    fun portraitSourceKeepsAspectRatio() {
        assertEquals(OverlaySnapshotSize(480, 853), OverlaySnapshotSizing.fit(1080, 1920))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyDimensions() {
        OverlaySnapshotSizing.fit(0, 1080)
    }
}
