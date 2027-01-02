package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherHomeTextPolicyTest {
    @Test fun compactCodesRetainFullAccessibleDescription() {
        val first = WeatherHomeTextPolicy.present("Челябинск", true, false,
            WeatherHomeTextPolicy.Reading(1, 1, "Ясно"))
        assertEquals("1° · Почти ясно", first.status)
        assertEquals("Погода. Челябинск. 1° · Ясно. OK — прогноз", first.contentDescription)
        val second = WeatherHomeTextPolicy.present("Челябинск", true, false,
            WeatherHomeTextPolicy.Reading(-5, 2, "Переменная облачность"))
        assertEquals("-5° · Перем. облачность", second.status)
        assertEquals("Погода. Челябинск. -5° · Переменная облачность. OK — прогноз", second.contentDescription)
        assertEquals("0° · Дождь", WeatherHomeTextPolicy.present("Челябинск", true, true,
            WeatherHomeTextPolicy.Reading(0, 61, "Дождь")).status)
    }

    @Test fun unavailableStatusesAndCityArePreserved() {
        assertEquals("Погода временно недоступна", WeatherHomeTextPolicy.present("Челябинск", true, false, null).status)
        assertEquals("Получаем погоду…", WeatherHomeTextPolicy.present("Челябинск", true, true, null).status)
        val unconfigured = WeatherHomeTextPolicy.present("  , область  ", false, true, null)
        assertEquals("  , область  ", unconfigured.city)
        assertEquals("Выбрать город", unconfigured.status)
        assertEquals("Погода. Город не выбран. OK — выбрать город", unconfigured.contentDescription)
        assertEquals("", WeatherHomeTextPolicy.present("", false, false, null).city)
    }

    @Test fun readingWinsOverUnavailableStatusAsBefore() {
        val p = WeatherHomeTextPolicy.present("", false, true, WeatherHomeTextPolicy.Reading(-7, 3, "Облачно"))
        assertEquals("-7° · Облачно", p.status)
        assertEquals("Погода. Город не выбран. OK — выбрать город", p.contentDescription)
    }
}
