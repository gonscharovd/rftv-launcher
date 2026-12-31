package com.rftv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings

/** Open only a real, callable system UI; never scan, pair, or change Bluetooth ourselves. */
internal object BluetoothSettingsRouter {
    fun open(context: Context): BluetoothSettingsRoutePolicy.Result {
        val pm = context.packageManager
        fun supported(info: ActivityInfo): Boolean =
            info.enabled && info.exported && info.applicationInfo.enabled &&
                info.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 &&
                info.packageName != context.packageName &&
                !SettingsNavigationSpec.isEmptySettingsStub(info.name) &&
                (info.permission.isNullOrBlank() ||
                    pm.checkPermission(info.permission, context.packageName) == PackageManager.PERMISSION_GRANTED)

        fun tryRoute(route: BluetoothSettingsRoutePolicy.Route): Boolean {
            val intent = when (route) {
                BluetoothSettingsRoutePolicy.Route.TV_PAIRING -> Intent("com.google.android.intent.action.CONNECT_INPUT")
                BluetoothSettingsRoutePolicy.Route.AOSP_PAIRING -> Intent("com.google.android.intent.action.CONNECT_INPUT")
                    .setComponent(ComponentName("com.android.tv.settings", "com.android.tv.settings.accessories.AddAccessoryActivity"))
                BluetoothSettingsRoutePolicy.Route.BLUETOOTH_SETTINGS -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                BluetoothSettingsRoutePolicy.Route.GENERAL_SETTINGS -> Intent(Settings.ACTION_SETTINGS)
            }
            return runCatching {
                val explicit = intent.component
                val component = if (explicit != null) {
                    pm.getActivityInfo(explicit, 0).takeIf(::supported)?.let { explicit }
                } else {
                    val candidates = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                        .mapNotNull { it.activityInfo?.takeIf(::supported) }
                        .map { ComponentName(it.packageName, it.name) }.distinct()
                    val resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
                        ?.let { ComponentName(it.packageName, it.name) }
                    BluetoothSettingsRoutePolicy.select(candidates, resolved)
                } ?: return false
                context.startActivity(intent.setComponent(component))
                true
            }.getOrDefault(false)
        }
        return BluetoothSettingsRoutePolicy.open(::tryRoute)
    }
}
