package com.rftv.launcher

/** Allowlisted, local-only TV capability report. */
internal object TvCapabilityReportFormatter {
    data class Input(val version:String,val manufacturer:String,val model:String,val product:String,val device:String,val sdk:Int,val firmware:String,val home:String,val homeDiagnostics:String)
    fun format(input: Input): String {
        val blocked = listOf("serial", "mac", "ip", "android_id", "account", "adb key", "password", "secret", "пакет", "package")
        val diagnostics = input.homeDiagnostics.lineSequence().filterNot { line -> blocked.any { line.contains(it, true) } }.joinToString("\n")
        return "RFTV TV — локальная диагностика\nВерсия RFTV: " + safe(input.version) +
            "\nПроизводитель: " + safe(input.manufacturer) + "\nМодель: " + safe(input.model) +
            "\nProduct: " + safe(input.product) + "\nDevice: " + safe(input.device) +
            "\nAndroid SDK: " + input.sdk + "\nFirmware build: " + safe(input.firmware) +
            "\nHOME: " + safe(input.home) + "\nHome capability (read-only):\n" + diagnostics +
            "\nСетевые данные, аккаунты, серийные номера, ключи ADB и список приложений не включены."
    }
    private fun safe(value:String)=value.replace(Regex("[\\r\\n]")," ").trim().take(240)
}
