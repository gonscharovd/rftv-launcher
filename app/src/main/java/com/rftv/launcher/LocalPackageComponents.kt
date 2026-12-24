package com.rftv.launcher

import android.content.pm.PackageInfo
import android.content.pm.PermissionInfo
import android.content.pm.ServiceInfo

/** Inspect current-user manifest metadata; absence of evidence is not safety. */
internal object LocalPackageComponents {
    enum class Kind { CLEAR, OPTIONAL_WARNING, HARD_BLOCK, UNKNOWN }
    data class Assessment(val kind: Kind, val reason: String? = null)
    private const val JOB_CLASS = "androidx.work.impl.background.systemjob.SystemJobService"
    private const val JOB_PERMISSION = "android.permission.BIND_JOB_SERVICE"
    private const val RECEIVER_SUFFIX = ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    val CLEAR = Assessment(Kind.CLEAR)
    val HARD = Assessment(Kind.HARD_BLOCK, "Системный или общий UID либо защищённая роль.")
    val UNKNOWN = Assessment(Kind.UNKNOWN)

    // Retain compatibility for read-only component fixtures.
    fun blockedReason(
        info: PackageInfo, permissionInventory: () -> List<PackageInfo>, isPlatformPermission: (String) -> Boolean
    ): String? = assess(info, permissionInventory, { true }, isPlatformPermission).let {
        if (it.kind == Kind.CLEAR) null else it.reason ?: "Зависимость не подтверждена."
    }

    @Suppress("DEPRECATION")
    fun assess(
        info: PackageInfo,
        permissionInventory: () -> List<PackageInfo>,
        isProtectedConsumer: (PackageInfo) -> Boolean,
        isPlatformPermission: (String) -> Boolean
    ): Assessment {
        val id = info.packageName
        // Android 9 service manager returns the same result for absent and hidden services.
        if (id == "com.android.printspooler")
            return Assessment(Kind.UNKNOWN, "Не удалось подтвердить, что печать и печать в PDF недоступны на этом ТВ.")
        val declarations = info.permissions.orEmpty()
        var optional = false
        if (declarations.isNotEmpty()) {
            val marker = "$id$RECEIVER_SUFFIX"
            val installed = permissionInventory()
            if (installed.none { it.packageName == id } ||
                installed.map { it.packageName }.distinct().size != installed.size)
                return Assessment(Kind.UNKNOWN, "Не удалось проверить полный список разрешений приложений.")
            for (permission in declarations) {
                val consumers = installed.filter { other ->
                    other.packageName != id && other.requestedPermissions.orEmpty().any { it == permission.name }
                }
                // The old generated receiver marker exception stays strict.
                val markerOnly = permission.packageName == id && permission.name == marker &&
                    permission.protectionLevel == PermissionInfo.PROTECTION_SIGNATURE &&
                    marker in info.requestedPermissions.orEmpty()
                if (permission.name == marker) {
                    if (consumers.isNotEmpty())
                        return Assessment(Kind.HARD_BLOCK, "Другое приложение (${consumers.first().packageName}) запрашивает доступ, объявленный этим пакетом.")
                    if (markerOnly) continue
                    return Assessment(Kind.UNKNOWN, "Собственное разрешение стандартного приёмника не подтверждено.")
                }
                // Only plain, candidate-owned signature permissions in the
                // candidate's own namespace can exclude public potential clients.
                if (permission.packageName != id || !permission.name.startsWith("$id.") ||
                    permission.protectionLevel != PermissionInfo.PROTECTION_SIGNATURE) {
                    val consumer = consumers.firstOrNull()
                    return Assessment(Kind.UNKNOWN, if (consumer != null)
                        "Другое приложение (${consumer.packageName}) запрашивает доступ, объявленный этим пакетом."
                    else "Пакет объявляет собственное разрешение, назначение которого не подтверждено.")
                }
                for (consumer in consumers) {
                    if (isProtectedConsumer(consumer))
                        return Assessment(Kind.HARD_BLOCK, "Защищённое приложение (${consumer.packageName}) запрашивает доступ этого пакета.")
                    val app = consumer.applicationInfo ?: return UNKNOWN
                    val requests = consumer.requestedPermissions ?: return UNKNOWN
                    val flags = consumer.requestedPermissionsFlags ?: return UNKNOWN
                    if (requests.size != flags.size) return UNKNOWN
                    val matching = requests.indices.filter { requests[it] == permission.name }
                    if (matching.size != 1) return UNKNOWN
                    val granted = flags[matching.single()] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
                    if (granted && app.enabled)
                        return Assessment(Kind.HARD_BLOCK, "Включённое приложение (${consumer.packageName}) имеет разрешение этого пакета.")
                    // An inactive optional consumer may become enabled later; surface
                    // that residual feature risk rather than claiming no dependence.
                }
                optional = true
            }
        }
        if (info.providers.orEmpty().any { it.exported })
            return Assessment(Kind.UNKNOWN, "Пакет открывает данные другим приложениям. Назначение зависимости не подтверждено.")
        for (service in info.services.orEmpty()) {
            if (!service.exported && service.permission?.startsWith("android.permission.BIND_") != true) continue
            val standardScheduler = service.exported && service.packageName == id && service.name == JOB_CLASS &&
                service.permission == JOB_PERMISSION &&
                service.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) == 0 &&
                isPlatformPermission(JOB_PERMISSION)
            if (!standardScheduler) return Assessment(Kind.UNKNOWN, "У пакета есть служба для внешнего или системного доступа. Назначение зависимости не подтверждено.")
        }
        return if (optional) Assessment(Kind.OPTIONAL_WARNING,
            "Проверены собственные закрытые разрешения: активных получателей с выданным доступом не найдено. Связанные функции могут перестать работать; только отдельное ручное отключение.") else CLEAR
    }
}
