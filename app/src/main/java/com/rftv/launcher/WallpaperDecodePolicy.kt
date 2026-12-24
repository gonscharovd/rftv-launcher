package com.rftv.launcher

/** Limits decoded bitmap dimensions independent of compressed input size. */
internal object WallpaperDecodePolicy {
    enum class Target(val maxEdge: Int, val maxPixels: Long) {
        FULL(1920, 1920L * 1080L),
        THUMBNAIL(480, 480L * 270L),
        SCREENSAVER(1920, 1920L * 1080L)
    }

    // Reject extreme source headers before asking the decoder to allocate. 8K is
    // supported; existing bundled 1920x1080 images retain their original sampling.
    private const val MAX_SOURCE_EDGE = 32768
    private const val MAX_SOURCE_PIXELS = 100_000_000L

    fun sampleSize(width: Int, height: Int, minimumSample: Int, target: Target): Int? {
        if (width <= 0 || height <= 0 || width > MAX_SOURCE_EDGE || height > MAX_SOURCE_EDGE ||
            width.toLong() * height > MAX_SOURCE_PIXELS || minimumSample <= 0) return null
        var sample = 1
        while (sample < minimumSample) {
            if (sample >= MAX_SOURCE_EDGE) return null
            sample *= 2
        }
        while (!fits((width.toLong() + sample - 1) / sample,
                (height.toLong() + sample - 1) / sample, target)) {
            if (sample >= MAX_SOURCE_EDGE) return null
            sample *= 2
        }
        return sample
    }

    fun fits(width: Long, height: Long, target: Target): Boolean =
        width > 0 && height > 0 && width <= target.maxEdge && height <= target.maxEdge &&
            width * height <= target.maxPixels
}