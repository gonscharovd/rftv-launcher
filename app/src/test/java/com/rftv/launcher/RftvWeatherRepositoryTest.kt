package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RftvWeatherRepositoryTest {
    @Test
    fun compactWeatherPlaceDoesNotRepeatRegion() {
        assertEquals("Челябинск", RftvWeatherRepository.shortPlace("Челябинск, Челябинская"))
        assertEquals("Нижний Новгород", RftvWeatherRepository.shortPlace("Нижний Новгород"))
    }


    @Test
    fun locationKeysAreStableAndCacheDoesNotLeakAcrossCities() {
        val chelyabinsk = RftvWeatherRepository.locationKey(55.1599, 61.4026)
        val ekaterinburg = RftvWeatherRepository.locationKey(56.8389, 60.6057)
        assertEquals(chelyabinsk, RftvWeatherRepository.locationKey(55.1599, 61.4026))
        assertTrue(RftvWeatherRepository.cacheMatchesLocation(chelyabinsk, chelyabinsk))
        assertFalse(RftvWeatherRepository.cacheMatchesLocation(chelyabinsk, ekaterinburg))
    }

    @Test
    fun legacyWeatherCacheIsAcceptedOnlyForDefaultLocation() {
        val defaultKey = RftvWeatherRepository.locationKey(55.1599, 61.4026)
        val otherKey = RftvWeatherRepository.locationKey(59.9343, 30.3351)
        assertTrue(RftvWeatherRepository.cacheMatchesLocation("", defaultKey))
        assertFalse(RftvWeatherRepository.cacheMatchesLocation("", otherKey))
        assertFalse(RftvWeatherRepository.cacheMatchesLocation("", ""))
        assertFalse(RftvWeatherRepository.cacheMatchesLocation(defaultKey, ""))
    }

    @Test
    fun openMeteoWeatherCodesHaveRussianDescriptions() {
        assertEquals("Ясно", RftvWeatherRepository.weatherDescription(0))
        assertEquals("Переменная облачность", RftvWeatherRepository.weatherDescription(2))
        assertEquals("Снег", RftvWeatherRepository.weatherDescription(73))
        assertEquals("Гроза", RftvWeatherRepository.weatherDescription(95))
    }

    @Test
    fun metNorwaySymbolsMapToWmoCodes() {
        assertEquals(0, RftvWeatherRepository.metCode("clearsky_day"))
        assertEquals(2, RftvWeatherRepository.metCode("partlycloudy_day"))
        assertEquals(61, RftvWeatherRepository.metCode("lightrain"))
        assertEquals(82, RftvWeatherRepository.metCode("heavyshowers_day"))
        assertEquals(95, RftvWeatherRepository.metCode("thunderstorm"))
    }

    @Test
    fun wttrCodesMapToWmoCodes() {
        assertEquals(0, RftvWeatherRepository.wwoCode(113))
        assertEquals(2, RftvWeatherRepository.wwoCode(116))
        assertEquals(45, RftvWeatherRepository.wwoCode(248))
        assertEquals(73, RftvWeatherRepository.wwoCode(332))
        assertEquals(95, RftvWeatherRepository.wwoCode(386))
    }
}
