package com.rftv.launcher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.SharedPreferences
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/** System consent is separate from the existing window-only helper. No window inspection or key logging. */
class HomeKeyCompatibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val press = HomeKeyPressPolicy()
    override fun onServiceConnected() {
        super.onServiceConnected()
        HomeKeyCompatibility.preferences(this).registerOnSharedPreferenceChangeListener(this)
        updateFilter()
    }

    private fun updateFilter() {
        val enabled = HomeKeyCompatibility.armed(this)
        val info = serviceInfo ?: return
        info.flags = if (enabled) AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS else 0
        info.packageNames = arrayOf(packageName)
        serviceInfo = info
        if (!enabled) disableSelf()
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        if (key == HomeKeyCompatibility.ARMED || key == null) updateFilter()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Never handle volume, app shortcuts, TV input, navigation, Back or keyboard data.
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        return press.handle(event.keyCode, event.action, event.repeatCount, event.deviceId, event.downTime,
            HomeKeyCompatibility.armed(this)) {
            runCatching {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setClass(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            }.isSuccess
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        HomeKeyCompatibility.preferences(this).unregisterOnSharedPreferenceChangeListener(this)
        super.onDestroy()
    }
}
