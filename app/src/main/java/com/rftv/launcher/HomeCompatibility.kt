package com.rftv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/** User-selected compatibility for OEMs that ignore the Android HOME default.
 * No global key interception, screen contents, package-state or permission changes.
 */
internal object HomeCompatibility {
    const val PREFERENCES = "home_compatibility"
    const val TARGET = "selected_home_component"
    const val STOPPED = "stopped_after_loop"
    data class Candidate(val component: ComponentName, val label: String)

    private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    fun isRftvHome(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val resolved = pm.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        resolved != null && resolved.packageName == context.packageName &&
            resolved.name == MainActivity::class.java.name && resolved.enabled && resolved.exported
    }.getOrDefault(false)

    fun candidates(context: Context): List<Candidate> = runCatching {
        val pm = context.packageManager
        // Do not redirect a shared Live TV/input viewer, even if it also declares HOME.
        val protected = TvInputInventory.protectedViewerPackages(context) + TvInputSourcePolicy.knownNativeViewers
        pm.queryIntentActivities(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                val component = ComponentName(info.packageName, info.name)
                val eligible = HomeCompatibilityPolicy.eligible(
                    HomeCompatibilityPolicy.Component(info.packageName, info.name), context.packageName,
                    info.enabled && info.exported && info.applicationInfo.enabled &&
                        info.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                    info.packageName in protected
                )
                if (!eligible) null else Candidate(component, result.loadLabel(pm)?.toString()
                    ?.takeIf { it.isNotBlank() } ?: info.packageName)
            }.distinctBy { it.component }.sortedBy { it.label }
    }.getOrDefault(emptyList())

    fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    fun selected(context: Context): ComponentName? =
        preferences(context).getString(TARGET, null)?.let(ComponentName::unflattenFromString)

    fun arm(context: Context, candidate: ComponentName): Boolean {
        if (!isRftvHome(context) || candidates(context).none { it.component == candidate }) return false
        return preferences(context).edit().putString(TARGET, candidate.flattenToString()).remove(STOPPED).commit()
    }

    fun clear(context: Context) {
        preferences(context).edit().remove(TARGET).remove(STOPPED).apply()
    }

    fun systemPermissionEnabled(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { service ->
                val info = service.resolveInfo.serviceInfo
                info.packageName == context.packageName && info.name == HomeCompatibilityService::class.java.name
            }
    }.getOrDefault(false)

    fun summary(context: Context): String = when {
        preferences(context).getBoolean(STOPPED, false) -> "Режим остановлен: обнаружен повторный переход."
        selected(context) == null -> "Выключен. Только если кнопка Home ведёт не в RFTV."
        !systemPermissionEnabled(context) -> "Нужно включить разрешение в специальных возможностях ТВ."
        !isRftvHome(context) -> "Приостановлен: выбери RFTV главным экраном."
        else -> "Включён для выбранного штатного экрана. Проверь Home на пульте."
    }

    fun permissionIntent() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
}
