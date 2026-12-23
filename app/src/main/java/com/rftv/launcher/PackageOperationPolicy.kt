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
        val hasOriginalState: Boolean
    )

    data class Access(
        val mode: AccessMode,
        val packageStateChange: Boolean,
        val hidePackage: Boolean,
        val verified: Boolean
    )

    data class Decision(
        val allowed: Boolean,
        val reason: String,
        val requiresExplicitWarning: Boolean = false
    )

    fun canDisable(candidate: Candidate, access: Access, mode: Mode = Mode.AUTOMATIC): Decision {
        if (candidate.packageName.isBlank()) return deny("Не указан идентификатор пакета.")
        if (candidate.isOwnPackage) return deny("Нельзя отключить сам RFTV Launcher.")
        if (candidate.isProtected) return deny("Пакет входит в защищённую системную категорию.")
        if (candidate.confidence == Confidence.LOW) {
            return deny("Нельзя отключить пакет с низкой уверенностью анализа: назначение или последствия недостаточно подтверждены.")
        }
        // Both cleanup modes stay read-only without a confirmed exact firmware profile.
        if (!candidate.exactDeviceProfileMatch) return deny("Нет точного подтверждённого профиля этой прошивки; доступен только анализ.")
        if (mode == Mode.AUTOMATIC) {
            if (!candidate.explicitlyVerifiedOptional) return deny("Пакет не подтверждён как необязательный для этой прошивки.")
            if (candidate.confidence != Confidence.HIGH) return deny("Уверенность анализа ниже высокой.")
            if (!candidate.dependenciesChecked || candidate.hasUnresolvedDependencies) {
                return deny("Зависимости пакета не проверены или остались неизвестные зависимости.")
            }
        }
        if (!candidate.currentlyEnabled) return deny("Пакет уже отключён; RFTV не должен перезаписывать его состояние.")
        if (!candidate.hasOriginalState) return deny("Исходное состояние не сохранено.")
        if (!access.verified) return deny("Привилегированный канал не прошёл проверку.")
        if (access.mode == AccessMode.NONE) return deny("Не определён поддерживаемый источник привилегированного доступа.")
        if (!access.packageStateChange && !access.hidePackage) return deny("Нет подтверждённой возможности управлять пакетами.")
        return if (mode == Mode.AUTOMATIC) {
            allow("Пакет прошёл строгую проверку профиля; требуется отдельное подтверждение владельца.")
        } else {
            val requiresWarning = !candidate.explicitlyVerifiedOptional ||
                candidate.confidence != Confidence.HIGH ||
                !candidate.dependenciesChecked ||
                candidate.hasUnresolvedDependencies
            Decision(
                true,
                if (requiresWarning) {
                    "Ручной выбор не подтверждён профилем или анализом. Назначение и возможные последствия неизвестны."
                } else {
                    "Пакет прошёл проверку профиля; ручное изменение всё равно требует подтверждения владельца."
                },
                requiresExplicitWarning = requiresWarning
            )
        }
    }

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

    /** A confirmation is valid only for the exact nonempty set shown to the owner. */
    fun matchesConfirmedBatch(confirmed: List<String>, current: List<String>): Boolean =
        confirmed.isNotEmpty() && confirmed.size == confirmed.toSet().size &&
            current.size == current.toSet().size && confirmed.toSet() == current.toSet()

    fun shouldRollbackBatch(appliedCount: Int, failed: Boolean): Boolean =
        appliedCount > 0 && failed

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
