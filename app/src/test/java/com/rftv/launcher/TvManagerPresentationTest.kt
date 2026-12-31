package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class TvManagerPresentationTest {
    @Test fun onlyCurrentScreenCanAcceptOneConfirmedOperation() {
        val gate = TvManagerScreenOperationGate()
        assertFalse(gate.tryBegin(false, "stale"))
        assertNull(gate.message)
        assertTrue(gate.tryBegin(true, "first"))
        assertEquals("first", gate.message)
        assertFalse(gate.tryBegin(true, "duplicate"))
        assertFalse(gate.tryBegin(false, "late"))
        assertEquals("first", gate.message)
        val freshScan = TvManagerScreenOperationGate()
        assertTrue(freshScan.tryBegin(true, "fresh"))
    }

    @Test fun reportRanksDistinctSourceRecommendationsWithoutConferringPermission() {
        fun observation(id: String, reboot: Boolean = true) =
            ManualPackageEvidence.Observation("Model " + id, "Build", profileId = id,
                rebootChecked = reboot, ownerRunConfirmed = reboot)
        fun row(id: String, available: Boolean, vararg observations: ManualPackageEvidence.Observation,
                conflict: Boolean = false) =
            TvManagerPresentation.SourceRow(id, ManualPackageEvidence.Assessment(
                observations = observations.toList(), conflict = conflict), available)
        val rows = listOf(
            row("pkg.a", true, observation("alpha"), observation("alpha"), observation("beta")),
            row("pkg.b", false, observation("alpha"), observation("gamma", false)),
            row("pkg.c", false, observation("blocked"), conflict = true),
            row("pkg.d", false, observation("delta")),
            TvManagerPresentation.SourceRow("pkg.e", null, false))
        val s = TvManagerPresentation.reportSummary(rows)
        assertEquals(1, s.availableYellow)
        assertEquals(4, s.totalSources)
        assertEquals(listOf("alpha", "beta", "delta"), s.sources.map { it.profileId })
        assertEquals(2, s.sources.first().observations)
        assertEquals(1, s.sources.first().available)
        assertEquals(2, s.sources.first().rebootChecked)
        assertFalse(s.sources.any { it.profileId == "blocked" })
        val text = TvManagerPresentation.sourceSummaryText(s)
        assertTrue(text.contains("Model alpha: 2 / 1"))
        assertTrue(text.contains("Один пакет может быть в нескольких"))
        assertTrue(text.contains("Других отчётов: 1"))
        val locked = TvManagerPresentation.reportSummary(rows.map { it.copy(availableYellow = false) })
        assertEquals(0, locked.availableYellow)
        assertEquals(4, locked.totalSources)
        assertTrue(locked.sources.all { it.available == 0 })
        assertEquals("Подходящих рекомендаций из базы нет.",
            TvManagerPresentation.sourceSummaryText(TvManagerPresentation.reportSummary(emptyList())))
    }

    @Test fun manualYellowSummaryExplainsProtectedRecommendationsWithoutPromisingMoreActions() {
        val summary = TvManagerPresentation.manualYellowSummary(45, 18, 7, 11, 0)
        assertTrue(summary.contains("Совпало с базой: 45 · есть рекомендации: 18 · из них защищены: 7"))
        assertTrue(summary.contains("Жёлтые: 11 · можно отключить: 0"))
        assertFalse(TvManagerPresentation.manualYellowSummary(4, 3, 0, 3, 2).contains("защищены"))
    }

    @Test fun automaticStatusSeparatesNoProfileAccessAndNoEligiblePackages() {
        assertTrue(TvManagerPresentation.automaticStatus(false, false, false, 0).contains("Нет проверенного списка"))
        assertTrue(TvManagerPresentation.automaticStatus(false, true, false, 0).contains("нужен доступ"))
        assertTrue(TvManagerPresentation.automaticStatus(false, true, true, 0).contains("Нет приложений"))
        assertEquals("Можно отключить приложений: 3", TvManagerPresentation.automaticStatus(false, true, true, 3))
        assertTrue(TvManagerPresentation.automaticStatus(true, true, true, 3).contains("Только просмотр"))
    }

    @Test fun recoveryGateBlocksRepeatedPreviewsAndRequiresCurrentConfirmation() {
        val gate = TvManagerRecoveryScreenGate()
        assertFalse(gate.tryPreview(false))
        assertFalse(gate.tryApply(true))
        assertTrue(gate.tryPreview(true))
        assertFalse(gate.tryPreview(true))
        assertFalse(gate.tryApply(true))
        assertFalse(gate.previewReady(false))
        assertTrue(gate.previewReady(true))
        assertFalse(gate.tryPreview(true))
        assertFalse(gate.tryApply(false))
        assertTrue(gate.dismissPreview())
        assertFalse(gate.tryApply(true))
        assertTrue(gate.tryPreview(true))
        assertTrue(gate.previewReady(true))
        assertTrue(gate.tryApply(true))
        assertFalse(gate.dismissPreview())
        assertFalse(gate.tryPreview(true))
        assertFalse(gate.tryApply(true))
        gate.finishApply()
        assertTrue(gate.tryPreview(true))
        assertTrue(gate.dismissPreview())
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
        assertEquals("Не проверен", status(color = red))
        assertEquals("Защита системы", status(protected = true))
        assertEquals("Журнал недоступен · i", status(store = true))
        assertEquals("Эта прошивка · с предупреждением", status(variant = true))
        assertEquals("Похожие ТВ · с предупреждением", status())
        assertEquals("Проверен для этой прошивки", status(color = green))
        assertEquals("Можно включить", status(disabled = true))
    }

    @Test fun lockedReasonsDistinguishProtectionConflictAndMissingEvidenceWithoutAllowingChange() {
        assertEquals("Защита системы", TvManagerPresentation.redLockLabel(true, false, false))
        assertEquals("Проверка недоступна", TvManagerPresentation.redLockLabel(false, false, false))
        assertEquals("Есть сведения о риске", TvManagerPresentation.redLockLabel(false, true, true))
        assertEquals("Не проверен", TvManagerPresentation.redLockLabel(false, false, true))
        for ((protected, conflict, available) in listOf(
                Triple(true, false, true), Triple(false, true, true),
                Triple(false, false, false), Triple(false, false, true))) {
            val text = TvManagerPresentation.redLockExplanation(protected, conflict, available)
            assertTrue(text.contains("Изменение запрещено"))
            if (!protected) assertFalse(text.contains("защищён для"))
        }
        assertEquals("Есть сведения о риске", TvManagerPresentation.rowStatus(
            PackageTrafficLightPolicy.Status.RED, false, false, true, true, false, false, true))
        assertEquals("Проверка недоступна", TvManagerPresentation.rowStatus(
            PackageTrafficLightPolicy.Status.RED, false, false, true, true, false, false, false, false))
    }

    @Test fun protectedExplanationUsesObservedRoleNotTheNameAlone() {
        fun reason(vararg codes: TraceCode) = TvManagerPresentation.protectedExplanation(codes.toList())
        assertTrue(reason(TraceCode.OWN_PACKAGE)!!.contains("сам RFTV Launcher"))
        assertTrue(reason(TraceCode.TV_INPUT, TraceCode.NETWORK_NAME)!!.contains("вход сигнала"))
        assertTrue(reason(TraceCode.TV_VIEWER)!!.contains("Штатное приложение"))
        assertTrue(reason(TraceCode.HOME)!!.contains("зарегистрирован как приложение главного экрана"))
        assertTrue(reason(TraceCode.AUTHENTICATOR)!!.contains("учётные записи"))
        assertTrue(reason(TraceCode.NON_APPLICATION_UID, TraceCode.HOME)!!.contains("вне диапазона обычных приложений"))
        assertTrue(reason(TraceCode.CORE_GRANT)!!.contains("системные полномочия"))
        val precaution = reason(TraceCode.NETWORK_NAME)!!
        assertTrue(precaution.contains("Идентификатор похож"))
        assertFalse(precaution.contains("предоставляет"))
        assertTrue(precaution.endsWith("Отключение запрещено."))
        assertNull(reason(TraceCode.ROLES_INCOMPLETE, TraceCode.NO_PREVIEW))
        assertNull(reason(TraceCode.DONOR_ELIGIBLE, TraceCode.ADB_VERIFIED))
    }

    @Test fun switchAnnouncementNeverPromisesBlockedChangesAndUsesOrdinaryLabels() {
        val details = "Включено · Жёлтый · Похожие ТВ · с предупреждением"
        for (action in TvManagerPresentation.SwitchAction.entries) {
            val blocked = TvManagerPresentation.switchDescription("Опросы", details, false, action)
            assertTrue(blocked.startsWith("Опросы. Включено · Жёлтый"))
            assertTrue(blocked.contains("Изменение недоступно"))
            assertFalse(blocked.contains("Действие:"))
            val active = TvManagerPresentation.switchDescription("Опросы", details, true, action)
            assertTrue(active.contains("Действие: ${action.wording}"))
        }
        val refreshing = TvManagerPresentation.switchDescription("Опросы", "Обновляем сведения",
            true, TvManagerPresentation.SwitchAction.DISABLE, refreshing = true)
        assertEquals("Обновляем сведения. Опросы. Изменение недоступно.", refreshing)
        assertFalse(refreshing.contains("Действие:"))
        val recovery = TvManagerPresentation.switchDescription("Опросы", "Отключено",
            false, TvManagerPresentation.SwitchAction.RESTORE, rollbackRequired = true)
        assertTrue(recovery.contains("Требуется восстановление"))
        assertFalse(recovery.contains("Действие:"))
    }

    @Test fun recoverySummarySeparatesOutsideChangesAndDoesNotInventSuccess() {
        val recommended = TvManagerPresentation.recoveryPreviewText(true, 2, 0, 3)
        assertTrue(recommended.contains("Можно восстановить: 2."))
        assertTrue(recommended.contains("Другие приложения не изменятся"))
        assertTrue(recommended.contains("состояние: 3"))
        assertFalse(recommended.contains("реклама"))
        val broad = TvManagerPresentation.recoveryPreviewText(false, 2, 4, 3)
        assertTrue(broad.contains("Можно восстановить: 6."))
        assertTrue(broad.contains("Изменения RFTV: 2."))
        assertTrue(broad.contains("Отключённые вне RFTV: 4."))
        assertTrue(broad.contains("реклама"))
        val empty = TvManagerPresentation.recoveryPreviewText(false, 0, 0, 1)
        assertTrue(empty.contains("нет приложений"))
        assertTrue(empty.contains("состояние: 1"))
        assertEquals("Восстановлено: 2 из 2.",
            TvManagerPresentation.recoveryResultText(true, 2, listOf(true, true), false))
        val partial = TvManagerPresentation.recoveryResultText(false, 3, listOf(true, false, false), false)
        assertTrue(partial.contains("Включено: 1 из 3."))
        assertTrue(partial.contains("Результат не подтверждён: 2."))
        assertFalse(partial.contains("Ничего не изменено"))
        val stale = TvManagerPresentation.recoveryResultText(true, 2, null, false)
        assertTrue(stale.contains("Список изменился"))
        assertTrue(stale.contains("Ничего не изменено"))
        for (unknown in listOf(
                TvManagerPresentation.recoveryResultText(true, 2, null, true),
                TvManagerPresentation.recoveryResultText(false, 2, listOf(true), false))) {
            assertTrue(unknown.contains("Часть приложений могла измениться"))
            assertFalse(unknown.contains("Ничего не изменено"))
        }
    }

    @Test fun independentSameFirmwareReportRemainsWarningOnly() {
        assertFalse(TvManagerPresentation.evidenceCaution(true).contains("результат неизвестен"))
        assertTrue(TvManagerPresentation.evidenceCaution(true).contains("Автоматическое отключение не подтверждено"))
        assertTrue(TvManagerPresentation.yellowWarning(true).contains("не гарантия безопасности"))
        assertTrue(TvManagerPresentation.yellowWarning(false).contains("не на этой прошивке"))
    }

    @Test fun ordinaryRedDetailsKeepSpecificLocalProtectionAndDependencyReasons() {
        val uid = TvManagerPresentation.protectedExplanation(listOf(TraceCode.SHARED_USER_ID))!!
        val protected = TvManagerPresentation.redLockExplanation(true, false, true, uid)
        assertTrue(protected.contains("Изменение запрещено"))
        assertTrue(protected.contains("общий идентификатор"))
        val local = TvManagerPresentation.redLockExplanation(false, false, true,
            "Не удалось подтвердить связи с другими приложениями.")
        assertTrue(local.contains("Недостаточно данных о безопасности отключения"))
        assertTrue(local.contains("связи с другими приложениями"))
        assertFalse(local.contains("защищён для"))
        val conflict = TvManagerPresentation.redLockExplanation(false, true, true,
            "В отчёте владельца указано оставить этот пакет включённым.")
        assertTrue(conflict.contains("В базе есть предупреждение"))
        assertTrue(conflict.contains("оставить этот пакет включённым"))
        val missing = TvManagerPresentation.redLockExplanation(false, false, false,
            "Не подтверждена целостность журнала.")
        assertTrue(missing.contains("целостность журнала"))
        assertTrue(missing.contains("Изменение запрещено"))
        assertEquals(TvManagerPresentation.redLockExplanation(false, false, true),
            TvManagerPresentation.redLockExplanation(false, false, true, " "))
    }

}
