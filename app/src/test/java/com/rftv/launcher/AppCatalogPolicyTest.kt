package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCatalogPolicyTest {
    @Test
    fun seedsDefaultsOnlyForAnUninitializedEmptyFavoritesList() {
        assertTrue(AppCatalogPolicy.shouldSeedDefaultFavorites(favoritesEmpty = true, initialized = false))
        assertFalse(AppCatalogPolicy.shouldSeedDefaultFavorites(favoritesEmpty = true, initialized = true))
        assertFalse(AppCatalogPolicy.shouldSeedDefaultFavorites(favoritesEmpty = false, initialized = false))
        assertFalse(AppCatalogPolicy.shouldSeedDefaultFavorites(favoritesEmpty = false, initialized = true))
    }

    @Test
    fun adaptiveGridTargetsFourRowsAndCapsAtSixColumns() {
        assertEquals(1, AppCatalogPolicy.columnsFor(1))
        assertEquals(2, AppCatalogPolicy.columnsFor(2))
        assertEquals(3, AppCatalogPolicy.columnsFor(4))
        assertEquals(3, AppCatalogPolicy.columnsFor(6))
        assertEquals(5, AppCatalogPolicy.columnsFor(12))
        assertEquals(5, AppCatalogPolicy.columnsFor(16))
        assertEquals(6, AppCatalogPolicy.columnsFor(20))
        assertEquals(6, AppCatalogPolicy.columnsFor(24))
        assertEquals(5, AppCatalogPolicy.rowsFor(25, 6))
    }

    @Test
    fun sparseCatalogExpandsTilesAndIconsWithoutShrinkingDenseGrid() {
        assertEquals(100, AppCatalogPolicy.tileHeightUnits(4))
        assertEquals(200, AppCatalogPolicy.tileHeightUnits(2))
        assertEquals(240, AppCatalogPolicy.tileHeightUnits(1))
        assertEquals(100, AppCatalogPolicy.tileHeightUnits(6))
        assertEquals(56, AppCatalogPolicy.iconSizeUnits(100))
        assertEquals(81, AppCatalogPolicy.iconSizeUnits(200))
        assertEquals(88, AppCatalogPolicy.iconSizeUnits(240))
    }
}
