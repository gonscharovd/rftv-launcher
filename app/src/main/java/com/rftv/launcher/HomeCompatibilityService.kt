package com.rftv.launcher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/** Only enabled through the user's Android Accessibility settings. */
class HomeCompatibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    companion object {
        @Volatile internal var isBound: Boolean = false
            private set
        @Volatile internal var connectedTarget: String? = null
            private set
        // One ephemeral outcome independent of binding; no content or event history.
        internal val attempt = HomeCompatibilityPolicy.AttemptState()

        // Avoid adding our own transition animation after the OEM has opened HOME.
        internal fun redirectIntent(context: android.content.Context): Intent =
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setClass(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
    private var target: ComponentName? = null
    private var rateLimit = HomeCompatibilityPolicy.RateLimit()
    override fun onServiceConnected() {
        super.onServiceConnected()
        isBound = true
        HomeCompatibility.preferences(this).registerOnSharedPreferenceChangeListener(this)
        updateScope()
    }

    private fun updateScope() {
        val selected = HomeCompatibility.selected(this)
        target = selected?.takeIf { candidate ->
            HomeCompatibility.candidates(this).any { it.component == candidate }
        }
        rateLimit = HomeCompatibilityPolicy.RateLimit()
        connectedTarget = null
        val info = serviceInfo ?: return
        // Never subscribe to all packages, or request key events or window contents.
        info.packageNames = arrayOf(target?.packageName ?: packageName)
        info.eventTypes = if (target == null) 0 else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        info.flags = 0
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        // AOSP waits notificationTimeout milliseconds before dispatching each scoped window event.
        // There is no need to batch these rare events; the exact-window rate gate still applies.
        info.notificationTimeout = 0L
        serviceInfo = info
        connectedTarget = target?.flattenToString()
        if (target == null) disableSelf()
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        if (key == HomeCompatibility.TARGET || key == null) updateScope()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val selected = target ?: return
        if (event == null || HomeCompatibility.selected(this) != selected ||
            event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val observedPackage = event.packageName?.toString() ?: return
        val observedClass = event.className?.toString() ?: return
        if (observedPackage != selected.packageName) return
        if (observedClass != selected.className) {
            attempt.record(HomeCompatibilityPolicy.AttemptState.Outcome.OTHER_WINDOW)
            return
        }
        attempt.record(HomeCompatibilityPolicy.AttemptState.Outcome.EXACT_WINDOW)
        val now = SystemClock.uptimeMillis()
        if (!HomeCompatibilityPolicy.matches(
                HomeCompatibilityPolicy.Component(selected.packageName, selected.className),
                HomeCompatibilityPolicy.Component(observedPackage, observedClass),
                HomeCompatibility.selected(this) == selected, true, now - event.eventTime)) return
        // Re-check the narrow scope against today's installed components after an update.
        if (HomeCompatibility.candidates(this).none { it.component == selected }) {
            HomeCompatibility.clear(this)
            attempt.record(HomeCompatibilityPolicy.AttemptState.Outcome.TARGET_UNAVAILABLE)
            return
        }
        val checkedNow = SystemClock.uptimeMillis()
        if (checkedNow - event.eventTime !in 0..2000 || HomeCompatibility.selected(this) != selected) return
        when (rateLimit.decide(checkedNow)) {
            HomeCompatibilityPolicy.RateLimit.Decision.IGNORE -> return
            HomeCompatibilityPolicy.RateLimit.Decision.STOP -> {
                HomeCompatibility.preferences(this).edit().remove(HomeCompatibility.TARGET)
                    .putBoolean(HomeCompatibility.STOPPED, true).apply()
                attempt.record(HomeCompatibilityPolicy.AttemptState.Outcome.LOOP_STOPPED)
                disableSelf()
                return
            }
            HomeCompatibilityPolicy.RateLimit.Decision.REDIRECT -> Unit
        }
        // Open only our own HOME activity; no synthetic key events, no shell or app changes.
        attempt.launch(open = {
            startActivity(redirectIntent(this))
        }, disarm = {
            target = null
            connectedTarget = null
            try { HomeCompatibility.clear(this) } finally { disableSelf() }
        })
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        isBound = false
        connectedTarget = null
        target = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isBound = false
        connectedTarget = null
        target = null
        HomeCompatibility.preferences(this).unregisterOnSharedPreferenceChangeListener(this)
        super.onDestroy()
    }
}
