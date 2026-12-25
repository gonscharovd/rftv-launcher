package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class TvManagerPresentationTest {
    @Test fun automaticStatusSeparatesNoProfileAccessAndNoEligiblePackages() {
        assertTrue(TvManagerPresentation.automaticStatus(false, false, false, 0).contains("Нет проверенного списка"))
        assertTrue(TvManagerPresentation.automaticStatus(false, true, false, 0).contains("нужен доступ"))
        assertTrue(TvManagerPresentation.automaticStatus(false, true, true, 0).contains("Нет приложений"))
        assertEquals("Можно отключить приложений: 3", TvManagerPresentation.automaticStatus(false, true, true, 3))
        assertTrue(TvManagerPresentation.automaticStatus(true, true, true, 3).contains("Только просмотр"))
    }

    @Test fun recommendationColorDoesNotImplyAvailableSwitch() {
        val yellow = PackageTrafficLightPolicy.Status.YELLOW
        val red = PackageTrafficLightPolicy.Status.RED
        val green = PackageTrafficLightPolicy.Status.GREEN
        fun status(color: PackageTrafficLightPolicy.Status = yellow, protected: Boolean = false,
                   variant: Boolean = false, access: Boolean = true, editable: Boolean = true,
                   store: Boolean = false, disabled: Boolean = false) =
            TvManagerPresentation.rowStatus(color, protected, variant, access, editable, store, disabled)
        assertEquals("Нужен доступ", status(access = false, editable = false))
        assertEquals("Изменение заблокировано · i", status(editable = false))
        assertEquals("Изменение заблокировано · i", status(color = red))
        assertEquals("Защита системы", status(protected = true))
        assertEquals("Журнал недоступен · i", status(store = true))
        assertEquals("Эта прошивка · с предупреждением", status(variant = true))
        assertEquals("Похожие ТВ · с предупреждением", status())
        assertEquals("Проверен для этой прошивки", status(color = green))
        assertEquals("Можно включить", status(disabled = true))
    }

    @Test fun independentSameFirmwareReportRemainsWarningOnly() {
        assertFalse(TvManagerPresentation.evidenceCaution(true).contains("результат неизвестен"))
        assertTrue(TvManagerPresentation.evidenceCaution(true).contains("Автоматическое отключение не подтверждено"))
        assertTrue(TvManagerPresentation.yellowWarning(true).contains("не гарантия безопасности"))
        assertTrue(TvManagerPresentation.yellowWarning(false).contains("не на этой прошивке"))
    }
}
