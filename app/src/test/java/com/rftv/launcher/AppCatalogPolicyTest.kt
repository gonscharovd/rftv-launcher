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
    fun initialDockFocusIsNotAllowedToOverrideNavigationDuringInventoryLoad() {
        assertTrue(AppCatalogPolicy.shouldFocusInitialDock(
            wasHome = true, previousInventoryEmpty = true, userInteractedBeforeLoad = false
        ))
        assertFalse(AppCatalogPolicy.shouldFocusInitialDock(
            wasHome = true, previousInventoryEmpty = true, userInteractedBeforeLoad = true
        ))
        assertFalse(AppCatalogPolicy.shouldFocusInitialDock(
            wasHome = false, previousInventoryEmpty = true, userInteractedBeforeLoad = false
        ))
        assertFalse(AppCatalogPolicy.shouldFocusInitialDock(
            wasHome = true, previousInventoryEmpty = false, userInteractedBeforeLoad = false
        ))
    }

    @Test
    fun onlyChangedVisibleDockBindingsOrArtworkNeedRebuilding() {
        val before = listOf("app.one" to "One", "app.two" to "Two")
        fun rebuild(after: List<Pair<String, String>> = before, dirty: Set<String> = emptySet(),
                    loaded: Boolean = true, forced: Boolean = false) =
            AppCatalogPolicy.shouldRebindDock(loaded, forced, before, after, dirty)
        assertFalse(rebuild())
        assertFalse(rebuild(dirty = setOf("app.unrelated")))
        assertTrue(rebuild(dirty = setOf("app.one")))
        assertTrue(rebuild(after = before.reversed()))
        assertTrue(rebuild(after = listOf("app.one" to "Renamed", "app.two" to "Two")))
        assertTrue(rebuild(after = before.take(1)))
        assertTrue(rebuild(loaded = false))
        assertTrue(rebuild(forced = true))
    }

    @Test
    fun largeCatalogJumpRangesCoverAllAppsWithoutChangingOrder() {
        for (size in listOf(0, 1, 39)) assertTrue(AppCatalogPolicy.jumpStarts(size).isEmpty())
        for (size in listOf(40, 50, 80, 100, 250)) {
            val starts = AppCatalogPolicy.jumpStarts(size)
            assertEquals(0, starts.first())
            assertTrue(starts.size in 2..8)
            val covered = starts.flatMapIndexed { index, start ->
                (start until (starts.getOrNull(index + 1) ?: size)).toList()
            }
            assertEquals((0 until size).toList(), covered)
        }
    }

    @Test
    fun adaptiveGridTargetsFourRowsAndCapsAtFourColumns() {
        assertEquals(1, AppCatalogPolicy.columnsFor(1))
        assertEquals(2, AppCatalogPolicy.columnsFor(2))
        assertEquals(3, AppCatalogPolicy.columnsFor(4))
        assertEquals(3, AppCatalogPolicy.columnsFor(6))
        assertEquals(4, AppCatalogPolicy.columnsFor(12))
        assertEquals(4, AppCatalogPolicy.columnsFor(16))
        assertEquals(4, AppCatalogPolicy.columnsFor(20))
        assertEquals(4, AppCatalogPolicy.columnsFor(24))
        assertEquals(7, AppCatalogPolicy.rowsFor(25, 4))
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

    @Test
    fun retainedFavoritesPreserveUserOrderAndRemoveHiddenOrMissingApps() {
        assertEquals(
            listOf("com.third", "com.first"),
            AppCatalogPolicy.retainedFavorites(
                favorites = listOf("com.third", "com.hidden", "com.missing", "com.first"),
                hiddenPackages = setOf("com.hidden"),
                availablePackages = setOf("com.third", "com.hidden", "com.first")
            )
        )
    }

    @Test
    fun focusPolicyKeepsExistingPackageAndChoosesNearestSurvivor() {
        val oldOrder = listOf("com.a", "com.b", "com.c", "com.d")
        val available = listOf("com.a", "com.d")
        assertEquals("com.a", AppCatalogPolicy.resolveFocusPackage("com.a", oldOrder, available))
        assertEquals("com.d", AppCatalogPolicy.resolveFocusPackage("com.c", oldOrder, available))
    }

    @Test
    fun focusPolicyFallsBackToFirstAvailableWhenOldOrderIsUnknown() {
        assertEquals(
            "com.next",
            AppCatalogPolicy.resolveFocusPackage("com.removed", emptyList(), listOf("com.next", "com.last"))
        )
        assertEquals(null, AppCatalogPolicy.resolveFocusPackage("com.removed", emptyList(), emptyList()))
    }
}
