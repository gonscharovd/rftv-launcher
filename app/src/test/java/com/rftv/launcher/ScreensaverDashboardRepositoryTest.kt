package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensaverDashboardRepositoryTest {
    @Test
    fun cacheFreshnessRejectsMissingFutureAndExpiredTimestamps() {
        val now = 1_000_000L
        assertTrue(ScreensaverDashboardRepository.isSourceFresh(now - 1_000L, now))
        assertFalse(ScreensaverDashboardRepository.isSourceFresh(0L, now))
        assertFalse(ScreensaverDashboardRepository.isSourceFresh(now + 1L, now))
        assertFalse(ScreensaverDashboardRepository.isSourceFresh(now - 15 * 60_000L, now))
    }
    @Test
    fun currencyRatesAreFormattedForRussianTvLocale() {
        assertEquals("USD  91,25 ₽\nEUR  99,50 ₽", ScreensaverDashboardRepository.formatRates(91.25, 99.5))
    }

    @Test
    fun newsFeedsAreMergedDeduplicatedAndLimitedToHeadlines() {
        val merged = ScreensaverDashboardRepository.mergeNewsFeeds(
            listOf(
                listOf("Главная новость", "Важная новость"),
                listOf("Главная новость", "Ещё одна новость", "Новости"),
                listOf("Третья лента сообщает", "Ещё одна новость")
            ),
            limit = 3
        )
        assertEquals(listOf("Главная новость", "Третья лента сообщает", "Важная новость"), merged)
    }

    @Test
    fun currencyRateParserRespectsNominalAndCommaDecimalSeparator() {
        assertEquals(9.125, ScreensaverDashboardRepository.parseCurrencyRate("91,25", "10")!!, 0.0001)
        assertEquals(91.25, ScreensaverDashboardRepository.parseCurrencyRate("91,25", "1")!!, 0.0001)
        assertEquals(null, ScreensaverDashboardRepository.parseCurrencyRate("bad", "1"))
        assertEquals(null, ScreensaverDashboardRepository.parseCurrencyRate("91,25", "0"))
    }

    @Test
    fun newsMergeCanReturnSevenDistinctHeadlines() {
        val merged = ScreensaverDashboardRepository.mergeNewsFeeds(
            listOf(
                listOf("Россия 1", "Россия 2", "Россия 3", "Россия 4", "Россия 5", "Россия 6", "Россия 7"),
                listOf("Мир 1", "Мир 2", "Мир 3", "Мир 4", "Мир 5", "Мир 6", "Мир 7")
            ),
            limit = 7
        )
        assertEquals(7, merged.size)
        assertEquals(7, merged.distinct().size)
    }

    @Test
    fun unifiedNewsFeedInterleavesRussiaAndWorldAndShowsSixItems() {
        val merged = ScreensaverDashboardRepository.mergeNewsFeeds(
            listOf(
                listOf("Россия 1", "Россия 2", "Россия 3", "Россия 4"),
                listOf("Мир 1", "Мир 2", "Мир 3", "Мир 4")
            ),
            limit = 6
        )
        assertEquals(
            listOf("Россия 1", "Мир 1", "Россия 2", "Мир 2", "Россия 3", "Мир 3"),
            merged
        )
    }

    @Test
    fun googleNewsSourceSuffixIsRemovedButEditorialHyphensArePreserved() {
        assertEquals(
            "Заголовок - с важным дефисом",
            ScreensaverDashboardRepository.normalizeNewsTitle("Заголовок - с важным дефисом", false)
        )
        assertEquals(
            "Главная новость",
            ScreensaverDashboardRepository.normalizeNewsTitle("Главная новость - РИА Новости", true)
        )
    }

    @Test
    fun screensaverUsesSeveralIndependentNewsSourcesPerRegion() {
        assertTrue(ScreensaverDashboardRepository.RUSSIA_NEWS_FEEDS.size >= 3)
        assertTrue(ScreensaverDashboardRepository.WORLD_NEWS_FEEDS.size >= 3)
    }

}
