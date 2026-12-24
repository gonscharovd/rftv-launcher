package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class WallpaperDecodePolicyTest {
    @Test fun bundledPhotosKeepCurrentQuality() {
        assertEquals(2, WallpaperDecodePolicy.sampleSize(1920, 1080, 2, WallpaperDecodePolicy.Target.FULL))
        assertEquals(4, WallpaperDecodePolicy.sampleSize(1920, 1080, 4, WallpaperDecodePolicy.Target.THUMBNAIL))
        assertEquals(2, WallpaperDecodePolicy.sampleSize(1920, 1080, 2, WallpaperDecodePolicy.Target.SCREENSAVER))
        assertEquals(1, WallpaperDecodePolicy.sampleSize(480, 270, 1, WallpaperDecodePolicy.Target.THUMBNAIL))
    }

    @Test fun highResolutionInputIsBoundedWithoutChangingAspectRatio() {
        assertEquals(2, WallpaperDecodePolicy.sampleSize(3840, 2160, 2, WallpaperDecodePolicy.Target.FULL))
        assertEquals(4, WallpaperDecodePolicy.sampleSize(7680, 4320, 2, WallpaperDecodePolicy.Target.FULL))
        assertEquals(16, WallpaperDecodePolicy.sampleSize(7680, 4320, 4, WallpaperDecodePolicy.Target.THUMBNAIL))
        assertEquals(4, WallpaperDecodePolicy.sampleSize(4096, 4096, 1, WallpaperDecodePolicy.Target.FULL))
    }

    @Test fun invalidExtremeAndOverflowingHeadersFailClosed() {
        assertNull(WallpaperDecodePolicy.sampleSize(0, 100, 1, WallpaperDecodePolicy.Target.FULL))
        assertNull(WallpaperDecodePolicy.sampleSize(Int.MAX_VALUE, Int.MAX_VALUE, 1, WallpaperDecodePolicy.Target.FULL))
        assertNull(WallpaperDecodePolicy.sampleSize(16384, 16384, 1, WallpaperDecodePolicy.Target.FULL))
        assertFalse(WallpaperDecodePolicy.fits(1921, 1080, WallpaperDecodePolicy.Target.FULL))
        assertFalse(WallpaperDecodePolicy.fits(1920, 1920, WallpaperDecodePolicy.Target.FULL))
    }
}