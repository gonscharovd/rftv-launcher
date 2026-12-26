package com.rftv.launcher

import android.content.pm.PackageInfo
import android.content.pm.PermissionInfo
import android.content.pm.ServiceInfo

/** Inspect current-user manifest metadata; absence of evidence is not safety. */
internal object LocalPackageComponents {
    enum class Kind { CLEAR, OPTIONAL_WARNING, HARD_BLOCK, UNKNOWN }
    data class Assessment(val kind: Kind, val reason: String? = null,
                          val code: TraceCode? = null, val client: String? = null,
                          val platformPermissions: List<String> = emptyList())
    private const val JOB_CLASS = "androidx.work.impl.background.systemjob.SystemJobService"
    private const val JOB_PERMISSION = "android.permission.BIND_JOB_SERVICE"
    private const val MEASUREMENT_JOB_CLASS = "com.google.android.gms.measurement.AppMeasurementJobService"
    private const val COMPANION_PERMISSION = "android.permission.BIND_COMPANION_DEVICE_SERVICE"
    private const val COMPANION_CLASS = "com.thingclips.smart.android.common.cdmbluetooth.CdmBleCompanionService"

    // A SDK library can declare a newer Android callback on an older device.
    // These are manual-only exceptions: do not relax exact-profile checks.
    // The companion callback is not considered absent merely because its
    // declaration lacks a matching role; runtime class AND permission must
    // demonstrably be absent on pre-31 platforms (including OEM backports).
    private fun isLegacyOptionalLibraryService(service: ServiceInfo, id: String,
                                               sdk: Int, companionApiAbsent: () -> Boolean,
                                               isPlatformPermission: (String) -> Boolean): Boolean {
        if (service.packageName != id || service.flags and
            (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) != 0) return false
        return when {
            service.name == MEASUREMENT_JOB_CLASS && !service.exported &&
                service.permission == JOB_PERMISSION -> isPlatformPermission(JOB_PERMISSION)
            service.name == COMPANION_CLASS && service.exported &&
                service.permission == COMPANION_PERMISSION && sdk in 24..30 -> companionApiAbsent()
            else -> false
        }
    }
    private const val RECEIVER_SUFFIX = ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    val CLEAR = Assessment(Kind.CLEAR)
    val HARD = Assessment(Kind.HARD_BLOCK, "Системный или общий UID либо защищённая роль.")
    val UNKNOWN = Assessment(Kind.UNKNOWN)

    /** A known audit describes a specific installed contract. A mismatch is not
     * equivalent to having no audit: do not fall through to a weaker heuristic. */
    fun resolveNearbyContract(ordinary: Assessment, hasReviewedRecord: Boolean,
                              reviewed: () -> Assessment?, nearby: () -> Assessment?): Assessment {
        if (ordinary.code in setOf(TraceCode.BINDER_ROLE, TraceCode.MARKER_CONSUMER)) return ordinary
        if (hasReviewedRecord) return reviewed() ?: Assessment(Kind.UNKNOWN,
            "Проверенная ранее версия пакета или её зависимости изменились. Нужно повторное подтверждение.",
            TraceCode.REVIEW_MISMATCH)
        return if (ordinary.kind == Kind.CLEAR || ordinary.kind == Kind.OPTIONAL_WARNING) ordinary
        else nearby() ?: ordinary
    }

    /** A game-controller feature is not automatically an Android remote/input role.
     * Only a component-inert stub, with external permissions/roles checked by the
     * caller, may receive an individual manual warning from a compatible donor.
     * An actual service, UI, exported provider or custom receiver is not a stub. */
    fun isPeripheralFeature(packageName: String): Boolean =
        packageName.lowercase(java.util.Locale.ROOT).split('.').any { it in setOf("gamepad", "joystick") }

    fun assessPeripheralStub(info: PackageInfo, platformPermission: (String) -> Boolean): Assessment {
        fun blocked() = Assessment(Kind.HARD_BLOCK,
            "Не подтверждено, что это неактивная заглушка игрового контроллера. Пакет защищён.",
            TraceCode.PERIPHERAL_UNVERIFIED)
        if (!isPeripheralFeature(info.packageName) || info.sharedUserId != null ||
            !info.services.isNullOrEmpty() || !info.activities.isNullOrEmpty() ||
            !info.permissions.isNullOrEmpty() || info.providers.orEmpty().any { it.exported }) return blocked()
        if (info.receivers.orEmpty().any { receiver ->
                receiver.packageName != info.packageName ||
                receiver.name != "androidx.profileinstaller.ProfileInstallReceiver" ||
                receiver.permission != "android.permission.DUMP" || !platformPermission("android.permission.DUMP")
            }) return blocked()
        return Assessment(Kind.OPTIONAL_WARNING,
            "В текущей версии нет службы игрового контроллера или других рабочих компонентов. На похожих моделях пакет отключали. Возможности игрового контроллера могут зависеть от прошивки; только ручное отключение.",
            TraceCode.PERIPHERAL_STUB)
    }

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
        info.services.orEmpty().firstOrNull { it.permission in protectedBindingRoles }?.let {
            return Assessment(Kind.HARD_BLOCK, "Пакет объявляет защищённую системную службу.",
                TraceCode.BINDER_ROLE, platformPermissions = listOf(it.permission.substringAfterLast('.')))
        }
        // Android 9 service manager returns the same result for absent and hidden services.
        if (id == "com.android.printspooler")
            return Assessment(Kind.UNKNOWN, "Не удалось подтвердить, что печать и печать в PDF недоступны на этом ТВ.", TraceCode.PRINT_UNVERIFIED)
        val declarations = info.permissions.orEmpty()
        var optional = false
        if (declarations.isNotEmpty()) {
            val marker = "$id$RECEIVER_SUFFIX"
            val installed = permissionInventory()
            if (installed.none { it.packageName == id } ||
                installed.map { it.packageName }.distinct().size != installed.size)
                return Assessment(Kind.UNKNOWN, "Не удалось проверить полный список разрешений приложений.", TraceCode.INVENTORY_INCOMPLETE)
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
                        return Assessment(Kind.HARD_BLOCK, "Другое приложение (${consumers.first().packageName}) запрашивает доступ, объявленный этим пакетом.", TraceCode.MARKER_CONSUMER, consumers.first().packageName)
                    if (markerOnly) continue
                    return Assessment(Kind.UNKNOWN, "Собственное разрешение стандартного приёмника не подтверждено.", TraceCode.MARKER_UNKNOWN)
                }
                // Only plain, candidate-owned signature permissions in the
                // candidate's own namespace can exclude public potential clients.
                if (permission.packageName != id || !permission.name.startsWith("$id.") ||
                    permission.protectionLevel != PermissionInfo.PROTECTION_SIGNATURE) {
                    val consumer = consumers.firstOrNull()
                    return Assessment(Kind.UNKNOWN, if (consumer != null)
                        "Другое приложение (${consumer.packageName}) запрашивает доступ, объявленный этим пакетом."
                    else "Пакет объявляет собственное разрешение, назначение которого не подтверждено.", TraceCode.PERMISSION_CONTRACT, consumer?.packageName)
                }
                for (consumer in consumers) {
                    if (isProtectedConsumer(consumer))
                        return Assessment(Kind.HARD_BLOCK, "Защищённое приложение (${consumer.packageName}) запрашивает доступ этого пакета.", TraceCode.PROTECTED_CONSUMER, consumer.packageName)
                    val app = consumer.applicationInfo ?: return UNKNOWN.copy(code = TraceCode.GRANTS_UNKNOWN, client = consumer.packageName)
                    val requests = consumer.requestedPermissions ?: return UNKNOWN.copy(code = TraceCode.GRANTS_UNKNOWN, client = consumer.packageName)
                    val flags = consumer.requestedPermissionsFlags ?: return UNKNOWN.copy(code = TraceCode.GRANTS_UNKNOWN, client = consumer.packageName)
                    if (requests.size != flags.size) return UNKNOWN.copy(code = TraceCode.GRANTS_UNKNOWN, client = consumer.packageName)
                    val matching = requests.indices.filter { requests[it] == permission.name }
                    if (matching.size != 1) return UNKNOWN.copy(code = TraceCode.GRANTS_UNKNOWN, client = consumer.packageName)
                    val granted = flags[matching.single()] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
                    if (granted && app.enabled)
                        return Assessment(Kind.HARD_BLOCK, "Включённое приложение (${consumer.packageName}) имеет разрешение этого пакета.", TraceCode.ACTIVE_GRANT, consumer.packageName)
                    // An inactive optional consumer may become enabled later; surface
                    // that residual feature risk rather than claiming no dependence.
                }
                optional = true
            }
        }
        if (info.providers.orEmpty().any { it.exported })
            return Assessment(Kind.UNKNOWN, "Пакет открывает данные другим приложениям. Назначение зависимости не подтверждено.", TraceCode.EXPORTED_PROVIDER)
        for (service in info.services.orEmpty()) {
            if (!service.exported && service.permission?.startsWith("android.permission.BIND_") != true) continue
            val standardScheduler = service.exported && service.packageName == id && service.name == JOB_CLASS &&
                service.permission == JOB_PERMISSION &&
                service.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) == 0 &&
                isPlatformPermission(JOB_PERMISSION)
            if (!standardScheduler) return Assessment(Kind.UNKNOWN, "У пакета есть служба для внешнего или системного доступа. Назначение зависимости не подтверждено.", TraceCode.EXTERNAL_SERVICE)
        }
        return if (optional) Assessment(Kind.OPTIONAL_WARNING,
            "Проверены собственные закрытые разрешения: активных получателей с выданным доступом не найдено. Связанные функции могут перестать работать; только отдельное ручное отключение.", TraceCode.OPTIONAL_CONTRACT) else CLEAR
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
        val flags = info.requestedPermissionsFlags ?: if (requests.isEmpty()) intArrayOf() else return UNKNOWN.copy(code = TraceCode.CAPABILITIES_UNKNOWN)
        if (requests.size != flags.size) return UNKNOWN.copy(code = TraceCode.CAPABILITIES_UNKNOWN)
        val roleRelatedCapabilities = setOf("INSTALL_PACKAGES", "DELETE_PACKAGES", "WRITE_SECURE_SETTINGS")
        val usedRoleCapabilities = requests.indices.filter { index ->
            requests[index].startsWith("android.permission.") && requests[index].substringAfterLast('.') in roleRelatedCapabilities &&
                flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }.map { requests[it].substringAfterLast('.') }
        if (usedRoleCapabilities.isNotEmpty() && !essentialRolesKnown) return Assessment(Kind.UNKNOWN, "Не подтверждено, что системные возможности пакета необязательны.", TraceCode.CAPABILITIES_UNKNOWN)
        val coreCapabilities = setOf(
            "MANAGE_USERS", "INTERACT_ACROSS_USERS", "INTERACT_ACROSS_USERS_FULL",
            "MODIFY_PHONE_STATE", "MANAGE_DEVICE_ADMINS", "MANAGE_FINGERPRINT",
            "NETWORK_SETTINGS", "NETWORK_STACK", "MANAGE_NETWORK_POLICY", "CHANGE_COMPONENT_ENABLED_STATE",
            "REBOOT", "SHUTDOWN", "MASTER_CLEAR", "MANAGE_APP_OPS_MODES", "MANAGE_APP_OPS_RESTRICTIONS",
            "SET_KEYBOARD_LAYOUT", "INJECT_EVENTS", "MANAGE_INPUT_DEVICES", "TV_INPUT_HARDWARE",
            "DVB_DEVICE", "HDMI_CEC", "CONNECTIVITY_INTERNAL")
        val core = requests.indices.firstOrNull { index ->
            val name = requests[index]
            name.startsWith("android.permission.") && name.substringAfterLast('.') in coreCapabilities &&
                flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }
        if (core != null) return Assessment(Kind.HARD_BLOCK,
            "Пакет имеет критическое низкоуровневое системное разрешение.", TraceCode.CORE_GRANT,
            platformPermissions = listOf(requests[core].substringAfterLast('.')))
        return if (usedRoleCapabilities.isEmpty()) CLEAR else Assessment(Kind.OPTIONAL_WARNING,
            "Приложение имеет системные возможности: ${usedRoleCapabilities.joinToString()}, но не найдено в соответствующей обязательной роли.", TraceCode.ROLE_CAPABILITY,
            platformPermissions = usedRoleCapabilities)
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
        isEssentialConsumer: (PackageInfo) -> Boolean = { false },
        trace: TraceRecorder? = null,
        sdk: Int = 0,
        companionApiAbsent: () -> Boolean = { false }
    ): Assessment? {
        fun unknown(code: TraceCode, client: String? = null): Assessment? {
            trace?.note(code, client)
            return null
        }
        val id = info.packageName
        if (id == "com.android.printspooler") return unknown(TraceCode.PRINT_UNVERIFIED)
        val installed = permissionInventory()
        if (installed.none { it.packageName == id } ||
            installed.map { it.packageName }.distinct().size != installed.size ||
            installed.any { it.applicationInfo == null }) return unknown(TraceCode.INVENTORY_INCOMPLETE)
        val requests = info.requestedPermissions.orEmpty()
        val flags = info.requestedPermissionsFlags ?: if (requests.isEmpty()) intArrayOf() else return unknown(TraceCode.GRANTS_UNKNOWN)
        if (requests.size != flags.size) return unknown(TraceCode.GRANTS_UNKNOWN)
        val capabilityCheck = assessNearbyCapabilities(info, essentialRolesKnown)
        if (capabilityCheck.kind == Kind.UNKNOWN || capabilityCheck.kind == Kind.HARD_BLOCK) {
            trace?.noteAssessment(capabilityCheck)
            return null
        }
        val ownDeclarations = info.permissions.orEmpty().associateBy { it.name }
        if (ownDeclarations.size != info.permissions.orEmpty().size) return unknown(TraceCode.PERMISSION_CONTRACT)
        val candidate = installed.single { it.packageName == id }
        val app = info.applicationInfo ?: return unknown(TraceCode.METADATA_MISMATCH)
        if (candidate.applicationInfo?.uid != app.uid || candidate.applicationInfo?.enabled != app.enabled ||
            !candidate.requestedPermissions.orEmpty().contentEquals(requests) ||
            !(candidate.requestedPermissionsFlags ?: intArrayOf()).contentEquals(flags)) return unknown(TraceCode.METADATA_MISMATCH)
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
                    PermissionInfo.PROTECTION_DANGEROUS, PermissionInfo.PROTECTION_SIGNATURE)) return unknown(TraceCode.PERMISSION_CONTRACT)
            val consumers = installed.filter { it.packageName != id && permission.name in it.requestedPermissions.orEmpty() }
            if (permission.name == "$id$RECEIVER_SUFFIX" && (consumers.isNotEmpty() ||
                permission.protectionLevel != PermissionInfo.PROTECTION_SIGNATURE || permission.name !in requests)) return unknown(TraceCode.MARKER_UNKNOWN)
            for (consumer in consumers) {
                val names = consumer.requestedPermissions ?: return unknown(TraceCode.GRANTS_UNKNOWN, consumer.packageName)
                val grants = consumer.requestedPermissionsFlags ?: return unknown(TraceCode.GRANTS_UNKNOWN, consumer.packageName)
                if (names.size != grants.size || names.count { it == permission.name } != 1) return unknown(TraceCode.GRANTS_UNKNOWN, consumer.packageName)
                if (isEssentialConsumer(consumer) &&
                    grants[names.indexOf(permission.name)] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0) return unknown(TraceCode.ESSENTIAL_CONSUMER, consumer.packageName)
                if (isProtectedConsumer(consumer)) {
                    if (!corroboratedFeatureLinks || !essentialRolesKnown) return unknown(TraceCode.CORROBORATION_REQUIRED, consumer.packageName)
                    val client = consumer.applicationInfo ?: return unknown(TraceCode.CONSUMER_UID_UNKNOWN, consumer.packageName)
                    // A permission is granted to the UID; verify all visible members against the
                    // package manager, rather than guessing which shared/system process uses it.
                    val knownOwners = installed.filter { it.applicationInfo?.uid == client.uid }
                        .mapTo(mutableSetOf()) { it.packageName }
                    val actualOwners = uidOwners(client.uid)?.toSet() ?: return unknown(TraceCode.CONSUMER_UID_UNKNOWN, consumer.packageName)
                    if (knownOwners.isEmpty() || knownOwners != actualOwners ||
                        consumer.packageName !in actualOwners) return unknown(TraceCode.CONSUMER_UID_UNKNOWN, consumer.packageName)
                    trace?.note(TraceCode.PROTECTED_CONSUMER, consumer.packageName)
                    protectedLinks += consumer.packageName
                }
                if (grants[names.indexOf(permission.name)] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0)
                    linked += consumer.packageName.also { trace?.note(TraceCode.ACTIVE_GRANT, it) }
            }
        }
        fun ordinaryPermission(name: String?): Boolean =
            name.isNullOrBlank() || name in ownDeclarations
        for (provider in info.providers.orEmpty().filter { it.exported }) {
            if (provider.packageName != id || provider.name.isNullOrBlank() || provider.authority.isNullOrBlank() ||
                !ordinaryPermission(provider.readPermission) || !ordinaryPermission(provider.writePermission) ||
                !provider.pathPermissions.isNullOrEmpty()) return unknown(TraceCode.EXPORTED_PROVIDER)
        }
        var companionLibrary = false
        for (service in info.services.orEmpty()) {
            if (!service.exported && service.permission?.startsWith("android.permission.BIND_") != true) continue
            if (service.exported && service.packageName == id && service.name == JOB_CLASS &&
                service.permission == JOB_PERMISSION &&
                service.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) == 0 &&
                isPlatformPermission(JOB_PERMISSION)) continue
            if (essentialRolesKnown && isLegacyOptionalLibraryService(service, id, sdk,
                    companionApiAbsent, isPlatformPermission)) {
                if (service.name == COMPANION_CLASS) companionLibrary = true
                continue
            }
            if (service.packageName != id || service.name.isNullOrBlank() ||
                !ordinaryPermission(service.permission) ||
                service.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) != 0) return unknown(TraceCode.EXTERNAL_SERVICE)
        }
        return Assessment(Kind.OPTIONAL_WARNING,
            "На близких моделях пакет отключали. У этого ТВ есть обычные внешние функции; их работа не гарантирована." +
            (if (linked.isNotEmpty()) " Связанные приложения: ${linked.sorted().joinToString()}." else "") +
            (if (protectedLinks.isNotEmpty()) " Связь с защищёнными приложениями: ${protectedLinks.sorted().joinToString()}. Возможны сбои связанных функций." else "") +
            (if (companionLibrary) " При отключении могут перестать работать подключение аксессуаров и связанные функции умного дома." else "") +
            (capabilityCheck.reason?.let { " $it" } ?: "") +
            " Только отдельное ручное отключение с возможностью восстановления.", TraceCode.NEARBY_WARNING)
    }
}
