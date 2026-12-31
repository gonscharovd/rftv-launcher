package com.rftv.launcher

/** Wording only. Classifier and controller remain the authority for operations. */
internal object TvManagerPresentation {
    data class SourceRow(val packageId: String, val assessment: ManualPackageEvidence.Assessment?,
                         val availableYellow: Boolean)
    data class SourceSummary(val profileId: String, val title: String, val observations: Int,
                             val rebootChecked: Int, val available: Int)
    data class ReportSummary(val sources: List<SourceSummary>, val totalSources: Int, val availableYellow: Int)

    /** Read only the completed preview. Source counts overlap; never add them up
     * as a list of actions, and never let this summary select an operation. */
    fun reportSummary(rows: List<SourceRow>): ReportSummary {
        data class Accumulator(val title: String, val observed: MutableSet<String> = linkedSetOf(),
                               val rebooted: MutableSet<String> = linkedSetOf(),
                               val available: MutableSet<String> = linkedSetOf())
        val grouped = linkedMapOf<String, Accumulator>()
        val available = rows.filter { it.availableYellow }.mapTo(hashSetOf()) { it.packageId }
        for (row in rows) {
            val evidence = row.assessment?.takeIf { it.eligible } ?: continue
            for (record in evidence.observations) {
                val id = record.profileId.takeIf { it.isNotBlank() } ?: continue
                val title = record.model.replace(Regex("""\s+"""), " ").trim().ifBlank { id }
                    .let { if (it.length > 58) it.take(55) + "…" else it }
                val acc = grouped.getOrPut(id) { Accumulator(title) }
                acc.observed.add(row.packageId)
                if (record.rebootChecked) acc.rebooted.add(row.packageId)
                if (row.availableYellow) acc.available.add(row.packageId)
            }
        }
        val summaries = grouped.map { (id, acc) ->
            SourceSummary(id, acc.title, acc.observed.size, acc.rebooted.size, acc.available.size)
        }.sortedWith(compareByDescending<SourceSummary> { it.observations }
            .thenByDescending { it.rebootChecked }.thenByDescending { it.available }.thenBy { it.profileId })
        return ReportSummary(summaries.take(3), summaries.size, available.size)
    }

    fun sourceSummaryText(summary: ReportSummary): String {
        if (summary.sources.isEmpty()) return "Подходящих рекомендаций из базы нет."
        return buildString {
            append("Сопоставленные отчёты (пакеты / доступные жёлтые):")
            for (source in summary.sources) {
                append("\n• ").append(source.title).append(": ")
                    .append(source.observations).append(" / ").append(source.available)
            }
            if (summary.totalSources > summary.sources.size)
                append("\nДругих отчётов: ").append(summary.totalSources - summary.sources.size)
            append("\nОдин пакет может быть в нескольких отчётах. Это не готовый список отключения.")
        }
    }

    // These are observations from the completed scan, not a permission count.
    // Explain why reference recommendations and locally available switches differ.
    fun manualYellowSummary(rawMatches: Int, recommendations: Int, protectedRecommendations: Int,
                            yellowCount: Int, availableYellow: Int): String = buildString {
        append("\nСовпало с базой: ").append(rawMatches).append(" · есть рекомендации: ").append(recommendations)
        if (protectedRecommendations > 0) append(" · из них защищены: ").append(protectedRecommendations)
        append("\nЖёлтые: ").append(yellowCount).append(" · можно отключить: ").append(availableYellow)
    }

    fun automaticStatus(scanFailed: Boolean, exactProfile: Boolean, access: Boolean, count: Int): String = when {
        scanFailed -> "Проверка недоступна. Только просмотр."
        !exactProfile -> "Нет проверенного списка для этой прошивки"
        !access -> "Список найден. Для проверки нужен доступ."
        count == 0 -> "Нет приложений, которые сейчас можно отключить"
        else -> "Можно отключить приложений: $count"
    }

    // Both reasons remain RED. This only explains the existing lock:
    // lack of evidence must never be presented as a proven system dependency.
    fun redLockLabel(protected: Boolean, conflict: Boolean, previewAvailable: Boolean): String = when {
        protected -> "Защита системы"
        !previewAvailable -> "Проверка недоступна"
        conflict -> "Есть сведения о риске"
        else -> "Не проверен"
    }

    /** Show the actual current scan reason in the ordinary product, not just
     * the debug interface. The general lock message remains authoritative.
     * This is wording only; neither a reason nor a report authorizes a change. */
    fun redLockExplanation(protected: Boolean, conflict: Boolean, previewAvailable: Boolean,
                           specificReason: String? = null): String {
        val headline = when {
            protected -> "Пакет защищён для надёжной работы телевизора. Изменение запрещено."
            !previewAvailable -> "Не удалось проверить пакет. Изменение запрещено до успешной проверки."
            conflict -> "В базе есть предупреждение о риске. Изменение запрещено."
            else -> "Недостаточно данных о безопасности отключения. Изменение запрещено."
        }
        val detail = specificReason?.trim()?.takeIf { it.isNotBlank() && it != headline }
        return if (detail == null) headline else "$headline\n\nПричина: $detail"
    }

    fun rowStatus(status: PackageTrafficLightPolicy.Status, protected: Boolean, variant: Boolean,
                  access: Boolean, editable: Boolean, storeBlocked: Boolean, disabled: Boolean,
                  conflict: Boolean = false, previewAvailable: Boolean = true): String = when {
        protected -> "Защита системы"
        status == PackageTrafficLightPolicy.Status.RED -> redLockLabel(false, conflict, previewAvailable)
        storeBlocked -> "Журнал недоступен · i"
        !access -> "Нужен доступ"
        !editable -> "Изменение заблокировано · i"
        disabled -> "Можно включить"
        status == PackageTrafficLightPolicy.Status.GREEN -> "Проверен для этой прошивки"
        variant -> "Эта прошивка · с предупреждением"
        else -> "Похожие ТВ · с предупреждением"
    }

    // Explanations use already observed trace codes. They do not classify a
    // package or establish a new permission, and a name-only rule describes
    // a conservative precaution rather than claiming the actual system role.
    fun protectedExplanation(codes: List<TraceCode>): String? {
        val reason = when {
            TraceCode.OWN_PACKAGE in codes -> "Это сам RFTV Launcher."
            TraceCode.NON_APPLICATION_UID in codes -> "Идентификатор пакета находится вне диапазона обычных приложений Android."
            TraceCode.SHARED_USER_ID in codes || TraceCode.UID_MULTIPLE_OWNERS in codes ->
                "Пакет использует общий идентификатор. Отключение может затронуть связанные компоненты."
            TraceCode.TV_INPUT in codes -> "Пакет предоставляет вход сигнала или ТВ-тюнер."
            TraceCode.TV_VIEWER in codes -> "Штатное приложение открывает телеканалы или вход сигнала."
            TraceCode.HOME in codes -> "Пакет зарегистрирован как приложение главного экрана."
            TraceCode.SETTINGS in codes -> "Пакет связан с системными настройками телевизора."
            TraceCode.IME in codes -> "Пакет предоставляет системное средство ввода, например клавиатуру."
            TraceCode.INSTALLER in codes || TraceCode.VERIFIER in codes -> "Пакет участвует в установке или проверке приложений."
            TraceCode.AUTHENTICATOR in codes -> "Пакет предоставляет механизм входа в учётные записи."
            TraceCode.VPN in codes -> "Пакет предоставляет службу VPN."
            TraceCode.SCREENSAVER in codes -> "Пакет связан с системной заставкой."
            TraceCode.ACTIVE_ADMIN in codes -> "Пакет зарегистрирован как администратор устройства."
            TraceCode.ACCESSIBILITY in codes -> "Пакет связан со включённой службой специальных возможностей."
            TraceCode.PERSISTENT in codes -> "Пакет помечен Android как постоянный системный компонент."
            TraceCode.CORE_GRANT in codes -> "Пакету выданы критичные системные полномочия."
            TraceCode.PROTECTED_CONSUMER in codes || TraceCode.ESSENTIAL_CONSUMER in codes ->
                "Обнаружена связь с защищённым компонентом телевизора."
            TraceCode.DYNAMIC_ROLE in codes -> "Телевизор зарегистрировал пакет в защищённой системной роли."
            TraceCode.EXACT_PROTECTED_ID in codes || TraceCode.BRIDGE_DENY in codes ->
                "Идентификатор пакета входит в защищённый список системы."
            TraceCode.PROTECTED_PREFIX in codes || TraceCode.NETWORK_NAME in codes ||
                TraceCode.BLUETOOTH_NAME in codes || TraceCode.REMOTE_INPUT_NAME in codes || TraceCode.IME_NAME in codes ->
                "Идентификатор похож на системную категорию. Недостаточно данных о безопасности отключения."
            else -> null
        }
        return reason?.let { "$it Отключение запрещено." }
    }

    enum class SwitchAction(val wording: String) {
        DISABLE("Отключить"),
        DISABLE_WITH_WARNING("Отключить с предупреждением"),
        ENABLE("Включить"),
        RESTORE("Восстановить исходное состояние")
    }

    /** Read actual rendered/native state; an unavailable switch never announces an allowed action. */
    fun switchDescription(name: String, visibleDetails: String, enabled: Boolean,
                          action: SwitchAction, rollbackRequired: Boolean = false,
                          refreshing: Boolean = false): String {
        if (refreshing) return "Обновляем сведения. $name. Изменение недоступно."
        val next = when {
            rollbackRequired -> "Требуется восстановление. Изменение недоступно."
            !enabled -> "Изменение недоступно. Откройте информацию о пакете."
            else -> "Действие: ${action.wording}."
        }
        return "$name. $visibleDetails. $next"
    }

    /** Ordinary recovery summary. A broader scope always states exactly what is outside RFTV. */
    fun recoveryPreviewText(ownedOnly: Boolean, ownedReady: Int, outsideReady: Int, unavailable: Int): String =
        buildString {
            val total = ownedReady + outsideReady
            if (total == 0) append("Сейчас нет приложений, которые можно восстановить.")
            else append("Можно восстановить: $total.")
            if (ownedOnly) {
                append("\nТолько изменения, сделанные RFTV. Другие приложения не изменятся.")
            } else {
                append("\nИзменения RFTV: $ownedReady.")
                append("\nОтключённые вне RFTV: $outsideReady.")
                append("\nМогут вернуться ненужные фоновые функции и реклама.")
            }
            if (unavailable > 0) append("\nНе удалось подтвердить безопасность или состояние: $unavailable. Они останутся без изменений.")
            append("\n\nНикакие данные приложений не удаляются.")
        }

    /** Do not imply that a thrown or incomplete batch had no side effects. */
    fun recoveryResultText(ownedOnly: Boolean, requested: Int, outcomes: List<Boolean>?, failed: Boolean): String {
        if (failed || (outcomes != null && outcomes.size != requested)) {
            return "Не удалось подтвердить результат. Часть приложений могла измениться. Открой восстановление ещё раз, чтобы проверить текущее состояние."
        }
        if (outcomes == null) return "Список изменился. Ничего не изменено. Проверь его ещё раз."
        val success = outcomes.count { it }
        val remaining = requested - success
        return buildString {
            append(if (ownedOnly) "Восстановлено: " else "Включено: ")
            append("$success из $requested.")
            if (remaining > 0) {
                append("\nРезультат не подтверждён: $remaining.")
                append("\nПроверь текущее состояние повторно.")
            }
        }
    }

    fun evidenceCaution(variant: Boolean): String =
        if (variant) "Есть отчёт владельца для этой прошивки. Автоматическое отключение не подтверждено. Связанные функции могут перестать работать."
        else "На этой прошивке результат неизвестен. Связанные функции могут перестать работать."

    fun yellowWarning(variant: Boolean): String =
        (if (variant) "Есть отчёт владельца об отключении на этой прошивке, но это не гарантия безопасности."
        else "Отключение проверяли на других ТВ, но не на этой прошивке.") +
            " Приложение и связанные функции могут перестать работать.\n\nRFTV сохранит исходное состояние. Подробнее о проверках — в кнопке i."
}

/** One accepted operation per rendered screen. A fresh scan creates a new gate;
 * a stale dialog or a rapid second remote action cannot enqueue another mutation. */
internal class TvManagerScreenOperationGate {
    var message: String? = null
        private set

    fun tryBegin(currentScreen: Boolean, progress: String): Boolean {
        if (!currentScreen || message != null) return false
        message = progress
        return true
    }
}

/** UI-thread gate for one recovery preview and its explicit confirmation.
 * Dismissing an accepted operation must not permit another request until it ends.
 */
internal class TvManagerRecoveryScreenGate {
    private enum class Phase { IDLE, PREVIEW, CONFIRMATION, APPLYING }
    private var phase = Phase.IDLE

    fun tryPreview(currentScreen: Boolean): Boolean {
        if (!currentScreen || phase != Phase.IDLE) return false
        phase = Phase.PREVIEW
        return true
    }

    fun previewReady(currentScreen: Boolean): Boolean {
        if (!currentScreen || phase != Phase.PREVIEW) return false
        phase = Phase.CONFIRMATION
        return true
    }

    fun tryApply(currentScreen: Boolean): Boolean {
        if (!currentScreen || phase != Phase.CONFIRMATION) return false
        phase = Phase.APPLYING
        return true
    }

    fun dismissPreview(): Boolean {
        if (phase != Phase.PREVIEW && phase != Phase.CONFIRMATION) return false
        phase = Phase.IDLE
        return true
    }

    fun finishApply() {
        if (phase == Phase.APPLYING) phase = Phase.IDLE
    }
}
