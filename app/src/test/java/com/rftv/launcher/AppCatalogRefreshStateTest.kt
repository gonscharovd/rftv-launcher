package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class AppCatalogRefreshStateTest {
    @Test fun reconciliationDropsMissingAndHiddenAppsAndPreservesInputPlacement() {
        val result = AppCatalogRefreshState.reconcileLists(
            listOf("two", "four", "five"), listOf("one", "two", "four", "five"),
            setOf("four", "removed"), 3, true
        )
        assertEquals(listOf("two", "five"), result.favorites)
        assertEquals(setOf("four"), result.hidden)
        assertEquals(1, result.inputPosition)
    }

    @Test fun freshInventorySeedsSevenButDeliberatelyEmptyDockStaysEmpty() {
        val available = (1..10).map { "app.$it" }
        val fresh = AppCatalogRefreshState.reconcileLists(
            available, emptyList(), setOf("app.2"), Int.MAX_VALUE, false
        )
        assertEquals(available.filter { it != "app.2" }.take(7), fresh.favorites)
        assertEquals(Int.MAX_VALUE, fresh.inputPosition)
        val initialized = AppCatalogRefreshState.reconcileLists(
            available, emptyList(), emptySet(), Int.MAX_VALUE, true
        )
        assertTrue(initialized.favorites.isEmpty())
        assertEquals(Int.MAX_VALUE, initialized.inputPosition)
    }

    @Test fun freshDockRanksInstalledPopularAppsWithoutChangingExistingDock() {
        val installed = listOf("app.a", "ru.rt.video.app.tv", "ru.kinopoisk.tv", "ru.more.play",
            "tv.okko.androidtv", "com.netflix.ninja", "com.google.android.youtube.tv", "ru.ivi.client", "hidden")
        val fresh = AppCatalogRefreshState.reconcileLists(installed, emptyList(), setOf("hidden"),
            Int.MAX_VALUE, false)
        assertEquals(listOf("com.google.android.youtube.tv", "ru.kinopoisk.tv", "tv.okko.androidtv",
            "ru.ivi.client", "ru.rt.video.app.tv", "com.netflix.ninja"), fresh.favorites)
        assertEquals(listOf("app.a", "ru.more.play"), AppCatalogRefreshState.reconcileLists(
            installed, listOf("app.a", "ru.more.play"), emptySet(), 1, true).favorites)
        val hidden = AppCatalogRefreshState.reconcileLists(installed, emptyList(),
            setOf("com.google.android.youtube.tv", "tv.okko.androidtv"), Int.MAX_VALUE, false)
        assertFalse("com.google.android.youtube.tv" in hidden.favorites)
        assertFalse("ru.more.play" in hidden.favorites)
        assertEquals(listOf("ru.rutube.app.tv"), AppCatalogPolicy.seedPopularFavorites(
            listOf("rtb.mobile.android", "ru.rutube.app.tv")))
        assertTrue(AppCatalogPolicy.seedPopularFavorites(emptyList()).isEmpty())
    }

    @Test fun emptyResponsePreservesDockAndDoesNotInventShortcuts() {
        val retained = AppCatalogRefreshState.reconcileLists(emptyList(), listOf("old"), setOf("hidden"), 1, true)
        assertEquals(listOf("old"), retained.favorites)
        assertEquals(setOf("hidden"), retained.hidden)
        assertEquals(1, retained.inputPosition)
        assertTrue(AppCatalogRefreshState.reconcileLists(emptyList(), emptyList(), emptySet(), 0, false).favorites.isEmpty())
    }

    @Test fun ordinaryCatalogExclusionDoesNotPruneSavedFavoritesHiddenAppsOrInputPosition() {
        val full = listOf("service", "ordinary", "hidden")
        val ordinary = listOf("ordinary")
        val retained = AppCatalogRefreshState.reconcileLists(full, listOf("service", "ordinary"),
            setOf("hidden"), 1, true, ordinary)
        assertEquals(listOf("service", "ordinary"), retained.favorites)
        assertEquals(setOf("hidden"), retained.hidden)
        assertEquals(1, retained.inputPosition)
        val afterRecreation = AppCatalogRefreshState.reconcileLists(full, retained.favorites,
            retained.hidden, retained.inputPosition, true, ordinary)
        assertEquals(retained, afterRecreation)
        val uninstall = AppCatalogRefreshState.reconcileLists(full - "service", retained.favorites,
            retained.hidden, retained.inputPosition, true, ordinary)
        assertEquals(listOf("ordinary"), uninstall.favorites)
        assertEquals(0, uninstall.inputPosition)
        val fresh = AppCatalogRefreshState.reconcileLists(full, emptyList(), emptySet(),
            Int.MAX_VALUE, false, ordinary)
        assertEquals(ordinary, fresh.favorites)
    }

    @Test fun anOlderDeliveryCannotConsumeANewerInvalidationForTheSamePackage() {
        val state = AppCatalogRefreshState()
        state.noteArtworkChange("one")
        state.noteArtworkChange("two")
        val first = state.beginRequest(false, null)
        state.noteArtworkChange("one")
        state.noteArtworkChange("three")
        val before = state.beginAcceptedResult(first)
        assertEquals(setOf("two"), before.invalidatedArtwork)
        state.markArtworkApplied(first)
        val latest = state.beginRequest(false, null)
        assertEquals(setOf("one", "three"), state.beginAcceptedResult(latest).invalidatedArtwork)
        state.markArtworkApplied(latest)
        assertTrue(state.beginAcceptedResult(latest).invalidatedArtwork.isEmpty())
    }

    @Test fun forcedRebindSurvivesCoalescingUntilAcceptedDelivery() {
        val state = AppCatalogRefreshState()
        state.beginRequest(true, null)
        val current = state.beginRequest(false, null)
        assertTrue(state.beginAcceptedResult(current).forceDockRebuild)
        assertFalse(state.beginAcceptedResult(current).forceDockRebuild)
    }

    @Test fun latestNonNullCompletionIsDeliveredOnceAndCanRequestAnotherRefresh() {
        val state = AppCatalogRefreshState()
        val calls = mutableListOf<String>()
        state.beginRequest(false) { calls.add("old") }
        state.beginRequest(false) {
            calls.add("new")
            state.beginRequest(false) { calls.add("follow-up") }
        }
        state.beginRequest(false, null)
        state.takeCompletion()?.invoke()
        assertEquals(listOf("new"), calls)
        state.takeCompletion()?.invoke()
        assertEquals(listOf("new", "follow-up"), calls)
        assertNull(state.takeCompletion())
    }

    @Test fun failureDiscardsCompletionAndForceButPreservesDirtyArtwork() {
        val state = AppCatalogRefreshState()
        state.noteArtworkChange("one")
        state.beginRequest(true) { fail("Failed request must not complete") }
        state.discardPendingRequest()
        assertNull(state.takeCompletion())
        val revision = state.beginRequest(false, null)
        val accepted = state.beginAcceptedResult(revision)
        assertFalse(accepted.forceDockRebuild)
        assertEquals(setOf("one"), accepted.invalidatedArtwork)
    }

    @Test fun invalidationDuringUiDeliverySurvivesMarkApplied() {
        val state = AppCatalogRefreshState()
        state.noteArtworkChange("one")
        val revision = state.beginRequest(false, null)
        assertEquals(setOf("one"), state.beginAcceptedResult(revision).invalidatedArtwork)
        state.noteArtworkChange("one")
        state.markArtworkApplied(revision)
        assertEquals(setOf("one"), state.beginAcceptedResult(state.beginRequest(false, null)).invalidatedArtwork)
        state.beginRequest(false) { fail("Destroyed owner must not complete") }
        state.discardCompletion()
        assertNull(state.takeCompletion())
    }
}
