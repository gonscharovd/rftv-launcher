package com.rftv.launcher

/**
 * Main-thread state for inventory refresh delivery. LatestRequestTask owns request
 * cancellation; this state keeps package-change artwork revisions and UI callbacks
 * independent of PackageManager, executors and views.
 */
internal class AppCatalogRefreshState {
    data class AcceptedResult(
        val forceDockRebuild: Boolean,
        val invalidatedArtwork: Set<String>
    )

    data class ReconciledLists(
        val favorites: List<String>,
        val hidden: Set<String>,
        val inputPosition: Int
    )

    companion object {
        /** Reconcile preferences after a successful inventory, preserving user order. */
        fun reconcileLists(
            orderedAvailable: List<String>,
            previousFavorites: List<String>,
            previousHidden: Set<String>,
            previousInputPosition: Int,
            initialized: Boolean,
            defaultFavoritesCandidates: List<String> = orderedAvailable
        ): ReconciledLists {
            // An empty/partial OEM response is not evidence that saved shortcuts
            // were removed. Don't discard the configuration or consume first run.
            if (orderedAvailable.isEmpty()) return ReconciledLists(
                previousFavorites, previousHidden, previousInputPosition)
            val available = orderedAvailable.toSet()
            val retained = AppCatalogPolicy.retainedFavorites(previousFavorites, previousHidden, available)
            val inputPosition = if (previousInputPosition == Int.MAX_VALUE) Int.MAX_VALUE
                else previousFavorites.take(previousInputPosition).count { it in retained }
            val hidden = previousHidden.intersect(available)
            val favorites = if (AppCatalogPolicy.shouldSeedDefaultFavorites(retained.isEmpty(), initialized))
                AppCatalogPolicy.seedPopularFavorites(defaultFavoritesCandidates.filter { it in available && it !in hidden }) else retained
            return ReconciledLists(favorites, hidden, inputPosition)
        }
    }

    private var artworkRevision = 0L
    private val dirtyArtwork = mutableMapOf<String, Long>()
    private var pendingForcedDockRebuild = false
    private var pendingCompletion: (() -> Unit)? = null

    fun noteArtworkChange(packageId: String) {
        dirtyArtwork[packageId] = ++artworkRevision
    }

    /** Coalesced refreshes keep the latest non-null completion and any forced rebind. */
    fun beginRequest(forceDockRebuild: Boolean, onLoaded: (() -> Unit)?): Long {
        if (onLoaded != null) pendingCompletion = onLoaded
        pendingForcedDockRebuild = pendingForcedDockRebuild || forceDockRebuild
        return artworkRevision
    }

    fun beginAcceptedResult(requestedRevision: Long): AcceptedResult {
        val forced = pendingForcedDockRebuild
        pendingForcedDockRebuild = false
        return AcceptedResult(forced, dirtyArtwork.filterValues { it <= requestedRevision }.keys.toSet())
    }

    /** A later broadcast must survive delivery of an earlier accepted scan. */
    fun markArtworkApplied(requestedRevision: Long) {
        val iterator = dirtyArtwork.entries.iterator()
        while (iterator.hasNext()) if (iterator.next().value <= requestedRevision) iterator.remove()
    }

    fun takeCompletion(): (() -> Unit)? {
        val completion = pendingCompletion
        pendingCompletion = null
        return completion
    }

    fun discardCompletion() {
        pendingCompletion = null
    }

    /** A failed inventory scan cannot consume package-change revisions. */
    fun discardPendingRequest() {
        discardCompletion()
        pendingForcedDockRebuild = false
    }
}
