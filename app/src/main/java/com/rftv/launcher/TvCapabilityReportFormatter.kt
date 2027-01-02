package com.rftv.launcher

/** Typed, allowlisted report: no raw diagnostic text, application names or identifiers. */
internal object TvCapabilityReportFormatter {
    enum class Home(val label: String) {
        RFTV("RFTV"), STOCK("штатный экран"), UNKNOWN("не определён или другой")
    }

    data class InputCounts(val tuner: Int, val hdmi: Int, val av: Int)

    data class Input(
        val version: String,
        val manufacturer: String,
        val model: String,
        val product: String,
        val device: String,
        val sdk: Int,
        val firmware: List<String>,
        val home: Home,
        val configured: HomeCompatibilityPolicy.SwitchState,
        val bound: Boolean,
        val scopeReady: Boolean,
        val outcome: HomeCompatibilityPolicy.AttemptState.Outcome?,
        val inputs: InputCounts?
    )

    fun format(input: Input): String = buildString {
        appendLine("RFTV TV — локальная диагностика")
        appendLine("Версия RFTV: " + modelField(input.version))
        appendLine("Производитель: " + modelField(input.manufacturer))
        appendLine("Модель: " + modelField(input.model))
        appendLine("Продукт: " + modelField(input.product))
        appendLine("Устройство: " + modelField(input.device))
        appendLine("Android SDK: " + input.sdk)
        appendLine("Сборка: " + input.firmware.map(::modelField).distinct().joinToString(" · ").ifBlank { "неизвестно" })
        appendLine("Текущий HOME: " + input.home.label)
        appendLine("Переключатель Home: " + input.configured.label)
        appendLine("Служба подключена: " + yesNo(input.bound))
        appendLine("Цель активна: " + yesNo(input.scopeReady))
        val outcome = input.outcome?.takeIf { input.scopeReady || it.stopped }
        appendLine("Последняя попытка: " + (outcome?.text ?: "нет данных"))
        appendLine("Входы, видимые Android: " + (input.inputs?.let {
            "ТВ ${it.tuner}, HDMI ${it.hdmi}, AV ${it.av}"
        } ?: "не удалось определить"))
        appendLine("Это сведения Android, а не проверка фактической работы входов.")
        append("RFTV ничего не отправляет. Копирование добавит этот текст в системный буфер обмена.")
    }

    private fun yesNo(value: Boolean) = if (value) "да" else "нет"

    // Model/build fields only. Reject unexpected syntax, address-like and long ID-like values
    // rather than copying raw diagnostics or arbitrarily truncating a secret.
    private val modelPattern = Regex("[\\p{L}\\p{N} ._+()/-]{1,120}")
    private val ipv4 = Regex("(?<![0-9])(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?![0-9])")
    private val longId = Regex("(?i)(?<![a-z0-9])(?:[0-9a-f]{16,}|[0-9]{12,})(?![a-z0-9])")
    private fun modelField(value: String): String {
        val text = value.trim()
        if (!modelPattern.matches(text) || ipv4.containsMatchIn(text) || longId.containsMatchIn(text) ||
            text.equals("unknown", true)) return "неизвестно"
        return text
    }
}
