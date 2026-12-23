package com.rftv.launcher

import android.content.pm.PackageInfo
import android.content.pm.PermissionInfo
import android.content.pm.ServiceInfo

/** Inspect manifest metadata, including components disabled for the current user. */
internal object LocalPackageComponents {
    private const val JOB_CLASS = "androidx.work.impl.background.systemjob.SystemJobService"
    private const val JOB_PERMISSION = "android.permission.BIND_JOB_SERVICE"
    private const val RECEIVER_SUFFIX = ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"

    @Suppress("DEPRECATION")
    fun blockedReason(
        info: PackageInfo,
        permissionInventory: () -> List<PackageInfo>,
        isPlatformPermission: (String) -> Boolean
    ): String? {
        val id = info.packageName
        // Android 9 service manager returns the same result for absent and hidden services.
        if (id == "com.android.printspooler")
            return "Не удалось подтвердить, что печать и печать в PDF недоступны на этом ТВ."
        val declarations = info.permissions.orEmpty()
        if (declarations.isNotEmpty()) {
            val marker = "$id$RECEIVER_SUFFIX"
            val installed = permissionInventory()
            // GET_PERMISSIONS includes requests even when the app or its components are disabled.
            if (installed.none { it.packageName == id })
                return "Не удалось проверить, используют ли разрешения другие приложения."
            for (permission in declarations) {
                val consumer = installed.firstOrNull { other ->
                    other.packageName != id && other.requestedPermissions.orEmpty().any { it == permission.name }
                }
                if (consumer != null)
                    return "Другое приложение (${consumer.packageName}) запрашивает доступ, объявленный этим пакетом. Изменение заблокировано."
                if (permission.packageName != id || permission.name != marker ||
                    permission.protectionLevel != PermissionInfo.PROTECTION_SIGNATURE ||
                    marker !in info.requestedPermissions.orEmpty())
                    return "Пакет объявляет собственное разрешение, назначение которого не подтверждено. Изменение заблокировано."
            }
        }
        if (info.providers.orEmpty().any { it.exported })
            return "Пакет открывает данные другим приложениям. Изменение заблокировано."
        for (service in info.services.orEmpty()) {
            if (!service.exported && service.permission?.startsWith("android.permission.BIND_") != true) continue
            val standardScheduler = service.exported && service.packageName == id && service.name == JOB_CLASS &&
                service.permission == JOB_PERMISSION &&
                service.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) == 0 &&
                isPlatformPermission(JOB_PERMISSION)
            if (!standardScheduler) return "У пакета есть служба для внешнего или системного доступа. Изменение заблокировано."
        }
        return null
    }
}
