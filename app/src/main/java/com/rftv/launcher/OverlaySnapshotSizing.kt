package com.rftv.launcher

import kotlin.math.min

internal data class OverlaySnapshotSize(val width: Int, val height: Int)

internal object OverlaySnapshotSizing {
    fun matchesSelection(requested: String?, displayed: String?): Boolean =
        requested != null && requested == displayed

    fun fit(width: Int, height: Int, maxWidth: Int = 480): OverlaySnapshotSize {
        require(width > 0 && height > 0 && maxWidth > 0)
        val scale = min(1f, maxWidth / width.toFloat())
        return OverlaySnapshotSize(
            width = (width * scale).toInt().coerceAtLeast(1),
            height = (height * scale).toInt().coerceAtLeast(1)
        )
    }
}

/** Geometry and actual pixel generation identify a single reusable Dock crop. */
internal data class DockBackdropKey(
    val selection: String,
    val bitmapGeneration: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val outputSize: OverlaySnapshotSize
)
