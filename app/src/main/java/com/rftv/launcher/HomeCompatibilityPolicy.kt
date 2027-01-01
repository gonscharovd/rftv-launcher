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
        fun describe(connected: Boolean): String =
            outcome?.takeIf { connected || it.stopped }?.text
                ?: if (connected) "Событие HOME ещё не получено" else "Служба не подключена"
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
