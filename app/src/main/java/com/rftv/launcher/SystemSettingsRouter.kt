package com.rftv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings

/** Open a verified callable system screen rather than treating an implicit intent as success. */
internal object SystemSettingsRouter {
    fun open(context: Context, wifi: Boolean): SystemSettingsRoutePolicy.Result {
        val pm = context.packageManager
        fun supported(info: ActivityInfo): Boolean =
            info.enabled && info.exported && info.applicationInfo.enabled &&
                info.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 &&
                info.packageName != context.packageName && info.packageName != "android" &&
                !SettingsNavigationSpec.isEmptySettingsStub(info.name) &&
                !SettingsNavigationSpec.isEmptySettingsStub(info.targetActivity) &&
                (info.permission.isNullOrBlank() ||
                    pm.checkPermission(info.permission, context.packageName) == PackageManager.PERMISSION_GRANTED)

        fun tryRoute(route: SystemSettingsRoutePolicy.Route): Boolean {
            val intent = when (route) {
                SystemSettingsRoutePolicy.Route.WIFI -> Intent(Settings.ACTION_WIFI_SETTINGS)
                SystemSettingsRoutePolicy.Route.WIRELESS -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
                SystemSettingsRoutePolicy.Route.GENERAL -> Intent(Settings.ACTION_SETTINGS)
            }
            return runCatching {
                val candidates = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    .mapNotNull { it.activityInfo?.takeIf(::supported) }
                    .map { ComponentName(it.packageName, it.name) }.distinct()
                val default = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
                    ?.let { ComponentName(it.packageName, it.name) }
                val component = SystemSettingsRoutePolicy.select(candidates, default) ?: return false
                context.startActivity(intent.setComponent(component))
                true
            }.getOrDefault(false)
        }
        return SystemSettingsRoutePolicy.open(wifi, ::tryRoute)
    }
}
