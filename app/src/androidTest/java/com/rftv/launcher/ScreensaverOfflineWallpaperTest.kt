package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ScreensaverOfflineWallpaperTest {
    @Test
    fun dayAndNightWallpaperLoadFromBundledAssetsWithoutCache() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val absentCache = File(context.cacheDir, "rftv-absent-wallpaper-cache-${System.nanoTime()}")
        assertFalse(absentCache.exists())
        for (dark in listOf(false, true)) {
            val result = ScreensaverWallpaperLoader.load(context, dark, 0, absentCache)
            assertNotNull("Selected bundled wallpaper must load without cache or network", result)
            val bitmap = requireNotNull(result)
            try {
                assertEquals(480, bitmap.width)
                assertEquals(270, bitmap.height)
                assertFalse("Offline fallback must not create persistent copies", absentCache.exists())
            } finally {
                bitmap.recycle()
            }
        }
    }
}
