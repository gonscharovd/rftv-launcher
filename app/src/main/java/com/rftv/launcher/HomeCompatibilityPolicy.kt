package com.rftv.launcher

/** Pure policy: only an exact, selected HOME component can trigger a redirect. */
internal object HomeCompatibilityPolicy {
    data class Component(val packageName: String, val className: String)

    fun eligible(component: Component, ownPackage: String, verifiedSystemHome: Boolean,
                 protectedTvViewer: Boolean): Boolean {
        if (!verifiedSystemHome || protectedTvViewer || component.packageName == ownPackage ||
            component.packageName == "android" || component.packageName == "com.android.settings") return false
        val name = component.className.substringAfterLast('.').lowercase(java.util.Locale.ROOT)
        return name.isNotBlank() && listOf("fallback", "resolver", "setup", "settings", "factory", "provision")
            .none { name.contains(it) }
    }

    /** Never guess between multiple safe alternatives if Android has no resolved stock HOME. */
    fun choose(candidates: List<Component>, resolved: Component?): Component? =
        candidates.distinct().let { safe -> resolved?.takeIf { it in safe } ?: safe.singleOrNull() }

    fun matches(selected: Component?, observed: Component?, armed: Boolean,
                isWindowStateEvent: Boolean, eventAgeMs: Long): Boolean =
        selected != null && selected == observed && armed && isWindowStateEvent &&
            eventAgeMs in 0..2000

    enum class SwitchState(val label: String) {
        ON("включён"), OFF("выключен"), UNKNOWN("не удалось проверить")
    }

    /** Settings.Secure lists configured components, not running services. Do not retain the list. */
    fun configuredSwitch(raw: String?, own: Component): SwitchState {
        if (raw == null) return SwitchState.UNKNOWN
        var malformed = false
        for (entry in raw.split(':').filter { it.isNotEmpty() }) {
            val parts = entry.split('/')
            if (parts.size != 2 || parts.any { it.isBlank() || it.any(Char::isWhitespace) } ||
                parts[1] == ".") {
                malformed = true
                continue
            }
            val name = if (parts[1].startsWith(".")) parts[0] + parts[1] else parts[1]
            if (Component(parts[0], name) == own) return SwitchState.ON
        }
        return if (malformed) SwitchState.UNKNOWN else SwitchState.OFF
    }

    data class SetupState(val configured: SwitchState, val bound: Boolean, val scopeReady: Boolean) {
        fun summary(): String = when {
            scopeReady -> "Служба подключена. Проверь Home из другого приложения."
            bound -> "Служба подключена, но цель перехвата не активирована."
            configured == SwitchState.ON -> "Переключатель включён, но ТВ не подключил службу."
            configured == SwitchState.OFF -> "Включи «RFTV — кнопка Home» в специальных возможностях ТВ."
            else -> "Не удалось проверить переключатель в ТВ. Проверь его в специальных возможностях."
        }

        fun guidance(): String = when {
            scopeReady -> "Штатный лаунчер останется установленным. Режим можно выключить здесь."
            bound -> "Служба запущена, но безопасный штатный экран не подтверждён. Не отключай приложения ТВ."
            configured == SwitchState.ON ->
                "ТВ ещё не запустил службу. Проверь, разрешён ли автозапуск RFTV, если у ТВ есть такая настройка."
            else -> "Нажми «Настройки ТВ» → Настройки устройства (или Система) → Специальные возможности → RFTV — кнопка Home."
        }
    }

    /** A single in-memory outcome, not a history. Retain the failure even if disarming unbinds the service. */
    class AttemptState {
        enum class Outcome(val text: String, val stopped: Boolean = false) {
            OTHER_WINDOW("Окно штатного приложения отличается от HOME"),
            EXACT_WINDOW("Точное окно HOME получено"),
            LAUNCH_REQUESTED("Запрошено открытие RFTV (результат не подтверждён)"),
            LAUNCH_FAILED("ТВ отклонил открытие RFTV; перехват остановлен", true),
            TARGET_UNAVAILABLE("Штатный экран перестал подтверждаться; перехват остановлен", true),
            LOOP_STOPPED("Перехват остановлен: обнаружен повторный переход", true)
        }
        @Volatile var outcome: Outcome? = null
            private set
        fun reset() { outcome = null }
        fun record(value: Outcome) { outcome = value }
        fun launch(open: () -> Unit, disarm: () -> Unit) {
            if (runCatching(open).isSuccess) {
                record(Outcome.LAUNCH_REQUESTED)
            } else {
                // Even if clearing the target synchronously resets this state,
                // the final observable outcome is the reason we stopped.
                try { disarm() } finally { record(Outcome.LAUNCH_FAILED) }
            }
        }
        fun describe(scopeReady: Boolean): String =
            outcome?.takeIf { scopeReady || it.stopped }?.text
                ?: if (scopeReady) "Событие HOME ещё не получено" else "Перехват не готов"
    }

    /** Stop on a redirect loop, and ignore duplicate window events. */
    class RateLimit {
        enum class Decision { REDIRECT, IGNORE, STOP }
        private val redirects = java.util.ArrayDeque<Long>()
        fun decide(now: Long): Decision {
            while (redirects.isNotEmpty() && now - redirects.peekFirst() > 20_000L) redirects.removeFirst()
            if (redirects.isNotEmpty() && now - redirects.peekLast() < 1_500L) return Decision.IGNORE
            if (redirects.size >= 3) return Decision.STOP
            redirects.addLast(now)
            return Decision.REDIRECT
        }
    }
}
