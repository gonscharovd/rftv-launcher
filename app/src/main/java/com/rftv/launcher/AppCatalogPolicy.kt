package com.rftv.launcher

internal object AppCatalogPolicy {
    /** Seed default favorites only on first initialization, never after a deliberate empty choice. */
    fun shouldSeedDefaultFavorites(favoritesEmpty: Boolean, initialized: Boolean): Boolean =
        favoritesEmpty && !initialized

    /** Keep up to four rows in the first viewport, expanding cells when the catalog is sparse. */
    fun columnsFor(appCount: Int, maxColumns: Int = 6, preferredRows: Int = 4): Int {
        if (appCount <= 0) return 1
        val desiredColumns = kotlin.math.ceil(kotlin.math.sqrt(appCount * 1.5)).toInt()
        return desiredColumns.coerceIn(1, maxColumns.coerceAtLeast(1))
    }

    fun rowsFor(appCount: Int, columns: Int): Int {
        if (appCount <= 0) return 0
        val safeColumns = columns.coerceAtLeast(1)
        return (appCount + safeColumns - 1) / safeColumns
    }

    fun tileHeightUnits(rows: Int, preferredRows: Int = 4, baseTileHeight: Int = 100, maxTileHeight: Int = 240): Int {
        if (rows <= 0) return baseTileHeight
        return (preferredRows.coerceAtLeast(1) * baseTileHeight / rows)
            .coerceIn(baseTileHeight, maxTileHeight.coerceAtLeast(baseTileHeight))
    }

    fun iconSizeUnits(tileHeight: Int, baseTileHeight: Int = 100, baseIconSize: Int = 56, maxIconSize: Int = 88): Int =
        (baseIconSize + (tileHeight - baseTileHeight) / 4).coerceIn(baseIconSize, maxIconSize)
}
