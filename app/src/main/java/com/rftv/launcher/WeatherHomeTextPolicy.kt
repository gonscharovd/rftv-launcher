package com.rftv.launcher

/** Pure Home weather text presentation; no network, preferences, or Views. */
internal object WeatherHomeTextPolicy {
    data class Presentation(val city: String, val status: String, val contentDescription: String)
    fun present(city: String, configured: Boolean, loading: Boolean, temperature: Int?, code: Int?, description: String?): Presentation {
        val safeCity = city.trim().ifBlank { "Город не выбран" }
        val unavailable = when { !configured -> "Выбрать город"; loading -> "Получаем погоду…"; else -> "Погода временно недоступна" }
        val full = if (temperature != null && description != null) "$temperature° · $description" else unavailable
        val compact = when (code) { 1 -> "$temperature° · Почти ясно"; 2 -> "$temperature° · Перем. облачность"; else -> full }
        val cd = if (configured) "Погода. $safeCity. $full. OK — прогноз" else "Погода. Город не выбран. OK — выбрать город"
        return Presentation(safeCity, compact, cd)
    }
}
