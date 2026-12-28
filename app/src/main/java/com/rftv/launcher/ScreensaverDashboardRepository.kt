package com.rftv.launcher

import android.content.Context
import android.util.Log
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Shared, cached data source for both the manual and Android DreamService screensavers.
 * Dashboard data categories are fetched independently in parallel; RSS feeds within each
 * region are fetched sequentially with bounded per-source timeouts. A failed source never
 * overwrites its last successful value or freshness timestamp.
 */
internal object ScreensaverDashboardRepository {
    private const val TAG = "RFTVScreensaverData"
    private const val CACHE_NAME = "screensaver_cache"
    private const val WEATHER_LOCATION_KEY = "weather_location_key"
    private const val FRESH_FOR_MS = 15 * 60_000L
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    private const val REQUEST_TIMEOUT_MS = 8_000
    // Three sequential RSS feeds must fit inside the 28-second region await budget.
    // Connect + read timeouts are each capped at 4 seconds per feed.
    private const val NEWS_REQUEST_TIMEOUT_MS = 4_000
    private const val TASK_TIMEOUT_SECONDS = 28L
    internal val RUSSIA_NEWS_FEEDS = listOf(
        "https://news.google.com/rss/headlines/section/topic/NATION?hl=ru&gl=RU&ceid=RU:ru",
        "https://ria.ru/export/rss2/archive/index.xml",
        "https://tass.ru/rss/v2.xml"
    )
    internal val WORLD_NEWS_FEEDS = listOf(
        "https://news.google.com/rss/headlines/section/topic/WORLD?hl=ru&gl=RU&ceid=RU:ru",
        "https://feeds.bbci.co.uk/russian/rss.xml",
        "https://rss.dw.com/rdf/rss-ru-all"
    )

    private val requests = Executors.newFixedThreadPool(4)
    private val refreshGate = RequestExecutionGate()

    data class Snapshot(
        val weather: String,
        val rates: String,
        val russia: List<String>,
        val world: List<String>,
        val updatedAt: Long,
        val ratesStale: Boolean
    )

    fun invalidateWeather(context: Context) {
        // Wait for any in-flight dashboard refresh before invalidating its weather result.
        // This prevents a request started for the previous city from repopulating the cache.
        refreshGate.run {
            context.applicationContext.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE).edit()
                .remove("weather")
                .remove("weather_at")
                .remove(WEATHER_LOCATION_KEY)
                .apply()
        }
    }

    private fun weatherMatchesLocation(context: Context, cachedKey: String?): Boolean {
        // Unlike the repository’s legacy default-city cache, the dashboard did not
        // record which city it fetched. An untagged value cannot be trusted after upgrade.
        return !cachedKey.isNullOrBlank() && cachedKey == RftvWeatherRepository.selectedLocation(context).key
    }

    fun readCached(context: Context): Snapshot {
        val cache = context.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE)
        // Read the city tag and weather payload from one preference snapshot so a
        // concurrent successful refresh cannot pair a new payload with an old tag.
        val weatherFields = cache.all
        val weatherMatches = weatherMatchesLocation(context, weatherFields[WEATHER_LOCATION_KEY] as? String)
        return Snapshot(
            weather = if (weatherMatches) (weatherFields["weather"] as? String).orEmpty() else "",
            rates = cache.getString("rates", "") ?: "",
            russia = (cache.getString("russia", "") ?: "").split("\n").filter { it.isNotBlank() },
            world = (cache.getString("world", "") ?: "").split("\n").filter { it.isNotBlank() },
            updatedAt = listOf(
                if (weatherMatches) (weatherFields["weather_at"] as? Long ?: 0L) else 0L,
                cache.getLong("rates_at", 0L),
                cache.getLong("russia_at", 0L),
                cache.getLong("world_at", 0L),
                cache.getLong("dashboard_at", 0L)
            ).maxOrNull() ?: 0L,
            ratesStale = !isSourceFresh(
                cache.getLong("rates_at", 0L),
                System.currentTimeMillis()
            )
        )
    }

    fun isFresh(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val cache = context.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE)
        val legacyTimestamp = cache.getLong("dashboard_at", 0L)
        fun sourceFresh(key: String, timestampKey: String): Boolean {
            val value = cache.getString(key, "").orEmpty()
            val fallbackTimestamp = if (timestampKey == "rates_at") 0L else legacyTimestamp
            val timestamp = cache.getLong(timestampKey, fallbackTimestamp)
            return value.isNotBlank() && isSourceFresh(timestamp, now)
        }
        val weatherFresh = !RftvWeatherRepository.selectedLocation(context).isConfigured ||
            (weatherMatchesLocation(context, cache.getString(WEATHER_LOCATION_KEY, null)) && sourceFresh("weather", "weather_at"))
        return weatherFresh && sourceFresh("rates", "rates_at") &&
            sourceFresh("russia", "russia_at") &&
            sourceFresh("world", "world_at")
    }

    internal fun isSourceFresh(timestamp: Long, now: Long): Boolean =
        timestamp > 0L && now >= timestamp && now - timestamp < FRESH_FOR_MS

    fun load(sourceContext: Context, force: Boolean = false): Snapshot =
        refreshGate.run { loadLocked(sourceContext, force) }

    private fun loadLocked(sourceContext: Context, force: Boolean): Snapshot {
        // The shared worker can outlive an Activity refresh. Keep only the application
        // context for the duration of network requests and cache writes.
        val context = sourceContext.applicationContext
        val cached = readCached(context)
        // A caller cancelled while waiting for another refresh must not start more I/O.
        if (Thread.currentThread().isInterrupted) return cached

        val cache = context.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE)
        val legacyTimestamp = cache.getLong("dashboard_at", 0L)
        fun sourceFresh(key: String, timestampKey: String): Boolean {
            val value = cache.getString(key, "").orEmpty()
            val timestamp = cache.getLong(timestampKey, legacyTimestamp)
            return value.isNotBlank() && isSourceFresh(timestamp, System.currentTimeMillis())
        }
        val weatherConfigured = RftvWeatherRepository.selectedLocation(context).isConfigured
        val requestedPlan = DashboardRefreshPolicy.create(
            force = force,
            weatherFresh = weatherMatchesLocation(context, cache.getString(WEATHER_LOCATION_KEY, null)) && sourceFresh("weather", "weather_at"),
            ratesFresh = sourceFresh("rates", "rates_at"),
            russiaFresh = sourceFresh("russia", "russia_at"),
            worldFresh = sourceFresh("world", "world_at")
        )
        val plan = requestedPlan.copy(weather = weatherConfigured && requestedPlan.weather)
        if (!plan.any) return cached

        // Refresh only stale sources. A fresh feed must not be downloaded again just
        // because a different dashboard source expired or failed previously.
        val weatherFuture: java.util.concurrent.Future<WeatherReading>? =
            if (plan.weather) requests.submit(Callable<WeatherReading> { fetchWeather(context) }) else null
        val ratesFuture: java.util.concurrent.Future<String>? =
            if (plan.rates) requests.submit(Callable<String> { fetchRates() }) else null
        val russiaFuture: java.util.concurrent.Future<List<String>>? =
            if (plan.russia) requests.submit(Callable<List<String>> { fetchNewsFromSources(RUSSIA_NEWS_FEEDS) }) else null
        val worldFuture: java.util.concurrent.Future<List<String>>? =
            if (plan.world) requests.submit(Callable<List<String>> { fetchNewsFromSources(WORLD_NEWS_FEEDS) }) else null

        val weatherValue: WeatherReading?
        val ratesValue: String?
        val russiaValue: List<String>?
        val worldValue: List<String>?
        try {
            weatherValue = await(weatherFuture)
            ratesValue = await(ratesFuture)
            russiaValue = await(russiaFuture)
            worldValue = await(worldFuture)
        } catch (interrupted: InterruptedException) {
            listOfNotNull(weatherFuture, ratesFuture, russiaFuture, worldFuture).forEach { it.cancel(true) }
            Thread.currentThread().interrupt()
            return cached
        }

        val successful = mutableMapOf<String, Any>()
        weatherValue?.takeIf { it.text.isNotBlank() && it.locationKey == RftvWeatherRepository.selectedLocation(context).key }
            ?.let { successful["weather"] = it }
        ratesValue?.takeIf { it.isNotBlank() }?.let { successful["rates"] = it }
        russiaValue?.takeIf { it.any(String::isNotBlank) }?.let { successful["russia"] = it }
        worldValue?.takeIf { it.any(String::isNotBlank) }?.let { successful["world"] = it }

        val now = System.currentTimeMillis()
        val edit = cache.edit()
        successful["weather"]?.let {
            val reading = it as WeatherReading
            edit.putString("weather", reading.text).putLong("weather_at", now)
                .putString(WEATHER_LOCATION_KEY, reading.locationKey)
        }
        successful["rates"]?.let {
            edit.putString("rates", it as String).putLong("rates_at", now)
        }
        successful["russia"]?.let {
            val titles = (it as List<*>).filterIsInstance<String>()
            edit.putString("russia", titles.joinToString("\n")).putLong("russia_at", now)
        }
        successful["world"]?.let {
            val titles = (it as List<*>).filterIsInstance<String>()
            edit.putString("world", titles.joinToString("\n")).putLong("world_at", now)
        }
        if (successful.isNotEmpty()) edit.putLong("dashboard_at", now)
        edit.apply()

        return readCached(context)
    }

    private fun <T> await(future: java.util.concurrent.Future<T>?): T? {
        if (future == null) return null
        return try {
            future.get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (interrupted: InterruptedException) {
            future.cancel(true)
            throw interrupted
        } catch (error: Exception) {
            future.cancel(true)
            Log.w(TAG, "Dashboard source request failed", error.cause ?: error)
            null
        }
    }

    private data class WeatherReading(val text: String, val locationKey: String)

    private fun fetchWeather(context: Context): WeatherReading {
        val weather = RftvWeatherRepository.load(context, force = false)
        val selectedKey = RftvWeatherRepository.selectedLocation(context).key
        check(RftvWeatherRepository.cacheMatchesLocation(weather.locationKey, selectedKey)) {
            "Weather location changed during refresh"
        }
        // The only non-tagged source snapshot accepted by the weather repository is
        // its legacy default-city cache. Store the validated key alongside the text.
        return WeatherReading(
            "${weather.temperature}° · ${RftvWeatherRepository.weatherDescription(weather.code)}" +
                "\nОщущ. ${weather.feelsLike}° · ветер ${weather.wind} ${weather.windUnit}",
            weather.locationKey.ifBlank { selectedKey }
        )
    }

    private fun fetchRates(): String {
        // Prefer the Central Bank's official XML feed. The third-party JSON mirror
        // remains a fallback for OEM/network environments where the XML host is blocked.
        return try {
            fetchRatesXml()
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (xmlError: Exception) {
            try {
                fetchRatesJson()
            } catch (interrupted: InterruptedException) {
                throw interrupted
            } catch (jsonError: Exception) {
                throw IllegalStateException("Не удалось получить курсы ЦБ РФ из XML и JSON", jsonError)
            }
        }
    }

    private fun fetchRatesJson(): String {
        val payload = JSONObject(read("https://www.cbr-xml-daily.ru/daily_json.js"))
        val values = payload.getJSONObject("Valute")
        val usd = values.getJSONObject("USD").getDouble("Value")
        val eur = values.getJSONObject("EUR").getDouble("Value")
        check(usd > 0.0 && eur > 0.0) { "CBR JSON response has invalid USD/EUR values" }
        return formatRates(usd, eur)
    }

    private fun fetchRatesXml(): String {
        val xml = read("https://www.cbr.ru/scripts/XML_daily.asp", "windows-1251")
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        var currency = ""
        var value = ""
        var nominal = "1"
        var usd = 0.0
        var eur = 0.0
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Rates request cancelled")
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "CharCode" -> currency = parser.nextText()
                    "Nominal" -> nominal = parser.nextText()
                    "Value" -> value = parser.nextText()
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "Valute") {
                val parsed = parseCurrencyRate(value, nominal)
                if (currency == "USD" && parsed != null) usd = parsed
                if (currency == "EUR" && parsed != null) eur = parsed
                currency = ""
                value = ""
                nominal = "1"
            }
            event = parser.next()
        }
        check(usd > 0.0 && eur > 0.0) { "CBR XML response has no USD/EUR values" }
        return formatRates(usd, eur)
    }

    internal fun parseCurrencyRate(value: String, nominal: String): Double? {
        val amount = value.trim().replace(',', '.').toDoubleOrNull() ?: return null
        val units = nominal.trim().toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        return (amount / units).takeIf { it > 0.0 && it.isFinite() }
    }

    internal fun formatRates(usd: Double, eur: Double): String {
        val formatter = DecimalFormat("0.00", DecimalFormatSymbols(Locale("ru", "RU")))
        return "USD  ${formatter.format(usd)} ₽\nEUR  ${formatter.format(eur)} ₽"
    }

    internal fun normalizeNewsTitle(title: String, isGoogleNews: Boolean): String =
        if (isGoogleNews) title.trim().substringBeforeLast(" - ").trim() else title.trim()

    internal fun mergeNewsFeeds(feeds: List<List<String>>, limit: Int = 5): List<String> {
        val maximum = limit.coerceAtLeast(0)
        if (maximum == 0) return emptyList()
        val iterators = feeds.map { it.iterator() }
        val seen = HashSet<String>()
        val headlines = mutableListOf<String>()
        while (headlines.size < maximum) {
            var progressed = false
            iterators.forEach { iterator ->
                if (headlines.size < maximum && iterator.hasNext()) {
                    progressed = true
                    val headline = iterator.next().trim()
                    if (headline.isNotBlank() && !headline.equals("Новости", ignoreCase = true) &&
                        seen.add(headline.lowercase(Locale.ROOT))
                    ) headlines += headline
                }
            }
            if (!progressed) break
        }
        return headlines
    }

    private fun fetchNewsFromSources(feedUrls: List<String>): List<String> {
        val results = mutableListOf<List<String>>()
        feedUrls.forEach { address ->
            if (Thread.currentThread().isInterrupted) throw InterruptedException("News refresh cancelled")
            try {
                results += fetchNews(address)
            } catch (interrupted: InterruptedException) {
                throw interrupted
            } catch (error: Exception) {
                Log.w(TAG, "News source failed: $address", error)
            }
        }
        val merged = mergeNewsFeeds(results, limit = 7)
        check(merged.isNotEmpty()) { "All news sources failed: ${feedUrls.joinToString()}" }
        return merged
    }

    private fun fetchNews(feedUrl: String): List<String> {
        val xml = read(feedUrl, timeoutMs = NEWS_REQUEST_TIMEOUT_MS)
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        val titles = mutableListOf<String>()
        var inItem = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && titles.size < 7) {
            if (event == XmlPullParser.START_TAG) {
                if (parser.name == "item") inItem = true
                if (inItem && parser.name == "title") {
                    val rawTitle = parser.nextText().replace(Regex("<[^>]*>"), "").trim()
                    val title = normalizeNewsTitle(rawTitle, feedUrl.contains("news.google.com", ignoreCase = true))
                    if (title.isNotBlank() && !title.equals("Новости", ignoreCase = true)) {
                        titles.add(title)
                    }
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "item") {
                inItem = false
            }
            event = parser.next()
        }
        check(titles.isNotEmpty()) { "RSS feed contains no article titles: " + feedUrl }
        return titles
    }

    private fun read(
        address: String,
        charsetName: String = "UTF-8",
        timeoutMs: Int = REQUEST_TIMEOUT_MS
    ): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.instanceFollowRedirects = true
            connection.useCaches = true
            connection.setRequestProperty("User-Agent", "RFTV-Launcher/0.8")
            connection.setRequestProperty(
                "Accept",
                "application/rss+xml, application/xml, application/json, text/xml, */*"
            )
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Dashboard request cancelled")
            val status = connection.responseCode
            if (Thread.currentThread().isInterrupted) throw InterruptedException("Dashboard request cancelled")
            check(status in 200..299) { "HTTP " + status + " for " + address }
            val contentType = connection.contentType.orEmpty().lowercase()
            check(
                contentType.isBlank() ||
                    contentType.contains("xml") ||
                    contentType.contains("json") ||
                    contentType.contains("javascript") ||
                    contentType.startsWith("text/plain")
            ) { "Unexpected content type " + contentType + " for " + address }

            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException("Dashboard request cancelled")
                    val count = input.read(buffer)
                    if (Thread.currentThread().isInterrupted) throw InterruptedException("Dashboard request cancelled")
                    if (count < 0) break
                    total += count
                    check(total <= MAX_RESPONSE_BYTES) { "Response exceeds 2 MB: " + address }
                    bytes.write(buffer, 0, count)
                }
            }
            String(bytes.toByteArray(), Charset.forName(charsetName))
        } finally {
            connection.disconnect()
        }
    }
}
