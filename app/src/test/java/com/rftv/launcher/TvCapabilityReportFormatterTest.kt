package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class TvCapabilityReportFormatterTest {
    private val input = TvCapabilityReportFormatter.Input(
        "0.9.87", "Acme", "Model 4K", "product-x", "device-x", 28,
        listOf("V8-R51MT05-LF1V435.020548", "RP1A.200720.012"),
        TvCapabilityReportFormatter.Home.STOCK, HomeCompatibilityPolicy.SwitchState.ON,
        true, true, HomeCompatibilityPolicy.AttemptState.Outcome.LAUNCH_REQUESTED,
        TvCapabilityReportFormatter.InputCounts(1, 3, 1)
    )

    @Test fun reportContainsOnlyTypedCapabilities() {
        val report = TvCapabilityReportFormatter.format(input)
        assertTrue(report.contains("Модель: Model 4K"))
        assertTrue(report.contains("Android SDK: 28"))
        assertTrue(report.contains("V8-R51MT05-LF1V435.020548"))
        assertTrue(report.contains("Текущий HOME: штатный экран"))
        assertTrue(report.contains("Переключатель Home: включён"))
        assertTrue(report.contains("Служба подключена: да"))
        assertTrue(report.contains("результат не подтверждён"))
        assertTrue(report.contains("ТВ 1, HDMI 3, AV 1"))
        assertFalse(report.contains("package"))
        assertFalse(report.contains("Fingerprint"))
    }

    @Test fun unrecognizedFieldsAreRedactedWithoutRawDiagnostics() {
        val report = TvCapabilityReportFormatter.format(input.copy(
            manufacturer = "bad@example.com", model = "aa:bb:cc:dd:ee:ff", product = "192.168.1.23",
            device = "123456789012345", firmware = listOf("0123456789abcdef", "bad\nserial=123", "x".repeat(121)),
            sdk = 24, home = TvCapabilityReportFormatter.Home.UNKNOWN,
            configured = HomeCompatibilityPolicy.SwitchState.UNKNOWN, bound = false, scopeReady = false,
            outcome = null, inputs = null))
        for (secret in listOf("bad@example.com", "aa:bb:cc:dd:ee:ff", "192.168.1.23",
            "123456789012345", "0123456789abcdef", "serial=123", "x".repeat(121))) {
            assertFalse("Unexpected field leaked: $secret", report.contains(secret))
        }
        assertTrue(report.contains("Android SDK: 24"))
        assertTrue(report.contains("Текущий HOME: не определён или другой"))
        assertTrue(report.contains("Входы, видимые Android: не удалось определить"))
    }
}
