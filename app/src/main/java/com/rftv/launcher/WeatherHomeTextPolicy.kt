package com.rftv.launcher

/** Pure Home weather text presentation; no network, preferences, or Views. */
internal object WeatherHomeTextPolicy {
    data class Reading(val temperature: Int, val code: Int, val description: String)
    data class Presentation(val city: String, val status: String, val contentDescription: String)

    fun present(city: String, configured: Boolean, loading: Boolean, reading: Reading?): Presentation {
        val unavailable = when {
            !configured -> "Выбрать город"
            loading -> "Получаем погоду…"
            else -> "Погода временно недоступна"
        }
        val full = reading?.let { "${it.temperature}° · ${it.description}" } ?: unavailable
        val compact = when (reading?.code) {
            1 -> "${reading.temperature}° · Почти ясно"
            2 -> "${reading.temperature}° · Перем. облачность"
            else -> full
        }
        val contentDescription = if (configured) "Погода. $city. $full. OK — прогноз"
            else "Погода. Город не выбран. OK — выбрать город"
        return Presentation(city, compact, contentDescription)
    }
}
