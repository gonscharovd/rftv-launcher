package com.rftv.launcher

/**
 * Pure safety rules for package state changes.
 *
 * This policy does not execute commands or infer that a package is safe from its
 * name. A privileged provider must independently confirm the requested action.
 */
internal object PackageOperationPolicy {
    enum class AccessMode {
        NONE,
        LOCAL_ADB_SHELL,
        LOCAL_ADB_ROOT
    }

    enum class Mode { AUTOMATIC, MANUAL }

    enum class Confidence { HIGH, MEDIUM, LOW }

    enum class EnabledSetting(val value: Int) {
        DEFAULT(0),
        ENABLED(1),
        DISABLED(2),
        DISABLED_USER(3),
        DISABLED_UNTIL_USED(4);

        companion object {
            fun from(value: Int): EnabledSetting? = entries.firstOrNull { it.value == value }
        }
    }

    data class Candidate(
        val packageName: String,
        val isOwnPackage: Boolean,
        val isProtected: Boolean,
        val exactDeviceProfileMatch: Boolean,
        val explicitlyVerifiedOptional: Boolean,
        val confidence: Confidence,
        val dependenciesChecked: Boolean,
        val hasUnresolvedDependencies: Boolean,
        val currentlyEnabled: Boolean,
        val hasOriginalState: Boolean,
        val corroboratedManualObservation: Boolean = false,
        val individualWarningOnly: Boolean = false
    )

    data class Access(
        val mode: AccessMode,
        val packageStateChange: Boolean,
        val hidePackage: Boolean,
        val verified: Boolean
    )

    data class Decision(
        val allowed: Boolean,
        val reason: String
    )

    fun canDisable(candidate: Candidate, access: Access, mode: Mode = Mode.AUTOMATIC): Decision {
        if (candidate.packageName.isBlank()) return deny("Не указан идентификатор пакета.")
        if (candidate.isOwnPackage) return deny("Нельзя отключить сам RFTV Launcher.")
        if (candidate.isProtected) return deny("Пакет входит в защищённую системную категорию.")
        if (candidate.individualWarningOnly && (mode != Mode.MANUAL || candidate.exactDeviceProfileMatch || !candidate.corroboratedManualObservation)) {
            return deny("Связанные функции допускают только отдельное ручное отключение с предупреждением.")
        }
        if (candidate.confidence == Confidence.LOW) {
            return deny("Нельзя отключить пакет с низкой уверенностью анализа: назначение или последствия недостаточно подтверждены.")
        }
        val manualObservation = mode == Mode.MANUAL && !candidate.exactDeviceProfileMatch &&
            candidate.corroboratedManualObservation && candidate.confidence == Confidence.MEDIUM
        if (!manualObservation) {
            if (!candidate.exactDeviceProfileMatch) return deny("Нет подтверждения для этой прошивки. Доступен только анализ.")
            if (!candidate.explicitlyVerifiedOptional) return deny("Пакет не подтверждён как необязательный для этой прошивки.")
        }
        if (mode == Mode.AUTOMATIC && candidate.confidence != Confidence.HIGH) return deny("Уверенность анализа ниже высокой.")
        if (!candidate.dependenciesChecked || candidate.hasUnresolvedDependencies) {
            return deny("Зависимости пакета не проверены или остались неизвестные зависимости.")
        }
        if (!candidate.currentlyEnabled) return deny("Пакет уже отключён; RFTV не должен перезаписывать его состояние.")
        if (!candidate.hasOriginalState) return deny("Исходное состояние не сохранено.")
        if (!access.verified) return deny("Привилегированный канал не прошёл проверку.")
        if (access.mode == AccessMode.NONE) return deny("Не определён поддерживаемый источник привилегированного доступа.")
        if (!access.packageStateChange && !access.hidePackage) return deny("Нет подтверждённой возможности управлять пакетами.")
        if (manualObservation) return allow(
            "На других устройствах отключение проверяли после перезапуска. На этом ТВ результат неизвестен. Только ручное отключение с подтверждением."
        )
        return if (mode == Mode.AUTOMATIC) {
            allow("Пакет прошёл строгую проверку профиля; требуется отдельное подтверждение владельца.")
        } else {
            if (candidate.confidence == Confidence.MEDIUM) {
                allow("Уверенность средняя. Проверь описание и последствия перед подтверждением.")
            } else allow("Пакет прошёл проверку профиля. Подтверди ручное изменение.")
        }
    }

    fun canEnableState(state: Int): Boolean =
        state == EnabledSetting.DISABLED.value || state == EnabledSetting.DISABLED_USER.value

    fun canEnablePreExisting(traffic: PackageTrafficLightPolicy.Status, state: Int, effectivelyEnabled: Boolean,
                             suspended: Boolean, dependenciesVerified: Boolean, accessVerified: Boolean,
                             hasPendingOperation: Boolean): Boolean =
        traffic != PackageTrafficLightPolicy.Status.RED && canEnableState(state) && !effectivelyEnabled &&
            !suspended && dependenciesVerified && accessVerified && !hasPendingOperation

    fun canRestore(
        packageName: String,
        isOwnPackage: Boolean,
        isProtected: Boolean,
        hasOriginalState: Boolean,
        changedByRftv: Boolean,
        access: Access
    ): Decision {
        if (packageName.isBlank()) return deny("Не указан идентификатор пакета.")
        if (isOwnPackage) return deny("Восстановление собственного пакета RFTV через TV Manager запрещено.")
        if (isProtected) return deny("Защищённый пакет нельзя изменять через общий механизм восстановления.")
        if (!changedByRftv) return deny("Нет подтверждённой записи, что пакет изменял RFTV.")
        if (!hasOriginalState) return deny("Не найдено исходное состояние пакета.")
        if (!access.verified) return deny("Привилегированный канал не прошёл проверку.")
        if (access.mode == AccessMode.NONE) return deny("Не определён поддерживаемый источник привилегированного доступа.")
        if (!access.packageStateChange && !access.hidePackage) return deny("Нет подтверждённой возможности управлять пакетами.")
        return allow("Можно восстановить только сохранённое исходное состояние этого пакета.")
    }

    /** The recovery-only action may never enable a package with no RFTV operation. */
    fun matchesRestoreScope(ownedOnly: Boolean, operationId: String?): Boolean =
        !ownedOnly || !operationId.isNullOrBlank()

    /** A confirmation is valid only for the exact nonempty set shown to the owner. */
    fun matchesConfirmedBatch(confirmed: List<String>, current: List<String>): Boolean =
        confirmed.isNotEmpty() && confirmed.size == confirmed.toSet().size &&
            current.size == current.toSet().size && confirmed.toSet() == current.toSet()

    /** A failed package may already have an active snapshot. Restore it first,
     * then undo the earlier successful changes in reverse order. */
    fun rollbackTargets(applied: List<String>, failedActiveSnapshot: String?): List<String> =
        buildList {
            failedActiveSnapshot?.let(::add)
            addAll(applied.asReversed())
        }.distinct()

    private fun allow(reason: String) = Decision(true, reason)
    private fun deny(reason: String) = Decision(false, reason)
}

/**
 * Keeps the manual cleanup switch aligned with the only two reversible actions:
 * disable an enabled package with no RFTV snapshot, or restore a package that
 * RFTV previously disabled. A package disabled before RFTV is never enabled here.
 */
internal object ManualPackageTogglePolicy {
    enum class Action { DISABLE, RESTORE, NONE }

    fun action(currentlyDisabled: Boolean, hasRftvSnapshot: Boolean): Action = when {
        currentlyDisabled && hasRftvSnapshot -> Action.RESTORE
        !currentlyDisabled && !hasRftvSnapshot -> Action.DISABLE
        else -> Action.NONE
    }

    fun isEnabled(
        channelReady: Boolean,
        currentlyDisabled: Boolean,
        hasRftvSnapshot: Boolean,
        canDisable: Boolean
    ): Boolean {
        if (!channelReady) return false
        return when (action(currentlyDisabled, hasRftvSnapshot)) {
            Action.RESTORE -> true
            Action.DISABLE -> canDisable
            Action.NONE -> false
        }
    }
}


/** Borrowed package state is committed only after read-back and the journal commit. */
internal object PreExistingEnableTransaction {
    enum class Result { ENABLED, ROLLED_BACK, RECOVERY_REQUIRED }

    fun execute(original: Int, enable: () -> Boolean, read: () -> Int,
                rollback: () -> Boolean, finish: (Boolean) -> Boolean,
                effectivelyEnabled: () -> Boolean = { true }): Result {
        val sent = runCatching(enable).getOrDefault(false)
        val state = read()
        if (sent && state == 1 && runCatching(effectivelyEnabled).getOrDefault(false) && runCatching { finish(true) }.getOrDefault(false)) return Result.ENABLED
        // Do not overwrite a third, unexpected state chosen by the user or system.
        val originalVerified = state == original ||
            (state == 1 && runCatching(rollback).getOrDefault(false) && read() == original)
        return if (originalVerified && runCatching { finish(false) }.getOrDefault(false)) Result.ROLLED_BACK
        else Result.RECOVERY_REQUIRED
    }
}
