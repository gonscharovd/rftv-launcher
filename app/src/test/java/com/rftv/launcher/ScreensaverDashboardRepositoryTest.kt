package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensaverDashboardRepositoryTest {
    @Test
    fun weatherCodesAreMappedToReadableConditions() {
        assertEquals("Ясно", ScreensaverDashboardRepository.weatherDescription(0))
        assertEquals("Переменная облачность", ScreensaverDashboardRepository.weatherDescription(2))
        assertEquals("Туман", ScreensaverDashboardRepository.weatherDescription(45))
        assertEquals("Дождь", ScreensaverDashboardRepository.weatherDescription(61))
        assertEquals("Снег", ScreensaverDashboardRepository.weatherDescription(73))
        assertEquals("Гроза", ScreensaverDashboardRepository.weatherDescription(95))
    }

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
                listOf("Главная новость - Источник A", "Важная новость"),
                listOf("Главная новость - Источник B", "Ещё одна новость", "Новости"),
                listOf("Третья лента сообщает", "Ещё одна новость")
            ),
            limit = 3
        )
        assertEquals(listOf("Главная новость", "Третья лента сообщает", "Важная новость"), merged)
    }

    @Test
    fun screensaverUsesSeveralIndependentNewsSourcesPerRegion() {
        assertTrue(ScreensaverDashboardRepository.RUSSIA_NEWS_FEEDS.size >= 3)
        assertTrue(ScreensaverDashboardRepository.WORLD_NEWS_FEEDS.size >= 3)
    }

}
