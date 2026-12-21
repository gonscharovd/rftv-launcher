package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import java.util.concurrent.CancellationException
import org.junit.Test

class GlassBackdropTest {
    @Test
    fun boxBlurKeepsDimensionsAndSoftensHighContrastPixels() {
        val width = 8
        val height = 8
        val source = IntArray(width * height) { index ->
            if ((index % width) < width / 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt()
        }

        val result = GlassBackdrop.blurPixels(source, width, height, radius = 1, passes = 2)

        assertEquals(width * height, result.size)
        assertNotEquals(source[3 * width + 3], result[3 * width + 3])
        assertTrue(result.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun blurPixelsInPlaceMutatesAndReturnsTheSameBuffer() {
        val width = 8
        val height = 8
        val pixels = IntArray(width * height) { index ->
            if ((index % width) < width / 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt()
        }
        val originalCenter = pixels[3 * width + 3]

        val result = GlassBackdrop.blurPixelsInPlace(pixels, width, height, radius = 1, passes = 2)

        assertSame(pixels, result)
        assertNotEquals(originalCenter, pixels[3 * width + 3])
        assertTrue(pixels.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun copyBasedBlurDoesNotMutateTheCallerBuffer() {
        val width = 8
        val height = 8
        val source = IntArray(width * height) { index ->
            if ((index % width) < width / 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt()
        }
        val original = source.copyOf()

        val result = GlassBackdrop.blurPixels(source, width, height, radius = 1, passes = 2)

        assertArrayEquals(original, source)
        assertNotSame(source, result)
    }

    @Test
    fun blurPixelsStopsWhenWorkerIsInterrupted() {
        Thread.currentThread().interrupt()
        try {
            assertThrows(CancellationException::class.java) {
                GlassBackdrop.blurPixels(IntArray(16) { 0xFF336699.toInt() }, 4, 4)
            }
        } finally {
            Thread.interrupted()
        }
    }

    @Test
    fun rejectsMismatchedPixelBuffer() {
        assertThrows(IllegalArgumentException::class.java) {
            GlassBackdrop.blurPixels(intArrayOf(0), 2, 2)
        }
    }
}
