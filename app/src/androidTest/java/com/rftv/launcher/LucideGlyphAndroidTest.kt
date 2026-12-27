package com.rftv.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LucideGlyphAndroidTest {
    @Test
    fun allBundledGlyphsRenderAndTintAtTvSizes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val icons = listOf("wifi", "bluetooth", "theme", "memory", "clock", "settings",
                "tv", "input", "weather", "apps", "info")
                .map { RftvControlIconView(context, it) } +
                listOf(null, 0, 2, 3, 45, 53, 63, 73, 95)
                    .map { RftvWeatherIconView(context, it, Color.WHITE) }
            for (icon in icons) {
                for (side in listOf(14, 21, 28, 35, 96)) {
                    icon.layout(0, 0, side + 10, side)
                    for (tint in listOf(0xFFF9FBFF.toInt(), 0xFF20252C.toInt())) {
                        icon.setTint(tint)
                        val bitmap = Bitmap.createBitmap(side + 10, side, Bitmap.Config.ARGB_8888)
                        try {
                            icon.draw(Canvas(bitmap))
                            val pixels = IntArray(bitmap.width * bitmap.height)
                            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                            val visible = pixels.withIndex().filter { Color.alpha(it.value) >= 180 }
                            assertTrue("Empty icon ${icon.glyphResource} at $side", visible.size >= 4)
                            assertTrue("Icon tint not applied", visible.any {
                                kotlin.math.abs(Color.red(it.value) - Color.red(tint)) <= 2 &&
                                kotlin.math.abs(Color.green(it.value) - Color.green(tint)) <= 2 &&
                                kotlin.math.abs(Color.blue(it.value) - Color.blue(tint)) <= 2
                            })
                            assertTrue("Icon must fit its centered square", visible.all {
                                it.index % bitmap.width in 5 until 5 + side
                            })
                            assertEquals(tint, icon.glyphTint)
                            assertFalse(icon.isFocusable)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
    }

    @Test
    fun weatherChangesResourceWithoutLosingTintOrFocusPolicy() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val icon = RftvWeatherIconView(instrumentation.targetContext, null, Color.WHITE)
            icon.setTint(Color.DKGRAY)
            icon.setWeatherCode(73)
            assertEquals(R.drawable.lucide_cloud_snow, icon.glyphResource)
            assertEquals(Color.DKGRAY, icon.glyphTint)
            assertEquals("Снег", icon.contentDescription)
            icon.setWeatherCode(63)
            assertEquals(R.drawable.lucide_cloud_rain, icon.glyphResource)
            assertEquals(Color.DKGRAY, icon.glyphTint)
            icon.setWeatherCode(null)
            assertEquals(R.drawable.lucide_cloud_sun, icon.glyphResource)
            assertFalse(icon.isFocusable)
        }
    }
}
