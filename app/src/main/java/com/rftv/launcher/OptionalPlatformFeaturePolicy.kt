package com.rftv.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.content.pm.ServiceInfo
import android.provider.Settings

/** Reviewed, feature-specific contracts; a frequent package name is never enough.
 * The initial contract is the stock Android 9/11 print spooler. No automatic grant. */
internal object OptionalPlatformFeaturePolicy {
    const val PRINT = "com.android.printspooler"
    private const val BIND = "android.permission.BIND_PRINT_SPOOLER_SERVICE"
    private val declarations = setOf("$PRINT.permission.ACCESS_ALL_PRINT_JOBS",
        "android.permission.START_PRINT_SERVICE_CONFIG_ACTIVITY")
    private val requests = declarations + setOf("android.permission.WAKE_LOCK",
        "android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.READ_PRINT_SERVICES", "android.permission.READ_PRINT_SERVICE_RECOMMENDATIONS")

    fun supports(id: String, sdk: Int) = id == PRINT && sdk in setOf(28, 30)

    /** Source profiles are already revisioned and independently assessed by the loader. */
    fun independentReports(id: String, profiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
                           sdk: Int): List<CleanYourTvReferenceDatabase.ProfileReference> {
        if (!supports(id, sdk)) return emptyList()
        val sameSdk = profiles.filter { ExactCatalogueProfilePolicy.androidMatches(it.android, sdk) }
        // Negative records must not be outvoted by numerous positive records.
        if (sameSdk.any { id in it.keepPackages || it.packages.any { p -> p.packageName == id &&
                    p.observedRisk in setOf("Критический", "Высокий") } }) return emptyList()
        val eligible = sameSdk.filter { p ->
            id in p.primaryPackages && id in p.rebootCheckedPackages && id !in p.conditionalBatchPackages &&
                !p.provisional && p.manufacturer?.isNotBlank() == true &&
                p.primaryFirmwareIdentity?.fingerprint?.isNotBlank() == true
        }.distinctBy { it.primaryFirmwareIdentity!!.fingerprint }
            .distinctBy { it.primaryPackages }
            .distinctBy { it.manufacturer!!.trim().lowercase(java.util.Locale.ROOT) }
        return eligible.takeIf { it.size >= 2 }.orEmpty()
    }

    data class FeatureFacts(val featureAbsent: Boolean, val advertisedAbsent: Boolean,
                            val noPrintServices: Boolean, val noEnabledPrintServices: Boolean)

    // Android's public PrintManager may be non-null even with a null binder.
    // Never use that or one hidden/absent service-manager response as proof.
    // AOSP Android 9/11 SystemServer starts printing only if FEATURE_PRINTING is advertised.
    fun readFacts(context: Context): FeatureFacts? = runCatching {
        val pm = context.packageManager
        val feature = PackageManager.FEATURE_PRINTING
        FeatureFacts(!pm.hasSystemFeature(feature), pm.systemAvailableFeatures?.none { it.name == feature } == true,
            pm.queryIntentServices(Intent("android.printservice.PrintService"),
                PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_DIRECT_BOOT_AWARE or
                    PackageManager.MATCH_DIRECT_BOOT_UNAWARE).isEmpty(),
            Settings.Secure.getString(context.contentResolver, "enabled_print_services").isNullOrEmpty())
    }.getOrNull()

    fun assessPrint(info: PackageInfo, sdk: Int, facts: FeatureFacts?,
                    inventory: () -> List<PackageInfo>, verifiedBinderPermission: () -> Boolean): LocalPackageComponents.Assessment {
        fun unknown() = LocalPackageComponents.Assessment(LocalPackageComponents.Kind.UNKNOWN,
            "Не удалось подтвердить, что печать и печать в PDF недоступны на этом ТВ.", TraceCode.PRINT_UNVERIFIED)
        if (facts == null) return unknown()
        if (!facts.featureAbsent || !facts.advertisedAbsent || !facts.noPrintServices || !facts.noEnabledPrintServices)
            return LocalPackageComponents.Assessment(LocalPackageComponents.Kind.HARD_BLOCK,
                "На этом ТВ обнаружена поддержка или настроенная служба печати.", TraceCode.PRINT_UNVERIFIED)
        val app = info.applicationInfo ?: return unknown()
        @Suppress("DEPRECATION")
        if (!supports(info.packageName, sdk) || info.versionCode != sdk || app.uid < 10000 ||
            app.flags and ApplicationInfo.FLAG_SYSTEM == 0 ||
            app.flags and (ApplicationInfo.FLAG_PERSISTENT or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 ||
            app.sourceDir != "/system/app/PrintSpooler/PrintSpooler.apk" || info.sharedUserId != null) return unknown()
        val expectedRequests = if (sdk == 30) requests + "android.permission.QUERY_ALL_PACKAGES" else requests
        val rawRequests = info.requestedPermissions ?: return unknown()
        if (rawRequests.size != expectedRequests.size || rawRequests.toSet() != expectedRequests ||
            info.requestedPermissionsFlags?.size != rawRequests.size) return unknown()
        val declared = info.permissions ?: return unknown()
        @Suppress("DEPRECATION")
        if (declared.size != declarations.size || declared.map { it.name }.toSet() != declarations || declared.any {
                it.packageName != PRINT || it.protectionLevel != PermissionInfo.PROTECTION_SIGNATURE }) return unknown()
        if (!verifiedBinderPermission() || !info.providers.isNullOrEmpty()) return unknown()
        val services = info.services ?: return unknown()
        val spooler = services.singleOrNull { it.name == "$PRINT.model.PrintSpoolerService" } ?: return unknown()
        val renderer = services.singleOrNull { it.name == "$PRINT.renderer.PdfManipulationService" } ?: return unknown()
        if (services.size != 2 || services.any { it.packageName != PRINT } || !spooler.exported || spooler.permission != BIND ||
            spooler.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE) != 0 ||
            renderer.exported || renderer.permission != null || renderer.flags and ServiceInfo.FLAG_ISOLATED_PROCESS == 0 ||
            renderer.flags and ServiceInfo.FLAG_EXTERNAL_SERVICE != 0) return unknown()
        val activities = info.activities ?: return unknown()
        if (activities.size != 3 || activities.map { it.name }.toSet() != setOf("$PRINT.ui.PrintActivity",
                "$PRINT.ui.SelectPrinterActivity", "$PRINT.ui.AddPrinterActivity") || activities.any {
                it.packageName != PRINT || if (it.name == "$PRINT.ui.PrintActivity") !it.exported || it.permission != BIND
                else it.exported || it.permission != null }) return unknown()
        val receiver = info.receivers?.singleOrNull() ?: return unknown()
        if (receiver.packageName != PRINT || receiver.name != "$PRINT.model.NotificationController\$NotificationBroadcastReceiver" ||
            receiver.exported || receiver.permission != null) return unknown()
        val installed = inventory()
        if (installed.map { it.packageName }.distinct().size != installed.size || installed.any { it.applicationInfo == null }) return unknown()
        val candidate = installed.singleOrNull { it.packageName == PRINT } ?: return unknown()
        if (candidate.applicationInfo?.uid != app.uid || candidate.applicationInfo?.enabled != app.enabled ||
            !candidate.requestedPermissions.orEmpty().contentEquals(rawRequests)) return unknown()
        // Even a disabled foreign consumer can be enabled later; do not make
        // this exception while another package requests the feature contract.
        val consumer = installed.firstOrNull { it.packageName != PRINT &&
            it.requestedPermissions.orEmpty().any { permission -> permission in declarations || permission == BIND } }
        if (consumer != null) return LocalPackageComponents.Assessment(LocalPackageComponents.Kind.HARD_BLOCK,
            "Другое приложение запрашивает доступ службы печати.", TraceCode.PROTECTED_CONSUMER, consumer.packageName)
        return LocalPackageComponents.Assessment(LocalPackageComponents.Kind.OPTIONAL_WARNING,
            "На этом ТВ не заявлена функция печати, служб и настроенных принтеров не найдено. На других ТВ с той же версией Android отключение проверили после перезагрузки. Если понадобится печать или PDF, включите пакет обратно. Только ручное отключение.",
            TraceCode.OPTIONAL_PLATFORM_FEATURE)
    }
}
