package com.rftv.launcher

internal object AppCatalogPolicy {
    /** Seed default favorites only on first initialization, never after a deliberate empty choice. */
    fun shouldSeedDefaultFavorites(favoritesEmpty: Boolean, initialized: Boolean): Boolean =
        favoritesEmpty && !initialized

    /**
     * A curated starter order, not a local usage history or permission to install.
     * Russian subscriptions: ICMR/TelecomDaily (Kinopoisk, Okko, Ivi, Wink, KION);
     * international TV viewing: Nielsen (YouTube, Netflix, Prime Video).
     * Exact IDs only; the caller provides already launchable, visible installed apps.
     * No rank is used once the user initializes the dock.
     */
    private val starterServices = listOf(
        listOf("com.google.android.youtube.tv"),
        listOf("ru.kinopoisk.tv"),
        listOf("tv.okko.androidtv"),
        listOf("ru.ivi.client"),
        listOf("com.vk.tv"),
        listOf("ru.rutube.app.tv"),
        listOf("ru.rt.video.app.tv"),
        listOf("ru.mts.mtstv"),
        listOf("com.netflix.ninja"),
        listOf("com.amazon.amazonvideo.livingroom"),
        listOf("com.disney.disneyplus"),
        listOf("com.google.android.youtube.tvkids"),
        listOf("com.google.android.youtube.tvmusic")
    )

    fun seedPopularFavorites(installedVisible: List<String>, limit: Int = 7): List<String> {
        val installed = installedVisible.distinct()
        val known = starterServices.flatten().toSet()
        val preferred = starterServices.mapNotNull { variants ->
            variants.firstOrNull { it in installed }
        }
        // A TV without any known service still gets its ordinary app shortcuts.
        // Otherwise do not pad the dock with less useful or mobile variants.
        return (if (preferred.isEmpty()) installed.filterNot { it in known } else preferred)
            .take(limit.coerceAtLeast(0))
    }

    /** Focus the initial Dock only when the user has not navigated before inventory arrives. */
    fun shouldFocusInitialDock(
        wasHome: Boolean,
        previousInventoryEmpty: Boolean,
        userInteractedBeforeLoad: Boolean
    ): Boolean = wasHome && previousInventoryEmpty && !userInteractedBeforeLoad

    /** A background inventory may update other apps without replacing live Dock
     * views. A changed visible label/order/artwork or explicit Details refresh
     * still rebuilds; the latest launch intents are applied independently.
     */
    fun shouldRebindDock(alreadyLoaded: Boolean, forced: Boolean,
                         before: List<Pair<String, String>>, after: List<Pair<String, String>>,
                         invalidatedArtwork: Set<String>): Boolean =
        !alreadyLoaded || forced || before != after || after.any { (packageName, _) -> packageName in invalidatedArtwork }

    /** Jump ranges index the existing sorted grid, never reorder or filter its apps.
     * Keep the menu short enough for remote control even on a very large catalogue. */
    fun jumpStarts(appCount: Int): List<Int> {
        if (appCount < 40) return emptyList()
        val stepSize = maxOf(12, ((appCount.toLong() + 7L) / 8L).toInt())
        return (0 until appCount step stepSize).toList()
    }

    /** Keep up to four rows in the first viewport, expanding cells when the catalog is sparse. */
    fun columnsFor(appCount: Int, maxColumns: Int = 4): Int {
        if (appCount <= 1) return 1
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

    /** Keep the user's existing order while dropping apps that are no longer launchable or are hidden. */
    fun retainedFavorites(
        favorites: List<String>,
        hiddenPackages: Set<String>,
        availablePackages: Set<String>
    ): List<String> = favorites.filter { it in availablePackages && it !in hiddenPackages }

    /**
     * Preserve the focused package when possible. If it disappeared, choose the closest
     * surviving item in the previous order (prefer the next item on an equal-distance tie).
     */
    fun resolveFocusPackage(
        focusedPackage: String?,
        previousOrder: List<String>,
        availableOrder: List<String>
    ): String? {
        if (availableOrder.isEmpty()) return null
        if (focusedPackage != null && focusedPackage in availableOrder) return focusedPackage
        val oldIndex = focusedPackage?.let(previousOrder::indexOf) ?: -1
        if (oldIndex < 0) return availableOrder.first()
        for (distance in 1..previousOrder.size) {
            val next = previousOrder.getOrNull(oldIndex + distance)
            if (next != null && next in availableOrder) return next
            val previous = previousOrder.getOrNull(oldIndex - distance)
            if (previous != null && previous in availableOrder) return previous
        }
        return availableOrder.first()
    }
}
