package com.rftv.launcher

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WeatherRefreshOutcomeAndroidTest {
    @Test
    fun forcedOfflineRefreshKeepsCachedForecastButDoesNotClaimSuccess() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "weather_outcome_test_" + UUID.randomUUID().toString() + "_"
        val context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                base.getSharedPreferences(prefix + name, mode)
        }
        try {
            val location = RftvWeatherRepository.Location("Томск", 56.5, 84.95, "Asia/Tomsk")
            assertTrue(RftvWeatherRepository.setLocation(context, location))
            val cache = context.getSharedPreferences("rftv_weather_cache", Context.MODE_PRIVATE)
            val snapshot = JSONObject().put("place", location.name)
                .put("temperature", -5).put("code", 0).put("fetchedAt", System.currentTimeMillis())
                .put("locationKey", location.key).put("days", JSONArray())
            assertTrue(cache.edit().putString("snapshot", snapshot.toString()).commit())
            var calls = 0
            RftvWeatherRepository.providerFailureForTest = {
                calls++
                throw java.io.IOException("Offline fixture")
            }
            val freshCache = RftvWeatherRepository.loadResult(context)
            assertFalse(freshCache.refreshed)
            assertEquals(0, calls)
            val forced = RftvWeatherRepository.loadResult(context, force = true)
            assertFalse(forced.refreshed)
            assertEquals(3, calls)
            assertEquals(freshCache.snapshot, forced.snapshot)
            assertEquals(snapshot.toString(), cache.getString("snapshot", null))

            assertTrue(cache.edit().remove("snapshot").commit())
            assertTrue(runCatching { RftvWeatherRepository.loadResult(context, force = true) }.isFailure)
            assertEquals(6, calls)
        } finally {
            RftvWeatherRepository.providerFailureForTest = null
            base.deleteSharedPreferences(prefix + "rftv_weather_cache")
        }
    }
}
