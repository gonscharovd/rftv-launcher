/*
 * Adapted from tvOS Launcher Weather.java by techgenius (Copyright 2026 techgenius).
 * Modified for RFTV: configurable location, Android/Kotlin integration,
 * app-wide cache and Home/forecast/screensaver consumers.
 * Licensed under the Apache License, Version 2.0. See third_party/tvos-launcher/LICENSE.
 */

package com.rftv.launcher

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Resilient weather source for Home, forecast and screensaver.
 *
 * Open-Meteo is preferred; MET Norway and wttr.in are independent fallbacks.
 * A successful response is cached for 15 minutes and a failed refresh never
 * erases the last good forecast. Network calls must be made off the main thread.
 */
internal object RftvWeatherRepository {
    private const val PREFS = "rftv_weather_cache"
    private const val CACHE_KEY = "snapshot"
    private const val FRESH_MS = 15 * 60_000L
    private const val DEFAULT_LAT = 55.1599
    private const val DEFAULT_LON = 61.4026
    private const val DEFAULT_PLACE = "Челябинск"
    private const val DEFAULT_TIME_ZONE = "Asia/Yekaterinburg"
    private const val LOCATION_NAME_KEY = "location_name"
    private const val LOCATION_LAT_KEY = "location_latitude"
    private const val LOCATION_LON_KEY = "location_longitude"
    private const val LOCATION_TZ_KEY = "location_timezone"
    private const val MAX_BYTES = 2 * 1024 * 1024
    private val refreshGate = RequestExecutionGate()
    private val locationWriteLock = Any()
    private class LocationChanged : IllegalStateException("Город погоды изменился")
    @Volatile internal var providerFailureForTest: (() -> Unit)? = null
    @Volatile internal var searchLocationsForTest: ((String) -> List<Location>)? = null

    data class Location(val name: String, val latitude: Double, val longitude: Double, val timeZoneId: String) {
        val isConfigured: Boolean get() = name.isNotBlank() && latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
        val key: String get() = if (isConfigured) RftvWeatherRepository.locationKey(latitude, longitude) else ""
    }
    // Only the old implicit-city forecast can carry this location forward.
    private val legacyDefaultLocation = Location(DEFAULT_PLACE, DEFAULT_LAT, DEFAULT_LON, DEFAULT_TIME_ZONE)
    private fun unconfiguredLocation() = Location("Город не выбран", Double.NaN, Double.NaN, TimeZone.getDefault().id)

    fun selectedLocation(context: Context): Location {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lat = p.getString(LOCATION_LAT_KEY, null)?.toDoubleOrNull()
        val lon = p.getString(LOCATION_LON_KEY, null)?.toDoubleOrNull()
        val name = p.getString(LOCATION_NAME_KEY, null)?.trim()?.takeIf { it.isNotBlank() }
        val zone = p.getString(LOCATION_TZ_KEY, null)?.trim()
        if (lat != null && lon != null && lat.isFinite() && lon.isFinite() &&
            lat in -90.0..90.0 && lon in -180.0..180.0 && name != null
        ) return Location(name, lat, lon, zone?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id)

        // Existing users with a valid legacy default-city forecast keep it.
        // On a fresh install (or if location data is missing/corrupt) do not
        // assume the viewer lives in Chelyabinsk or issue a weather request.
        if (listOf(LOCATION_NAME_KEY, LOCATION_LAT_KEY, LOCATION_LON_KEY).none { p.contains(it) }) {
            val previous = p.getString(CACHE_KEY, null)?.let(::decode)
            if (previous != null && cacheMatchesLocation(previous.locationKey, legacyDefaultLocation.key)) {
                return legacyDefaultLocation
            }
        }
        return unconfiguredLocation()
    }

    fun setLocation(context: Context, location: Location): Boolean {
        if (location.name.isBlank() || !location.latitude.isFinite() || !location.longitude.isFinite() ||
            location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return false
        return synchronized(locationWriteLock) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(LOCATION_NAME_KEY, location.name.trim())
                .putString(LOCATION_LAT_KEY, location.latitude.toString())
                .putString(LOCATION_LON_KEY, location.longitude.toString())
                .putString(LOCATION_TZ_KEY, location.timeZoneId.ifBlank { TimeZone.getDefault().id }).commit()
        }
    }

    internal fun locationKey(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.4f,%.4f", latitude, longitude)

    internal fun cacheMatchesLocation(cachedKey: String, selectedKey: String): Boolean =
        selectedKey.isNotBlank() &&
            (cachedKey == selectedKey || (cachedKey.isBlank() && selectedKey == legacyDefaultLocation.key))

    fun searchLocations(context: Context, query: String): List<Location> {
        val q = query.trim()
        require(q.length in 2..80) { "Укажи название города (от 2 до 80 символов)" }
        searchLocationsForTest?.let { return it(q) }
        val encoded = URLEncoder.encode(q, "UTF-8")
        val payload = JSONObject(read("https://geocoding-api.open-meteo.com/v1/search?name=" +
            encoded + "&count=8&language=ru&format=json"))
        val results = payload.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val item = results.optJSONObject(i) ?: return@mapNotNull null
            val name = item.optString("name").trim()
            val lat = item.optDouble("latitude", Double.NaN)
            val lon = item.optDouble("longitude", Double.NaN)
            if (name.isBlank() || !lat.isFinite() || !lon.isFinite() ||
                lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            val region = item.optString("admin1").trim()
            val display = listOf(name, region.takeIf { it.isNotBlank() && it != name })
                .filterNotNull().joinToString(", ")
            Location(display.ifBlank { name }, lat, lon,
                item.optString("timezone").takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id)
        }.distinctBy { it.key }.take(8)
    }

    data class Day(
        val date: String,
        val label: String,
        val code: Int,
        val minimum: Int,
        val maximum: Int
    )

    internal fun shortPlace(name: String): String = name.substringBefore(",").trim().ifBlank { name }

    data class Snapshot(
        val place: String,
        val provider: String,
        val temperature: Int,
        val feelsLike: Int,
        val code: Int,
        val humidity: Int,
        val wind: Int,
        val windUnit: String,
        val fetchedAt: Long,
        val days: List<Day>,
        val locationKey: String = ""
    ) {
        val summary: String
            get() = "$temperature° · ${weatherDescription(code)}\n${shortPlace(place)}"
    }

    fun cached(context: Context): Snapshot? = cachedFor(context, selectedLocation(context))

    private fun cachedFor(context: Context, location: Location): Snapshot? {
        if (!location.isConfigured) return null
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CACHE_KEY, null)
            ?: return null
        val snapshot = decode(raw) ?: return null
        return snapshot.takeIf { cacheMatchesLocation(it.locationKey, location.key) }
    }

    data class LoadResult(val snapshot: Snapshot, val refreshed: Boolean)

    fun load(context: Context, force: Boolean = false): Snapshot = loadResult(context, force).snapshot

    // A provider failure may still produce a valid saved forecast. Callers that
    // explicitly request a refresh must distinguish that from a new response.
    fun loadResult(context: Context, force: Boolean = false): LoadResult =
        refreshGate.run { loadLocked(context, force) }

    private fun loadLocked(context: Context, force: Boolean): LoadResult {
        // Home, forecast and screensaver may request weather concurrently. Serialize
        // refreshes so a caller rechecks the cache after the active request completes.
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val location = selectedLocation(appContext)
        check(location.isConfigured) { "Сначала выбери город" }
        val cached = cachedFor(appContext, location)
        fun requireCurrentLocation() {
            if (selectedLocation(appContext) != location) throw LocationChanged()
        }
        requireCurrentLocation()
        if (Thread.currentThread().isInterrupted) {
            return cached?.let { LoadResult(it, refreshed = false) } ?: throw InterruptedException("Weather refresh cancelled")
        }
        val now = System.currentTimeMillis()
        if (!force && cached != null && now >= cached.fetchedAt && now - cached.fetchedAt < FRESH_MS) {
            return LoadResult(cached, refreshed = false)
        }

        val sources: List<Pair<String, () -> Snapshot>> = listOf(
            "Open-Meteo" to { fetchOpenMeteo(location) },
            "MET Norway" to { fetchMetNorway(location) },
            "wttr.in" to { fetchWttr(location) }
        )
        val errors = mutableListOf<String>()
        for ((name, fetch) in sources) {
            try {
                requireCurrentLocation()
                providerFailureForTest?.invoke()
                val result = fetch().copy(provider = name, fetchedAt = System.currentTimeMillis(), locationKey = location.key)
                val encoded = encode(result)
                synchronized(locationWriteLock) {
                    requireCurrentLocation()
                    prefs.edit().putString(CACHE_KEY, encoded).apply()
                }
                return LoadResult(result, refreshed = true)
            } catch (error: Exception) {
                if (error is LocationChanged) throw error
                requireCurrentLocation()
                if (error is InterruptedException || Thread.currentThread().isInterrupted) {
                    Thread.currentThread().interrupt()
                    if (cached != null) return LoadResult(cached, refreshed = false)
                    throw error
                }
                errors += "$name: ${error.message ?: error.javaClass.simpleName}"
            }
        }
        requireCurrentLocation()
        if (cached != null) return LoadResult(cached, refreshed = false)
        throw IllegalStateException("Не удалось получить погоду. " + errors.joinToString("; "))
    }

    internal fun weatherDescription(code: Int): String = when (code) {
        0 -> "Ясно"
        1 -> "Преимущественно ясно"
        2 -> "Переменная облачность"
        3 -> "Облачно"
        45, 48 -> "Туман"
        in 51..57 -> "Морось"
        in 61..67 -> "Дождь"
        in 71..77 -> "Снег"
        in 80..82 -> "Ливень"
        in 85..86 -> "Снегопад"
        95, 96, 99 -> "Гроза"
        else -> "Погодные условия"
    }

    internal fun metCode(symbol: String?): Int {
        if (symbol.isNullOrBlank()) return 3
        val value = symbol.lowercase(Locale.US)
            .replace("_day", "")
            .replace("_night", "")
            .replace("_polartwilight", "")
        return when {
            "thunder" in value -> 95
            "snow" in value -> if (value.startsWith("heavy")) 75 else if (value.startsWith("light")) 71 else 73
            "sleet" in value -> 66
            "showers" in value -> if (value.startsWith("heavy")) 82 else if (value.startsWith("light")) 80 else 80
            "rain" in value -> if (value.startsWith("heavy")) 65 else if (value.startsWith("light")) 61 else 63
            value == "clearsky" -> 0
            value == "fair" -> 1
            value == "partlycloudy" -> 2
            value == "fog" -> 45
            else -> 3
        }
    }

    internal fun wwoCode(code: Int): Int = when (code) {
        113 -> 0
        116 -> 2
        143, 248, 260 -> 45
        176, 263, 266, 293, 296, 353 -> 61
        299, 302, 356 -> 63
        305, 308, 359 -> 65
        179, 227, 323, 326, 368 -> 71
        329, 332, 335, 371 -> 73
        230, 338, 392, 395 -> 75
        182, 185, 281, 284, 311, 314, 317, 320, 350, 362, 365, 374, 377 -> 66
        200, 386, 389 -> 95
        else -> 3
    }

    private fun fetchOpenMeteo(location: Location): Snapshot {
        val address = "https://api.open-meteo.com/v1/forecast?latitude=" + location.latitude + "&longitude=" + location.longitude +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=6&timezone=auto"
        val payload = JSONObject(read(address))
        val current = payload.getJSONObject("current")
        val daily = payload.getJSONObject("daily")
        val dates = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val lows = daily.getJSONArray("temperature_2m_min")
        val highs = daily.getJSONArray("temperature_2m_max")
        val days = (0 until minOf(5, dates.length())).map { index ->
            val date = dates.getString(index)
            Day(
                date = date,
                label = formatDate(date, location.timeZoneId),
                code = codes.getInt(index),
                minimum = lows.getDouble(index).roundToInt(),
                maximum = highs.getDouble(index).roundToInt()
            )
        }
        check(days.isNotEmpty()) { "Open-Meteo returned no daily forecast" }
        return Snapshot(
            place = location.name,
            provider = "Open-Meteo",
            temperature = current.getDouble("temperature_2m").roundToInt(),
            feelsLike = current.optDouble("apparent_temperature", current.getDouble("temperature_2m")).roundToInt(),
            code = current.getInt("weather_code"),
            humidity = current.optInt("relative_humidity_2m"),
            wind = current.optDouble("wind_speed_10m").roundToInt(),
            windUnit = "км/ч",
            fetchedAt = System.currentTimeMillis(),
            days = days
        )
    }

    private data class MutableDay(
        val date: String,
        var minimum: Int = Int.MAX_VALUE,
        var maximum: Int = Int.MIN_VALUE,
        var code: Int = 3,
        var noonDistance: Int = Int.MAX_VALUE
    )

    private fun fetchMetNorway(location: Location): Snapshot {
        val address = String.format(
            Locale.US,
            "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
            location.latitude,
            location.longitude
        )
        val payload = JSONObject(read(address, "application/json"))
        val series = payload.getJSONObject("properties").getJSONArray("timeseries")
        val utc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(location.timeZoneId)
        }
        val localZone = TimeZone.getTimeZone(location.timeZoneId)
        val grouped = LinkedHashMap<String, MutableDay>()
        var currentTemperature: Int? = null
        var currentFeels = 0
        var currentCode = 3
        var currentHumidity = 0
        var currentWind = 0
        val now = System.currentTimeMillis()

        for (index in 0 until series.length()) {
            val entry = series.getJSONObject(index)
            val timestamp = utc.parse(entry.getString("time"))?.time ?: continue
            val data = entry.getJSONObject("data")
            val details = data.getJSONObject("instant").getJSONObject("details")
            val tempC = details.getDouble("air_temperature")
            val temp = tempC.roundToInt()
            val humidity = details.optDouble("relative_humidity", 50.0)
            val windMs = details.optDouble("wind_speed", 0.0)
            val symbol = data.optJSONObject("next_1_hours")?.optJSONObject("summary")?.optString("symbol_code")
                ?: data.optJSONObject("next_6_hours")?.optJSONObject("summary")?.optString("symbol_code")
            val code = metCode(symbol)

            if (currentTemperature == null) {
                currentTemperature = temp
                currentFeels = apparentTemperature(tempC, humidity, windMs).roundToInt()
                currentCode = code
                currentHumidity = humidity.roundToInt()
                currentWind = (windMs * 3.6).roundToInt()
            }

            val date = dateFormat.format(Date(timestamp))
            val day = grouped.getOrPut(date) { MutableDay(date) }
            day.minimum = minOf(day.minimum, temp)
            day.maximum = maxOf(day.maximum, temp)
            val localCalendar = Calendar.getInstance(localZone).apply { timeInMillis = timestamp }
            val noonDistance = abs(localCalendar.get(Calendar.HOUR_OF_DAY) - 12)
            if (noonDistance < day.noonDistance && symbol != null) {
                day.noonDistance = noonDistance
                day.code = code
            }
        }

        val days = grouped.values.take(5).map { day ->
            Day(day.date, formatDate(day.date, location.timeZoneId), day.code, day.minimum, day.maximum)
        }
        check(currentTemperature != null && days.isNotEmpty()) { "MET Norway returned no forecast" }
        return Snapshot(
            location.name, "MET Norway", currentTemperature!!, currentFeels, currentCode,
            currentHumidity, currentWind, "км/ч", now, days
        )
    }

    private fun fetchWttr(location: Location): Snapshot {
        val address = String.format(Locale.US, "https://wttr.in/%.4f,%.4f?format=j1", location.latitude, location.longitude)
        val payload = JSONObject(read(address, "application/json"))
        val current = payload.getJSONArray("current_condition").getJSONObject(0)
        val daysArray = payload.getJSONArray("weather")
        val days = (0 until minOf(5, daysArray.length())).map { index ->
            val day = daysArray.getJSONObject(index)
            var dayCode = 3
            val hourly = day.optJSONArray("hourly")
            if (hourly != null) {
                for (hourIndex in 0 until hourly.length()) {
                    val hour = hourly.getJSONObject(hourIndex)
                    if (hour.optInt("time", -1) == 1200) {
                        dayCode = wwoCode(hour.optInt("weatherCode", 116))
                        break
                    }
                }
            }
            val date = day.getString("date")
            Day(
                date,
                formatDate(date, location.timeZoneId),
                dayCode,
                day.getString("mintempC").toDouble().roundToInt(),
                day.getString("maxtempC").toDouble().roundToInt()
            )
        }
        check(days.isNotEmpty()) { "wttr.in returned no daily forecast" }
        val place = try {
            payload.getJSONArray("nearest_area").getJSONObject(0)
                .getJSONArray("areaName").getJSONObject(0).getString("value")
        } catch (_: Exception) {
            location.name
        }
        return Snapshot(
            place = place,
            provider = "wttr.in",
            temperature = current.getString("temp_C").toDouble().roundToInt(),
            feelsLike = current.optString("FeelsLikeC", current.getString("temp_C")).toDouble().roundToInt(),
            code = wwoCode(current.optInt("weatherCode", 116)),
            humidity = current.optInt("humidity"),
            wind = current.optString("windspeedKmph", "0").toDouble().roundToInt(),
            windUnit = "км/ч",
            fetchedAt = System.currentTimeMillis(),
            days = days
        )
    }

    private fun apparentTemperature(tempC: Double, humidity: Double, windMs: Double): Double {
        val vapour = humidity / 100.0 * 6.105 * exp(17.27 * tempC / (237.7 + tempC))
        return tempC + 0.33 * vapour - 0.70 * windMs - 4.0
    }

    private fun formatDate(date: String, timeZoneId: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone(timeZoneId) }.parse(date) ?: return date
            SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(parsed)
                .replaceFirstChar { it.uppercase() }
        } catch (_: Exception) {
            date
        }
    }

    private fun read(address: String, accept: String = "application/json"): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 3_000
            connection.readTimeout = 4_000
            connection.instanceFollowRedirects = true
            connection.useCaches = true
            connection.setRequestProperty("User-Agent", "RFTV-Launcher/0.9 (Android TV; github.com/gonscharovd/rftv-launcher)")
            connection.setRequestProperty("Accept", "$accept, */*;q=0.5")
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Weather request cancelled")
            val status = connection.responseCode
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Weather request cancelled")
            check(status in 200..299) { "HTTP $status" }
            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException("Weather request cancelled")
                    val count = input.read(buffer)
                    if (Thread.currentThread().isInterrupted) throw InterruptedException("Weather request cancelled")
                    if (count < 0) break
                    total += count
                    check(total <= MAX_BYTES) { "Weather response exceeds 2 MB" }
                    bytes.write(buffer, 0, count)
                }
            }
            String(bytes.toByteArray(), Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(snapshot: Snapshot): String {
        val days = org.json.JSONArray()
        snapshot.days.forEach { day ->
            days.put(JSONObject()
                .put("date", day.date)
                .put("label", day.label)
                .put("code", day.code)
                .put("minimum", day.minimum)
                .put("maximum", day.maximum))
        }
        return JSONObject()
            .put("place", snapshot.place)
            .put("provider", snapshot.provider)
            .put("temperature", snapshot.temperature)
            .put("feelsLike", snapshot.feelsLike)
            .put("code", snapshot.code)
            .put("humidity", snapshot.humidity)
            .put("wind", snapshot.wind)
            .put("windUnit", snapshot.windUnit)
            .put("fetchedAt", snapshot.fetchedAt)
            .put("days", days)
            .put("locationKey", snapshot.locationKey)
            .toString()
    }

    private fun decode(raw: String): Snapshot? = try {
        val json = JSONObject(raw)
        val daysJson = json.getJSONArray("days")
        val days = (0 until daysJson.length()).map { index ->
            val day = daysJson.getJSONObject(index)
            Day(
                day.getString("date"),
                day.getString("label"),
                day.getInt("code"),
                day.getInt("minimum"),
                day.getInt("maximum")
            )
        }
        Snapshot(
            json.optString("place", DEFAULT_PLACE),
            json.optString("provider", "cached"),
            json.getInt("temperature"),
            json.optInt("feelsLike", json.getInt("temperature")),
            json.getInt("code"),
            json.optInt("humidity"),
            json.optInt("wind"),
            json.optString("windUnit", "км/ч"),
            json.getLong("fetchedAt"),
            days,
            json.optString("locationKey", "")
        )
    } catch (_: Exception) {
        null
    }
}
