package com.rftv.launcher

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ScreensaverWeatherCityAndroidTest {
    @Test
    fun freshCityIsUnconfiguredAndLegacyOrExplicitSelectionSurvives() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "weather_neutral_test_" + UUID.randomUUID().toString() + "_"
        val context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                base.getSharedPreferences(prefix + name, mode)
        }
        try {
            val weather = context.getSharedPreferences("rftv_weather_cache", Context.MODE_PRIVATE)
            assertFalse(RftvWeatherRepository.selectedLocation(context).isConfigured)
            assertEquals(null, RftvWeatherRepository.cached(context))
            val calls = java.util.concurrent.atomic.AtomicInteger()
            RftvWeatherRepository.providerFailureForTest = { calls.incrementAndGet() }
            assertTrue(runCatching { RftvWeatherRepository.load(context, force = true) }.isFailure)
            assertEquals(0, calls.get())
            val now = System.currentTimeMillis()
            val dashboard = context.getSharedPreferences("screensaver_cache", Context.MODE_PRIVATE)
            assertTrue(dashboard.edit().putString("rates", "USD 90 ₽").putLong("rates_at", now)
                .putString("russia", "Россия").putLong("russia_at", now)
                .putString("world", "Мир").putLong("world_at", now).commit())
            assertTrue("Weather is optional until a city is chosen", ScreensaverDashboardRepository.isFresh(context, now))
            assertEquals("", ScreensaverDashboardRepository.load(context).weather)
            assertEquals(0, calls.get())

            // An old untagged forecast was always the implicit Chelyabinsk location.
            val legacy = org.json.JSONObject()
                .put("place", "Челябинск").put("temperature", -5).put("code", 0)
                .put("fetchedAt", now).put("days", org.json.JSONArray())
            assertTrue(weather.edit().putString("snapshot", legacy.toString()).commit())
            assertEquals("Челябинск", RftvWeatherRepository.selectedLocation(context).name)
            assertEquals(-5, RftvWeatherRepository.cached(context)?.temperature)
            val chosen = RftvWeatherRepository.Location("Томск", 56.5, 84.95, "Asia/Tomsk")
            assertTrue(RftvWeatherRepository.setLocation(context, chosen))
            assertEquals(chosen, RftvWeatherRepository.selectedLocation(context))
            assertEquals(null, RftvWeatherRepository.cached(context))
            assertEquals(0, calls.get())
        } finally {
            RftvWeatherRepository.providerFailureForTest = null
            base.deleteSharedPreferences(prefix + "screensaver_cache")
            base.deleteSharedPreferences(prefix + "rftv_weather_cache")
        }
    }

    @Test
    fun cityChangeNeverDisplaysPreviousOrUntaggedDashboardWeather() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "weather_city_test_" + UUID.randomUUID().toString() + "_"
        val context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                base.getSharedPreferences(prefix + name, mode)
        }
        try {
            val a = RftvWeatherRepository.Location("Челябинск", 55.1599, 61.4026, "Asia/Yekaterinburg")
            val b = RftvWeatherRepository.Location("Санкт-Петербург", 59.9343, 30.3351, "Europe/Moscow")
            val now = System.currentTimeMillis()
            val cache = context.getSharedPreferences("screensaver_cache", Context.MODE_PRIVATE)
            assertTrue(RftvWeatherRepository.setLocation(context, a))
            assertTrue(cache.edit()
                .putString("weather", "-10°")
                .putString("weather_location_key", a.key)
                .putLong("weather_at", now)
                .putString("rates", "USD 90 ₽")
                .putLong("rates_at", now)
                .putString("russia", "Россия")
                .putLong("russia_at", now)
                .putString("world", "Мир")
                .putLong("world_at", now)
                .commit())
            assertEquals("-10°", ScreensaverDashboardRepository.readCached(context).weather)
            assertTrue(ScreensaverDashboardRepository.isFresh(context, now))

            // Changing the city can precede invalidation while a dashboard refresh is
            // in flight. Its previous cache must be hidden even before invalidation.
            assertTrue(RftvWeatherRepository.setLocation(context, b))
            val mismatched = ScreensaverDashboardRepository.readCached(context)
            assertEquals("", mismatched.weather)
            assertEquals("USD 90 ₽", mismatched.rates)
            assertEquals(listOf("Россия"), mismatched.russia)
            assertEquals(listOf("Мир"), mismatched.world)
            assertFalse(ScreensaverDashboardRepository.isFresh(context, now))

            // Old application versions did not record the city of dashboard weather.
            assertTrue(cache.edit().remove("weather_location_key").commit())
            assertEquals("", ScreensaverDashboardRepository.readCached(context).weather)
            assertFalse(ScreensaverDashboardRepository.isFresh(context, now))

            assertTrue(cache.edit().putString("weather", "+2°")
                .putString("weather_location_key", b.key).putLong("weather_at", now).commit())
            assertEquals("+2°", ScreensaverDashboardRepository.readCached(context).weather)
            assertTrue(ScreensaverDashboardRepository.isFresh(context, now))

            ScreensaverDashboardRepository.invalidateWeather(context)
            assertEquals("", ScreensaverDashboardRepository.readCached(context).weather)
            assertFalse(cache.contains("weather_location_key"))
            assertEquals("USD 90 ₽", ScreensaverDashboardRepository.readCached(context).rates)
        } finally {
            base.deleteSharedPreferences(prefix + "screensaver_cache")
            base.deleteSharedPreferences(prefix + "rftv_weather_cache")
        }
    }
}
