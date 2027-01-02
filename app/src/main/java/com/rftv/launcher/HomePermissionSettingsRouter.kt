package com.rftv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings

/** Open only a callable system settings activity. Android alone grants accessibility consent. */
internal object HomePermissionSettingsRouter {
    fun open(context: Context, generalOnly: Boolean = false): HomePermissionSettingsRoutePolicy.Result {
        val pm = context.packageManager
        fun supported(info: ActivityInfo): Boolean =
            info.enabled && info.exported && info.applicationInfo.enabled &&
                info.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 &&
                info.packageName != context.packageName && info.packageName != "android" &&
                !SettingsNavigationSpec.isEmptySettingsStub(info.name) &&
                !SettingsNavigationSpec.isEmptySettingsStub(info.targetActivity) &&
                (info.permission.isNullOrBlank() ||
                    pm.checkPermission(info.permission, context.packageName) == PackageManager.PERMISSION_GRANTED)

        fun tryRoute(route: HomePermissionSettingsRoutePolicy.Route): Boolean {
            if (route == HomePermissionSettingsRoutePolicy.Route.AOSP_TV_ACCESSIBILITY) {
                // Older AOSP TvSettings exposes this actual settings screen without
                // requiring a generic action filter. Verify exact installed capability.
                // https://android.googlesource.com/platform/packages/apps/TvSettings/+/29e0208/Settings/res/xml/preferences.xml
                val component = ComponentName("com.android.tv.settings",
                    "com.android.tv.settings.system.AccessibilityActivity")
                return runCatching {
                    val info = pm.getActivityInfo(component, 0)
                    if (!supported(info) || info.packageName != component.packageName ||
                        info.name != component.className) return false
                    context.startActivity(Intent().setComponent(component))
                    true
                }.getOrDefault(false)
            }
            val intent = when (route) {
                HomePermissionSettingsRoutePolicy.Route.AOSP_TV_ACCESSIBILITY -> return false
                // TV-specific AOSP OEM link; probe actual firmware support, not brand/model.
                HomePermissionSettingsRoutePolicy.Route.TV_ACCESSIBILITY -> Intent("android.settings.ACCESSIBILITY_TV_OEM_LINK")
                HomePermissionSettingsRoutePolicy.Route.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                HomePermissionSettingsRoutePolicy.Route.GENERAL_SETTINGS -> Intent(Settings.ACTION_SETTINGS)
            }
            return runCatching {
                val candidates = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    .mapNotNull { it.activityInfo?.takeIf(::supported) }
                    .map { ComponentName(it.packageName, it.name) }.distinct()
                val resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
                    ?.let { ComponentName(it.packageName, it.name) }
                val component = HomePermissionSettingsRoutePolicy.select(candidates, resolved) ?: return false
                context.startActivity(intent.setComponent(component))
                true
            }.getOrDefault(false)
        }
        return HomePermissionSettingsRoutePolicy.open(generalOnly, ::tryRoute)
    }
}
