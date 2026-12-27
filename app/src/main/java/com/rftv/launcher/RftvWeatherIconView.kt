package com.rftv.launcher

import android.content.Context

/** Home and forecast use the same local Lucide vectors and WMO condition mapping. */
internal class RftvWeatherIconView(context: Context, weatherCode: Int?, tint: Int) :
    RftvGlyphView(context, RftvIconResources.weather(weatherCode), tint) {

    init {
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWeatherCode(weatherCode)
    }

    fun setWeatherCode(code: Int?) {
        contentDescription = code?.let(RftvWeatherRepository::weatherDescription) ?: "Погода"
        setGlyphResource(RftvIconResources.weather(code))
    }
}
