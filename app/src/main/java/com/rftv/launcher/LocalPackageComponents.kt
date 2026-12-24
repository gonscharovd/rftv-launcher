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
        // A declared essential platform binder itself proves a protected role,
        // even if another query could not discover the service on this firmware.
        // Ordinary exported vendor services and JOB_SERVICE are assessed below.
        val protectedBindingRoles = setOf("android.permission.BIND_TV_INPUT",
            "android.permission.BIND_INPUT_METHOD", "android.permission.BIND_ACCESSIBILITY_SERVICE",
            "android.permission.BIND_VPN_SERVICE", "android.permission.BIND_DEVICE_ADMIN")
        if (info.services.orEmpty().any { it.permission in protectedBindingRoles ||
                it.packageName != id })
            return Assessment(Kind.HARD_BLOCK, "Пакет объявляет защищённую системную службу.")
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

    /**
     * A nearby owner's positive primary list can support a provisional manual warning,
     * not the stricter CLEAR required for exact-profile auto operations.
     * Ordinary vendor contracts are not proof that an essential system service relies on them.
     */
    @Suppress("DEPRECATION")
    fun assessNearbyCapabilities(info: PackageInfo,
                                 essentialRolesKnown: Boolean): Assessment {
        val requests = info.requestedPermissions.orEmpty()
        val flags = info.requestedPermissionsFlags ?: if (requests.isEmpty()) intArrayOf() else return UNKNOWN
        if (requests.size != flags.size) return UNKNOWN
        val roleRelatedCapabilities = setOf("INSTALL_PACKAGES", "DELETE_PACKAGES", "WRITE_SECURE_SETTINGS")
        val usedRoleCapabilities = requests.indices.filter { index ->
            requests[index].startsWith("android.permission.") && requests[index].substringAfterLast('.') in roleRelatedCapabilities &&
                flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }.map { requests[it].substringAfterLast('.') }
        if (usedRoleCapabilities.isNotEmpty() && !essentialRolesKnown) return Assessment(Kind.UNKNOWN, "Не подтверждено, что системные возможности пакета необязательны.")
        val coreCapabilities = setOf(
            "MANAGE_USERS", "INTERACT_ACROSS_USERS", "INTERACT_ACROSS_USERS_FULL",
            "MODIFY_PHONE_STATE", "MANAGE_DEVICE_ADMINS", "MANAGE_FINGERPRINT",
            "NETWORK_SETTINGS", "NETWORK_STACK", "MANAGE_NETWORK_POLICY", "CHANGE_COMPONENT_ENABLED_STATE",
            "REBOOT", "SHUTDOWN", "MASTER_CLEAR", "MANAGE_APP_OPS_MODES", "MANAGE_APP_OPS_RESTRICTIONS",
            "SET_KEYBOARD_LAYOUT", "INJECT_EVENTS", "MANAGE_INPUT_DEVICES", "TV_INPUT_HARDWARE",
            "DVB_DEVICE", "HDMI_CEC", "CONNECTIVITY_INTERNAL")
        if (requests.indices.any { index ->
            val name = requests[index]
            name.startsWith("android.permission.") && name.substringAfterLast('.') in coreCapabilities &&
                flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }) return Assessment(Kind.HARD_BLOCK, "Пакет имеет критическое низкоуровневое системное разрешение.")
        return if (usedRoleCapabilities.isEmpty()) CLEAR else Assessment(Kind.OPTIONAL_WARNING,
            "Приложение имеет системные возможности: ${usedRoleCapabilities.joinToString()}, но не найдено в соответствующей обязательной роли.")
    }

    fun assessNearby(
        info: PackageInfo,
        permissionInventory: () -> List<PackageInfo>,
        isProtectedConsumer: (PackageInfo) -> Boolean,
        isPlatformPermission: (String) -> Boolean,
        corroboratedFeatureLinks: Boolean = false,
        essentialRolesKnown: Boolean = false,
        uidOwners: (Int) -> Array<String>? = { null },
        declaredPermissionOwner: (String) -> String? = { null },
        isEssentialConsumer: (PackageInfo) -> Boolean = { false }
    ): Assessment? {
        val id = info.packageName
        if (id == "com.android.printspooler") return null
        val installed = permissionInventory()
        if (installed.none { it.packageName == id } ||
            installed.map { it.packageName }.distinct().size != installed.size ||
            installed.any { it.applicationInfo == null }) return null
        val requests = info.requestedPermissions.orEmpty()
        val flags = info.requestedPermissionsFlags ?: if (requests.isEmpty()) intArrayOf() else return null
        if (requests.size != flags.size) return null
        val capabilityCheck = assessNearbyCapabilities(info, essentialRolesKnown)
        if (capabilityCheck.kind == Kind.UNKNOWN || capabilityCheck.kind == Kind.HARD_BLOCK) return null
        val ownDeclarations = info.permissions.orEmpty().associateBy { it.name }
        if (ownDeclarations.size != info.permissions.orEmpty().size) return null
        val candidate = installed.single { it.packageName == id }
        val app = info.applicationInfo ?: return null
        if (candidate.applicationInfo?.uid != app.uid || candidate.applicationInfo?.enabled != app.enabled ||
            !candidate.requestedPermissions.orEmpty().contentEquals(requests) ||
            !(candidate.requestedPermissionsFlags ?: intArrayOf()).contentEquals(flags)) return null
        val linked = linkedSetOf<String>()
        val protectedLinks = linkedSetOf<String>()
        for (permission in info.permissions.orEmpty()) {
            val vendorRoot = id.split('.').take(2).joinToString(".")
            val sharedVendorPermission = corroboratedFeatureLinks && essentialRolesKnown &&
                vendorRoot !in setOf("com.android", "com.google", "android.ext", "com.mediatek", "com.qualcomm") &&
                permission.name.startsWith("$vendorRoot.permission.") &&
                declaredPermissionOwner(permission.name) == id
            if (permission.packageName != id || (!permission.name.startsWith("$id.") && !sharedVendorPermission) ||
                permission.protectionLevel !in setOf(PermissionInfo.PROTECTION_NORMAL,
                    PermissionInfo.PROTECTION_DANGEROUS, PermissionInfo.PROTECTION_SIGNATURE)) return null
            val consumers = installed.filter { it.packageName != id && permission.name in it.requestedPermissions.orEmpty() }
            if (permission.name == "$id$RECEIVER_SUFFIX" && (consumers.isNotEmpty() ||
                permission.protectionLevel != PermissionInfo.PROTECTION_SIGNATURE || permission.name !in requests)) return null
            for (consumer in consumers) {
                val names = consumer.requestedPermissions ?: return null
                val grants = consumer.requestedPermissionsFlags ?: return null
                if (names.size != grants.size || names.count { it == permission.name } != 1) return null
                if (isEssentialConsumer(consumer) &&
                    grants[names.indexOf(permission.name)] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0) return null
                if (isProtectedConsumer(consumer)) {
                    if (!corroboratedFeatureLinks || !essentialRolesKnown) return null
                    val client = consumer.applicationInfo ?: return null
                    // A permission is granted to the UID; verify all visible members against the
                    // package manager, rather than guessing which shared/system process uses it.
                    val knownOwners = installed.filter { it.applicationInfo?.uid == client.uid }
                        .mapTo(mutableSetOf()) { it.packageName }
                    val actualOwners = uidOwners(client.uid)?.toSet() ?: return null
                    if (knownOwners.isEmpty() || knownOwners != actualOwners ||
                        consumer.packageName !in actualOwners) return null
                    protectedLinks += consumer.packageName
                }
                if (grants[names.indexOf(permission.name)] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0)
                    linked += consumer.packageName
            }
        }
        fun ordinaryPermission(name: String?): Boolean =
            name.isNullOrBlank() || name in ownDeclarations
        for (provider in info.providers.orEmpty().filter { it.exported }) {
            if (provider.packageName != id || provider.name.isNullOrBlank() || provider.authority.isNullOrBlank() ||
                !ordinaryPermission(provider.readPermission) || !ordinaryPermission(provider.writePermission) ||
                !provider.pathPermissions.isNullOrEmpty()) return null
        }
        for (service in info.services.orEmpty()) {
            if (!service.exported && service.permission?.startsWith("android.permission.BIND_") != true) continue
            if (service.exported && service.packageName == id && service.name == JOB_CLASS &&
                service.permission == JOB_PERMISSION &&
                service.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) == 0 &&
                isPlatformPermission(JOB_PERMISSION)) continue
            if (service.packageName != id || service.name.isNullOrBlank() ||
                !ordinaryPermission(service.permission) ||
                service.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) != 0) return null
        }
        return Assessment(Kind.OPTIONAL_WARNING,
            "На близких моделях пакет отключали. У этого ТВ есть обычные внешние функции; их работа не гарантирована." +
            (if (linked.isNotEmpty()) " Связанные приложения: ${linked.sorted().joinToString()}." else "") +
            (if (protectedLinks.isNotEmpty()) " Связь с защищёнными приложениями: ${protectedLinks.sorted().joinToString()}. Возможны сбои связанных функций." else "") +
            (capabilityCheck.reason?.let { " $it" } ?: "") +
            " Только отдельное ручное отключение с возможностью восстановления.")
    }
}
