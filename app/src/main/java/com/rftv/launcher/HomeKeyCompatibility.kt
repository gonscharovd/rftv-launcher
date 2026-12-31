package com.rftv.launcher

import android.content.Context
import android.view.accessibility.AccessibilityManager

/** Independent opt-in; the older window-only service keeps its original permissions. */
internal object HomeKeyCompatibility {
    const val ARMED = "armed"
    fun preferences(context: Context) = context.getSharedPreferences("rftv_direct_home_key", Context.MODE_PRIVATE)
    fun armed(context: Context) = preferences(context).getBoolean(ARMED, false)
    fun arm(context: Context) = preferences(context).edit().putBoolean(ARMED, true).commit()
    fun clear(context: Context) { preferences(context).edit().remove(ARMED).apply() }

    fun systemPermissionEnabled(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { service ->
                val info = service.resolveInfo.serviceInfo
                info.packageName == context.packageName && info.name == HomeKeyCompatibilityService::class.java.name
            }
    }.getOrDefault(false)

    fun summary(context: Context): String = when {
        !armed(context) -> "Выключен. Если ТВ не позволяет заменить главный экран."
        !systemPermissionEnabled(context) -> "Разреши «RFTV — кнопка Home» в специальных возможностях."
        else -> "Разрешение получено. Проверь Home и удержание громкости на пульте."
    }
}
