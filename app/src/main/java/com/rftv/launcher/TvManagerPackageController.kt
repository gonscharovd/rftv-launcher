package com.rftv.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest


/**
 * Handles the ambiguous Binder case where the remote operation may have applied before
 * the caller received an exception. The original state is always re-read before deciding.
 */
internal object TvManagerBinderFailureRollback {
    data class Outcome(
        val observedState: Int,
        val rollbackAttempted: Boolean,
        val restored: Boolean
    )

    fun execute(
        originalEnabledSetting: Int,
        readCurrentState: () -> Int,
        restore: () -> Boolean,
        recordFailure: () -> Unit,
        recordRollback: (Int, Boolean) -> Unit,
        recordRestored: () -> Unit
    ): Outcome {
        val observed = readCurrentState()
        if (observed == originalEnabledSetting) {
            recordFailure()
            return Outcome(observed, rollbackAttempted = false, restored = false)
        }
        val restored = restore()
        recordRollback(observed, restored)
        if (restored) recordRestored()
        return Outcome(observed, rollbackAttempted = true, restored = restored)
    }
}

/** Scope to a single read-only scan, including a failed PackageManager query. */
internal fun displayPermissionInventory(read: () -> List<PackageInfo>): () -> List<PackageInfo> {
    val inventory by lazy(LazyThreadSafetyMode.NONE) { runCatching(read) }
    return { inventory.getOrThrow() }
}

/**
 * Executes one package-state transition at a time.
 *
 * The caller must show the preview and obtain confirmation before calling disable().
 * Every mutation is preceded by a synchronous snapshot commit and followed by a
 * PackageManager read-back. A failed verification triggers an immediate rollback.
 */
internal class TvManagerPackageController(
    context: Context,
    private val serviceProvider: () -> ITvManagerShellService?,
    private val serviceUidProvider: () -> Int,
    private val serviceAccessModeProvider: () -> PackageOperationPolicy.AccessMode
) {
    data class Preview(
        val packageName: String,
        val label: String,
        val enabledSetting: Int,
        val isSystemApp: Boolean,
        val isSuspended: Boolean,
        val isProtected: Boolean,
        val trafficLight: PackageTrafficLightPolicy.Status,
        val referenceModels: List<String>,
        val evidence: ManualPackageEvidence.Assessment,
        val profileMatched: Boolean,
        val verifiedOptional: Boolean,
        val profileNote: String?,
        val profileRisk: String?,
        val confidence: PackageOperationPolicy.Confidence,
        val dependenciesVerified: Boolean,
        val decision: PackageOperationPolicy.Decision,
        val canEnablePreExisting: Boolean,
        val colorReason: String,
        val rawPrimaryMatch: Boolean,
        val canRestoreOwned: Boolean,
        val localTrafficLight: PackageTrafficLightPolicy.Status,
        val trace: DecisionTrace,
        val requiresIndividualWarning: Boolean = false
    )

    data class OperationResult(
        val success: Boolean,
        val message: String,
        val snapshot: TvManagerOperationStore.Snapshot? = null
    )

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val store = TvManagerOperationStore(appContext)
    private val matchingProfiles by lazy {
        TvManagerProfiles.matchingProfiles()
    }
    @Volatile internal var catalogueRevision: String? = null
        private set
    private val referenceProfiles by lazy {
        CleanYourTvReferenceDatabase.load(appContext) { catalogueRevision = it }
    }
    // Build indexes once; manual inventory preview runs for every installed package.
    private val referenceProfilesByPackage by lazy {
        TvManagerReferenceIndex.profilesByPackage(referenceProfiles)
    }
    private val device by lazy {
        ManualPackageEvidence.Device(Build.MANUFACTURER, Build.MODEL, Build.BOARD,
            listOf(Build.DISPLAY, Build.FINGERPRINT, Build.VERSION.INCREMENTAL,
                Build.ID + "." + Build.VERSION.INCREMENTAL, Build.ID + "/" + Build.VERSION.INCREMENTAL),
            deviceCode = Build.DEVICE, sdk = Build.VERSION.SDK_INT, buildId = Build.ID, incremental = Build.VERSION.INCREMENTAL, brand = Build.BRAND,
            fingerprint = Build.FINGERPRINT, product = Build.PRODUCT)
    }
    private val profileEntries by lazy {
        val builtIn = matchingProfiles.flatMap { it.packages }.associateBy { it.packageId }
        catalogueEntries(device) + builtIn
    }

    internal fun catalogueEntries(unit: ManualPackageEvidence.Device): Map<String, TvManagerProfiles.PackageEntry> {
        val exact = ExactCatalogueProfilePolicy.trustedPackages(referenceProfiles, unit)
        return exact.associateWith { id ->
            val entry = referenceProfilesByPackage[id].orEmpty()
                .flatMap { it.packages }.firstOrNull { it.packageName == id }
            TvManagerProfiles.PackageEntry(id, entry?.label ?: id, entry?.group.orEmpty(),
                "Подтверждённый список именно этой модели и прошивки; проверяется локально.",
                verifiedOptional = true, confidenceHigh = true, dependenciesVerified = true)
        }
    }
    fun hasExactCleanupProfile(): Boolean = profileEntries.values.any {
        it.verifiedOptional && it.confidenceHigh && it.dependenciesVerified
    }

    private fun installedIds(): Set<String> = runCatching {
        packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
            .mapTo(mutableSetOf()) { it.packageName }
    }.getOrDefault(emptySet())

    internal data class ProtectionSnapshot(
        val dynamicProtectedPackages: Set<String>,
        val dynamicRolesKnown: Boolean,
        val tvInputServicePackages: Set<String>?,
        val roleEvidence: Map<String, Set<TraceCode>> = emptyMap()
    )

    private val protectionSnapshotLock = Any()
    @Volatile
    private var cachedProtectionSnapshot: ProtectionSnapshot? = null

    private fun protectionSnapshot(): ProtectionSnapshot {
        cachedProtectionSnapshot?.let { return it }
        return synchronized(protectionSnapshotLock) {
            cachedProtectionSnapshot ?: queryProtectionSnapshot().also {
                cachedProtectionSnapshot = it
            }
        }
    }

    /** Refresh once per inventory scan instead of repeating PackageManager queries per package. */
    fun refreshProtectionSnapshot() {
        synchronized(protectionSnapshotLock) {
            cachedProtectionSnapshot = queryProtectionSnapshot()
        }
    }

    @Volatile internal var beforeProtectionSnapshotReadForTest: (() -> Unit)? = null

    private fun queryProtectionSnapshot(): ProtectionSnapshot {
        beforeProtectionSnapshotReadForTest?.invoke()
        val known = mutableSetOf<String>()
        val evidence = mutableMapOf<String, MutableSet<TraceCode>>()
        fun remember(code: TraceCode, ids: List<String>) {
            known.addAll(ids)
            ids.forEach { evidence.getOrPut(it) { linkedSetOf() }.add(code) }
        }
        val homeKnown = runCatching {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME)
            val packages = packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }
            remember(TraceCode.HOME, packages)
            packages.isNotEmpty()
        }.getOrDefault(false)
        val settingsKnown = runCatching {
            val name = packageManager.resolveActivity(
                android.content.Intent(android.provider.Settings.ACTION_SETTINGS),
                PackageManager.MATCH_DEFAULT_ONLY
            )?.activityInfo?.packageName
            if (name != null) remember(TraceCode.SETTINGS, listOf(name))
            // Some Android TV OEMs have no ACTION_SETTINGS default resolver.
            // Their installed platform Settings package is still a known protected role.
            val vendorSettings = listOf("com.android.tv.settings", "com.android.settings").filter { id ->
                runCatching { packageManager.getApplicationInfo(id, PackageManager.MATCH_DISABLED_COMPONENTS) }.isSuccess
            }
            remember(TraceCode.SETTINGS, vendorSettings)
            name != null || vendorSettings.isNotEmpty()
        }.getOrDefault(false)
        val secureKnown = listOf(
            android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
            android.provider.Settings.Secure.ENABLED_INPUT_METHODS,
            "screensaver_components"
        ).map { key ->
            runCatching {
                android.provider.Settings.Secure.getString(appContext.contentResolver, key)
                    ?.split(':')
                    ?.mapNotNull { android.content.ComponentName.unflattenFromString(it)?.packageName }
                    ?.let { remember(if (key == "screensaver_components") TraceCode.SCREENSAVER else TraceCode.IME, it) }
            }.isSuccess
        }.all { it }
        val tvInputs = runCatching {
            packageManager.queryIntentServices(android.content.Intent("android.media.tv.TvInputService"),
                PackageManager.MATCH_DISABLED_COMPONENTS)
                .mapNotNull { it.serviceInfo?.packageName }.toSet()
        }.getOrNull()
        // A broad capability does not establish the actual system role. Query
        // concrete installer/verifier/account/network-service roles before
        // allowing a nearby-profile warning to treat such capabilities as optional.
        val viewersKnown = runCatching {
            remember(TraceCode.TV_VIEWER, TvInputInventory.protectedViewerPackages(appContext).toList())
        }.isSuccess
        val additionalRolesKnown = runCatching {
            val installer = android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(android.net.Uri.parse("content://rftv.role-check/package.apk"),
                    "application/vnd.android.package-archive")
            val install = android.content.Intent(android.content.Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(android.net.Uri.parse("content://rftv.role-check/package.apk"),
                    "application/vnd.android.package-archive")
            for (intent in listOf(installer, install)) {
                remember(TraceCode.INSTALLER, packageManager.queryIntentActivities(intent, PackageManager.MATCH_DISABLED_COMPONENTS)
                    .mapNotNull { it.activityInfo?.packageName })
            }
            remember(TraceCode.VERIFIER, packageManager.queryBroadcastReceivers(
                android.content.Intent("android.intent.action.PACKAGE_NEEDS_VERIFICATION"),
                PackageManager.MATCH_DISABLED_COMPONENTS).mapNotNull { it.activityInfo?.packageName })
            val authenticators = runCatching {
                android.accounts.AccountManager.get(appContext).authenticatorTypes.map { it.packageName }
            }
            authenticators.getOrNull()?.let { remember(TraceCode.AUTHENTICATOR, it) }
            val authenticatorServices = runCatching {
                packageManager.queryIntentServices(android.content.Intent("android.accounts.AccountAuthenticator"),
                    PackageManager.MATCH_DISABLED_COMPONENTS).mapNotNull { it.serviceInfo?.packageName }
            }
            authenticatorServices.getOrNull()?.let { remember(TraceCode.AUTHENTICATOR, it) }
            check(authenticators.isSuccess || authenticatorServices.isSuccess)
            remember(TraceCode.VPN, packageManager.queryIntentServices(android.content.Intent("android.net.VpnService"),
                PackageManager.MATCH_DISABLED_COMPONENTS).mapNotNull { it.serviceInfo?.packageName })
            remember(TraceCode.IME, packageManager.queryIntentServices(android.content.Intent("android.view.InputMethod"),
                PackageManager.MATCH_DISABLED_COMPONENTS).mapNotNull { it.serviceInfo?.packageName })
            true
        }.getOrDefault(false)
        return ProtectionSnapshot(known.toSet(), homeKnown && settingsKnown && secureKnown && additionalRolesKnown && viewersKnown, tvInputs, evidence)
    }

    fun preview(
        packageName: String,
        mode: PackageOperationPolicy.Mode,
        hasActiveSnapshot: Boolean? = null
    ): Preview? = previewInternal(
        packageName, mode, hasActiveSnapshot, store.integrityVerified()
    )

    /** Only callers that already verified the store in this same scan/operation may use this path. */
    internal fun previewWithVerifiedStore(
        packageName: String,
        mode: PackageOperationPolicy.Mode,
        hasActiveSnapshot: Boolean? = null
    ): Preview? = previewInternal(packageName, mode, hasActiveSnapshot, storeIntegrityVerified = true)

    internal data class DisplayAssessment(val preview: Preview?, val trace: DecisionTrace)

    internal fun newDisplayPreview(
        installedPackages: Set<String>, storeVerified: Boolean,
        combineMetadata: Boolean = true, onBaseMetadataQuery: (() -> Unit)? = null
    ): (ApplicationInfo, Boolean) -> DisplayAssessment {
        val scanDevice = device.copy(installedPackages = installedPackages)
        val permissions = displayPermissionInventory(::readPermissionInventory)
        val evidenceScan = ManualPackageEvidence.Scan(scanDevice)
        return { app, hasSnapshot ->
            val name = app.packageName
            var failure = TraceCode.NO_PREVIEW
            val preview = previewInternal(name, PackageOperationPolicy.Mode.MANUAL, hasSnapshot,
                storeIntegrityVerified = storeVerified, permissionInventory = permissions,
                inventoryDevice = scanDevice, evidenceScan = evidenceScan, unavailable = { failure = it },
                displayInventoryApp = app.takeIf { combineMetadata }, onBaseMetadataQuery = onBaseMetadataQuery)
            DisplayAssessment(preview, preview?.trace ?: DecisionTrace.unavailable(name, null, failure,
                installedTraceFacts(app)))
        }
    }

    private fun readPermissionInventory(): List<PackageInfo> {
        // A package can be installed/updated while the two PM queries execute.
        // Retry a transient inconsistency; never grant a permission from partial data.
        var last: Throwable? = null
        repeat(3) {
            val read = runCatching { readPermissionInventoryOnce() }
            read.getOrNull()?.let { return it }
            last = read.exceptionOrNull()
        }
        throw IllegalStateException("Package inventory changed or could not be verified", last)
    }

    private fun readPermissionInventoryOnce(): List<PackageInfo> {
        val packages = packageManager.getInstalledPackages(PackageManager.GET_PERMISSIONS or PackageManager.MATCH_DISABLED_COMPONENTS)
        val applications = packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
        val byName = applications.associateBy { it.packageName }
        check(byName.size == applications.size && packages.map { it.packageName }.toSet() == byName.keys)
        check(packages.all { item ->
            val app = item.applicationInfo
            val other = byName[item.packageName]
            app != null && other != null && app.uid == other.uid && app.enabled == other.enabled
        })
        return packages
    }

    // Combined PackageInfo is used only by an inventory display scan. If OEM
    // metadata is missing or differs from the inventory, retain the separate
    // query path. All mutation previews continue to use separate fresh reads.
    private fun matchesDisplayInventory(expected: ApplicationInfo, actual: ApplicationInfo): Boolean =
        expected.packageName == actual.packageName && expected.uid == actual.uid &&
            expected.enabled == actual.enabled && expected.flags == actual.flags &&
            expected.sourceDir == actual.sourceDir && expected.publicSourceDir == actual.publicSourceDir &&
            expected.targetSdkVersion == actual.targetSdkVersion && expected.processName == actual.processName &&
            expected.name == actual.name && expected.className == actual.className &&
            expected.permission == actual.permission && expected.labelRes == actual.labelRes &&
            expected.nonLocalizedLabel?.toString() == actual.nonLocalizedLabel?.toString() &&
            expected.splitSourceDirs.contentEquals(actual.splitSourceDirs) &&
            (Build.VERSION.SDK_INT < 26 || expected.category == actual.category)

    private fun previewInternal(
        packageName: String,
        mode: PackageOperationPolicy.Mode,
        hasActiveSnapshot: Boolean?,
        storeIntegrityVerified: Boolean,
        permissionInventory: () -> List<PackageInfo> = ::readPermissionInventory,
        inventoryDevice: ManualPackageEvidence.Device? = null,
        evidenceScan: ManualPackageEvidence.Scan? = null,
        unavailable: (TraceCode) -> Unit = {},
        displayInventoryApp: ApplicationInfo? = null,
        onBaseMetadataQuery: (() -> Unit)? = null
    ): Preview? {
        fun missing(code: TraceCode): Preview? {
            unavailable(code)
            return null
        }
        // The shell bridge intentionally targets only Android's primary user.
        if (android.os.Process.myUid() / 100000 != 0) return missing(TraceCode.UNSUPPORTED_USER)
        if (!storeIntegrityVerified) return missing(TraceCode.STORE_UNVERIFIED)
        if (!PACKAGE_NAME.matches(packageName)) return missing(TraceCode.INVALID_ID)
        if (packageName == appContext.packageName) return missing(TraceCode.OWN_PACKAGE)
        val combined = displayInventoryApp?.let { expected ->
            runCatching {
                onBaseMetadataQuery?.invoke()
                packageManager.getPackageInfo(packageName, PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS)
            }.getOrNull()?.takeIf { info ->
                info.packageName == packageName &&
                    info.applicationInfo?.let { matchesDisplayInventory(expected, it) } == true
            }
        }
        val app = combined?.applicationInfo ?: try {
            onBaseMetadataQuery?.invoke()
            packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (_: Exception) {
            return missing(TraceCode.APP_UNREADABLE)
        }
        val enabledSetting = try {
            packageManager.getApplicationEnabledSetting(packageName)
        } catch (_: Exception) {
            return missing(TraceCode.STATE_UNREADABLE)
        }
        val packageInfo = combined ?: try {
            onBaseMetadataQuery?.invoke()
            packageManager.getPackageInfo(packageName, PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (_: Exception) {
            return missing(TraceCode.PACKAGE_UNREADABLE)
        }
        if (packageInfo.packageName != app.packageName || packageInfo.applicationInfo?.uid != app.uid)
            return missing(TraceCode.METADATA_MISMATCH)
        return previewFromMetadata(app, packageInfo, enabledSetting, mode, hasActiveSnapshot,
            inventoryDevice ?: device.copy(installedPackages = installedIds()), profileEntries[packageName], hasExactCleanupProfile(),
            permissionInventory = permissionInventory, evidenceScan = evidenceScan) {
            val reviewFlags = if (LocalPackageComponents.isPeripheralFeature(packageName) ||
                OptionalPlatformFeaturePolicy.supports(packageName, Build.VERSION.SDK_INT) ||
                ReviewedOptionalDependencyPolicy.recordFor(packageName, ReviewedOptionalDependencies.platform()) != null)
                PackageManager.GET_ACTIVITIES or PackageManager.GET_RECEIVERS else 0
            val components = packageManager.getPackageInfo(packageName,
                PackageManager.GET_PROVIDERS or PackageManager.GET_SERVICES or reviewFlags or
                    PackageManager.GET_PERMISSIONS or PackageManager.MATCH_DISABLED_COMPONENTS or signingFlags())
            components to packageManager.getPackagesForUid(app.uid)
        } ?: missing(TraceCode.SNAPSHOT_UNREADABLE)
    }

    /** Read-only preview. Mutation always reloads PackageManager and the verified profile. */
    internal fun previewFromMetadata(
        app: ApplicationInfo,
        packageInfo: PackageInfo,
        enabledSetting: Int,
        mode: PackageOperationPolicy.Mode,
        hasActiveSnapshot: Boolean?,
        device: ManualPackageEvidence.Device,
        profileEntry: TvManagerProfiles.PackageEntry?,
        hasExactProfile: Boolean,
        roles: ProtectionSnapshot = protectionSnapshot(),
        permissionInventory: () -> List<PackageInfo> = ::readPermissionInventory,
        evidenceScan: ManualPackageEvidence.Scan? = null,
        dependencies: () -> Pair<PackageInfo, Array<String>?>
    ): Preview? {
        val packageName = app.packageName
        val trace = TraceRecorder()
        if (packageInfo.packageName != packageName || packageInfo.applicationInfo?.uid != app.uid) return null
        val exactCandidate = hasExactProfile && profileEntry?.verifiedOptional == true &&
            profileEntry.confidenceHigh && profileEntry.dependenciesVerified
        val suspended = app.flags and ApplicationInfo.FLAG_SUSPENDED != 0
        val disabled = enabledSetting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            enabledSetting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
            enabledSetting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED ||
            (enabledSetting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && !app.enabled)
        val systemApp = app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        val referenceProfilesForPackage = referenceProfilesByPackage[packageName].orEmpty()
        val currentInventory = displayPermissionInventory(permissionInventory)
        val currentDevice = if (device.installedPackages.isNotEmpty()) device else device.copy(
            installedPackages = runCatching { currentInventory().mapTo(mutableSetOf()) { it.packageName } }.getOrDefault(emptySet()))
        val standalonePreload = StandaloneMediaPreloadPolicy.matches(app, Build.VERSION.SDK_INT) {
            // Include disabled activities as a previously confirmed app must remain
            // eligible for restoration. Only actual local exported launcher entries count.
            listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER).any { category ->
                packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(packageName),
                    PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_DIRECT_BOOT_AWARE or
                        PackageManager.MATCH_DIRECT_BOOT_UNAWARE).any { result ->
                    val activity = result.activityInfo
                    activity?.packageName == packageName && activity.exported && activity.applicationInfo?.uid == app.uid
                }
            }
        }
        val evidence = evidenceScan?.assess(packageName, referenceProfilesForPackage, currentDevice, standalonePreload)
            ?: ManualPackageEvidence.assess(packageName, referenceProfilesForPackage, currentDevice, standalonePreload)
        val rolesKnown = roles.dynamicRolesKnown && roles.tvInputServicePackages != null
        val protectedByPlatform = isHardProtected(packageName, app, packageInfo, roles) ||
            LocalAdbShellBridge.isHardProtectedPackage(packageName)
        val observed = evidence.eligible && !protectedByPlatform
        val needsCheck = observed || exactCandidate
        // One coherent PM snapshot per preview, never reused by a later action.
        var checkedMetadata: PackageInfo? = null
        val metadata by lazy(LazyThreadSafetyMode.NONE) {
            runCatching { dependencies().also { checkedMetadata = it.first } }
        }
        val runStrict = !protectedByPlatform && (exactCandidate || (observed && evidence.strictManual))
        val strict = if (runStrict)
            checkDependencies(packageName, app, roles, currentInventory, emptySet(), trace, exactCapabilityGate = true) {
                metadata.getOrThrow()
            } else LocalPackageComponents.UNKNOWN
        if (runStrict) trace.note(when (strict.kind) {
            LocalPackageComponents.Kind.CLEAR -> TraceCode.STRICT_CLEAR
            LocalPackageComponents.Kind.HARD_BLOCK -> TraceCode.STRICT_HARD
            LocalPackageComponents.Kind.UNKNOWN -> TraceCode.STRICT_UNKNOWN
            LocalPackageComponents.Kind.OPTIONAL_WARNING -> TraceCode.STRICT_WARNING
        })
        val exactProfile = exactCandidate && rolesKnown &&
            strict.kind == LocalPackageComponents.Kind.CLEAR && !evidence.exactConflict && !protectedByPlatform
        val initialDependencyCheck = when {
            exactProfile || !observed || strict.kind == LocalPackageComponents.Kind.HARD_BLOCK -> strict
            // Additional source matches cannot corroborate a service, consumer, peripheral or reviewed exception.
            evidence.strictManual -> when {
                strict.kind != LocalPackageComponents.Kind.CLEAR -> strict
                ReviewedOptionalDependencyPolicy.recordFor(packageName, ReviewedOptionalDependencies.platform()) != null ->
                    LocalPackageComponents.UNKNOWN
                else -> strict
            }
            else -> checkDependencies(packageName, app, roles, currentInventory,
                evidence.capabilityFirmwares, trace, optionalPlatformFeature = evidence.platformFeature) { metadata.getOrThrow() }
        }
        val dependencyCheck = when {
            exactProfile || !observed -> initialDependencyCheck
            evidence.strictManual && initialDependencyCheck.kind == LocalPackageComponents.Kind.OPTIONAL_WARNING ->
                LocalPackageComponents.Assessment(LocalPackageComponents.Kind.UNKNOWN,
                    "На этом ТВ найдены связи или системные полномочия, требующие отдельной проверки.")
            evidence.strictManual && initialDependencyCheck.kind == LocalPackageComponents.Kind.CLEAR ->
                LocalPackageComponents.Assessment(LocalPackageComponents.Kind.OPTIONAL_WARNING,
                    if (evidence.keepIfUsed)
                        "Оставьте приложение включённым, если пользуетесь его функциями. На совместимом ТВ отключение проверили после перезагрузки. Только отдельное ручное отключение."
                    else if (evidence.independentApp)
                        "На нескольких ТВ разных производителей с той же версией Android отключение этого приложения подтверждено; системных связей здесь не найдено. Если пользуетесь приложением, оставьте включённым: его отдельная кнопка на пульте может перестать открывать его. Только ручное отключение."
                    else if (evidence.variantEvidence)
                        "Есть отдельный отчёт для этой прошивки: отключение проверили после перезагрузки. Только ручное отключение с предупреждением."
                    else "На совместимом ТВ отключение проверили после перезагрузки. Точного подтверждения для этой прошивки нет. Только отдельное ручное отключение.")
            evidence.onlyOwnerRun && initialDependencyCheck.kind == LocalPackageComponents.Kind.CLEAR ->
                LocalPackageComponents.Assessment(LocalPackageComponents.Kind.OPTIONAL_WARNING,
                    "На близких моделях отключение проверено владельцем, но перезагрузка не подтверждена. Только отдельное ручное отключение.")
            else -> initialDependencyCheck
        }
        val unavailable = !rolesKnown || (needsCheck && dependencyCheck.kind == LocalPackageComponents.Kind.UNKNOWN)
        val confidence = when {
            exactProfile -> PackageOperationPolicy.Confidence.HIGH
            observed -> PackageOperationPolicy.Confidence.MEDIUM
            else -> PackageOperationPolicy.Confidence.LOW
        }
        val individualWarning = !exactProfile && observed && dependencyCheck.kind == LocalPackageComponents.Kind.OPTIONAL_WARNING
        val checked = rolesKnown && (dependencyCheck.kind == LocalPackageComponents.Kind.CLEAR || individualWarning) &&
            (exactProfile || observed)
        val referenceEntry = referenceProfilesForPackage.firstOrNull()
            ?.packages?.firstOrNull { it.packageName == packageName }
        val facts = PackageTrafficLightPolicy.Facts(
            isRftv = packageName == appContext.packageName,
            isHomeLauncher = packageName in roles.dynamicProtectedPackages,
            isSystemUi = packageName.equals("com.android.systemui", true),
            isSettings = packageName.equals("com.android.settings", true),
            isPackageInstallerOrManager = packageName in setOf(
                "com.android.packageinstaller", "com.google.android.packageinstaller",
                "com.android.permissioncontroller"
            ),
            isNetworkOrConnectivity = packageName.contains("wifi", true) ||
                packageName.contains("connectivity", true) ||
                packageName.contains("networkstack", true),
            isBluetooth = packageName.contains("bluetooth", true),
            isRemoteOrInput = packageName.contains("remote", true) ||
                packageName.contains("input", true) ||
                packageName.contains("irservice", true),
            isInputMethod = packageName.endsWith(".ime", true) || packageName.contains("inputmethod", true) ||
                packageName in roles.dynamicProtectedPackages,
            providesTvInputService = roles.tvInputServicePackages?.contains(packageName) == true,
            sharedUserId = packageInfo.sharedUserId,
            isPersistent = app.flags and ApplicationInfo.FLAG_PERSISTENT != 0,
            isActiveScreensaver = packageName in roles.dynamicProtectedPackages,
            isCriticalOemOrSoc = protectedByPlatform,
            hardProtectedByPlatformPolicy = protectedByPlatform || dependencyCheck.kind == LocalPackageComponents.Kind.HARD_BLOCK,
            // Green requires a strict exact firmware profile and local checks; ordinary
            // donor observations remain manual-only.
            exactModelFirmwareProfileMatched = hasExactProfile,
            packageInExactProfile = exactProfile,
            verifiedOptional = exactProfile,
            confidenceHigh = exactProfile,
            dependenciesVerified = checked,
            corroboratedManualObservation = observed,
            conflictingEvidence = evidence.conflict
        )
        val protected = PackageTrafficLightPolicy.isProtected(facts)
        val localTrafficLight = PackageTrafficLightPolicy.classify(facts)
        val accessMode = serviceAccessModeProvider()
        val expectedUid = expectedUidForAccessMode(accessMode)
        val uid = serviceUidProvider()
        val accessVerified = expectedUid >= 0 && uid == expectedUid &&
            runCatching { serviceProvider()?.uid == expectedUid }.getOrDefault(false)
        val access = PackageOperationPolicy.Access(
            mode = accessMode,
            packageStateChange = accessVerified,
            hidePackage = false,
            verified = accessVerified
        )
        val state = PackageOperationPolicy.EnabledSetting.from(enabledSetting)
        val candidate = PackageOperationPolicy.Candidate(
            packageName = packageName,
            isOwnPackage = packageName == appContext.packageName,
            isProtected = protected,
            exactDeviceProfileMatch = exactProfile,
            explicitlyVerifiedOptional = exactProfile,
            confidence = confidence,
            corroboratedManualObservation = observed,
            dependenciesChecked = checked,
            hasUnresolvedDependencies = !checked,
            currentlyEnabled = app.enabled && !disabled && !suspended,
            hasOriginalState = state != null,
            individualWarningOnly = individualWarning
        )
        val snapshot = try {
            if (hasActiveSnapshot == false) null else store.activeSnapshot(packageName)
        } catch (_: Exception) {
            return null
        }
        val hasSnapshot = snapshot != null || hasActiveSnapshot == true
        val locallyEligible = localTrafficLight != PackageTrafficLightPolicy.Status.RED && checked && !suspended
        val canEnable = locallyEligible && PackageOperationPolicy.canEnablePreExisting(
            localTrafficLight, enabledSetting, app.enabled, suspended, checked, accessVerified, hasSnapshot)
        val canRestoreOwned = locallyEligible && accessVerified && !app.enabled &&
            enabledSetting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER &&
            snapshot != null && !snapshot.enableRollback && snapshot.applicationEnabled &&
            snapshot.originalEnabledSetting in 0..1 && checkedMetadata?.let { info ->
                val digest = packageSigningDigest(info)
                val matches = digest != null && TvManagerPackageIdentityPolicy.matches(snapshot.firstInstallTime,
                    snapshot.signingCertificateSha256, info.firstInstallTime, digest)
                trace.note(if (matches) TraceCode.RESTORE_ORIGIN_MATCH else TraceCode.RESTORE_ORIGIN_MISMATCH)
                matches
            } == true
        val manualDecision = PackageOperationPolicy.canDisable(candidate, access, PackageOperationPolicy.Mode.MANUAL)
        val canDisable = locallyEligible && !hasSnapshot && manualDecision.allowed
        val trafficLight = PackageTrafficLightPolicy.displayStatus(localTrafficLight, locallyEligible,
            accessVerified, canEnable || canRestoreOwned || canDisable)
        val decision = if ((dependencyCheck.kind in setOf(LocalPackageComponents.Kind.HARD_BLOCK, LocalPackageComponents.Kind.UNKNOWN) && dependencyCheck.reason != null) || evidence.conflict) {
            PackageOperationPolicy.Decision(false, dependencyCheck.reason
                ?: if (evidence.variantRejected) "В отдельном отчёте для этой прошивки отключение пакета не подтверждено или рекомендовано оставить его включённым."
                else "Есть сведения о высоком риске отключения этого приложения.")
        } else if (unavailable && !protected) {
            PackageOperationPolicy.Decision(false, "Не удалось проверить подпись, дату установки, системные роли или зависимости на этом ТВ. Доступен только просмотр.")
        } else if (protected) {
            PackageOperationPolicy.Decision(false, "Пакет входит в защищённую системную категорию.")
        } else if (hasSnapshot) {
            PackageOperationPolicy.Decision(
                allowed = false,
                reason = "Для пакета уже существует сохранённая операция RFTV. Сначала проверь и заверши восстановление."
            )
        } else if (localTrafficLight == PackageTrafficLightPolicy.Status.RED || !checked) {
            PackageOperationPolicy.Decision(false, "Нет подтверждённых данных для изменения этого пакета.")
        } else if (suspended) {
            PackageOperationPolicy.Decision(false, "Пакет приостановлен системой.")
        } else if (!accessVerified) {
            PackageOperationPolicy.Decision(false, "Требуется проверенный доступ ADB.")
        } else if ((disabled || !app.enabled) && !canEnable) {
            PackageOperationPolicy.Decision(false, "Текущее отключённое состояние нельзя безопасно изменить.")
        } else {
            PackageOperationPolicy.canDisable(candidate, access, mode).let {
                if (it.allowed && individualWarning) it.copy(reason = dependencyCheck.reason ?: it.reason) else it
            }
        }
        val rawMatch = referenceProfilesForPackage.any { packageName in it.primaryPackages || packageName in it.ownerListedPackages ||
            it.variantManualReports.any { variant -> variant.matches(currentDevice) && packageName in variant.positive } }
        return Preview(
            packageName = packageName,
            label = try { packageManager.getApplicationLabel(app).toString() } catch (_: Exception) { packageName },
            enabledSetting = enabledSetting,
            isSystemApp = systemApp,
            isSuspended = suspended,
            isProtected = protected,
            trafficLight = trafficLight,
            referenceModels = referenceProfilesForPackage.map { it.title },
            evidence = evidence,
            profileMatched = exactProfile,
            verifiedOptional = exactProfile,
            profileNote = evidence.purpose ?: profileEntry?.note ?: referenceEntry?.description,
            profileRisk = profileEntry?.risk ?: referenceEntry?.observedRisk,
            confidence = confidence,
            dependenciesVerified = checked,
            decision = decision,
            canEnablePreExisting = canEnable,
            rawPrimaryMatch = rawMatch,
            trace = trace.finishPreview(app, packageInfo, enabledSetting, disabled, suspended, roles,
                mode, evidence, rawMatch, exactCandidate, exactProfile, facts, protected, needsCheck, initialDependencyCheck.kind,
                checked, individualWarning, accessVerified, accessMode, hasSnapshot, trafficLight,
                decision.allowed, canEnable, canRestoreOwned),
            canRestoreOwned = canRestoreOwned,
            localTrafficLight = localTrafficLight,
            requiresIndividualWarning = individualWarning,
            colorReason = (when {
                dependencyCheck.kind == LocalPackageComponents.Kind.OPTIONAL_WARNING && !individualWarning ->
                    "Для точного профиля требуется строгая проверка зависимостей без дополнительных предупреждений."
                dependencyCheck.reason != null && !individualWarning -> dependencyCheck.reason
                individualWarning && trafficLight == PackageTrafficLightPolicy.Status.YELLOW -> dependencyCheck.reason.orEmpty()
                app.uid !in android.os.Process.FIRST_APPLICATION_UID..android.os.Process.LAST_APPLICATION_UID ||
                    packageInfo.sharedUserId != null || dependencyCheck.kind == LocalPackageComponents.Kind.HARD_BLOCK ->
                    "Системный или общий UID либо защищённая роль."
                protected -> "Системная защита пакета."
                evidence.conflict -> "Есть сведения о высоком риске."
                unavailable -> decision.reason
                hasSnapshot && !canRestoreOwned -> decision.reason
                trafficLight == PackageTrafficLightPolicy.Status.GREEN -> "Проверенный профиль этой прошивки."
                trafficLight == PackageTrafficLightPolicy.Status.YELLOW ->
                    "Подтверждённых конфигураций CleanYourTV: ${evidence.observations.size}. Локальные проверки пройдены."
                else -> decision.reason
            }) + if (locallyEligible && !accessVerified) " Требуется проверенный доступ ADB; изменение пока недоступно." else ""
        )
    }

    data class BatchResult(
        val success: Boolean,
        val appliedCount: Int,
        val message: String,
        val rollbackMessages: List<String> = emptyList()
    )

    fun automaticCandidates(): List<Preview> {
        if (!store.integrityVerified()) return emptyList()
        val exactCandidates = profileEntries.values
            .filter { it.verifiedOptional && it.confidenceHigh && it.dependenciesVerified }
        // No exact candidates means no possible automatic operation. Avoid the
        // expensive local role inventory on unmatched firmware; manual and every
        // non-empty automatic scan retain all original protection checks.
        if (exactCandidates.isEmpty()) return emptyList()
        refreshProtectionSnapshot()
        return exactCandidates.mapNotNull {
                previewWithVerifiedStore(it.packageId, PackageOperationPolicy.Mode.AUTOMATIC)
            }
            .filter { it.trafficLight == PackageTrafficLightPolicy.Status.GREEN && it.decision.allowed }
    }

    /** Applies a fully previewed automatic batch; any failure rolls back in reverse order. */
    fun disableAutomaticBatch(confirmed: Boolean, confirmedPackageNames: List<String>): BatchResult {
        if (!confirmed) return BatchResult(false, 0, "Не получено подтверждение владельца.")
        if (!store.integrityVerified()) {
            return BatchResult(false, 0, "Snapshot/journal не прошли проверку целостности. Автоматическое изменение заблокировано.")
        }
        val candidates = automaticCandidates()
        if (!PackageOperationPolicy.matchesConfirmedBatch(confirmedPackageNames, candidates.map { it.packageName })) {
            return BatchResult(false, 0, "Список разрешённых пакетов изменился или пуст. Повтори анализ и подтверждение; ничего не отключено.")
        }
        return applyDisableBatch(candidates, PackageOperationPolicy.Mode.AUTOMATIC,
            PackageTrafficLightPolicy.Status.GREEN, warningConfirmed = false)
    }

    /** Explicitly selected YELLOW packages, never an automatic cleanup. */
    fun disableManualBatch(confirmed: Boolean, confirmedPackageNames: List<String>): BatchResult {
        if (!confirmed) return BatchResult(false, 0, "Предупреждение не подтверждено.")
        if (!store.integrityVerified()) {
            return BatchResult(false, 0, "Журнал недоступен. Изменения заблокированы.")
        }
        if (confirmedPackageNames.isEmpty() || confirmedPackageNames.distinct().size != confirmedPackageNames.size) {
            return BatchResult(false, 0, "Нет однозначного списка выбранных пакетов.")
        }
        refreshProtectionSnapshot()
        val candidates = confirmedPackageNames.mapNotNull { name ->
            previewWithVerifiedStore(name, PackageOperationPolicy.Mode.MANUAL)
                ?.takeIf { it.trafficLight == PackageTrafficLightPolicy.Status.YELLOW && it.decision.allowed && !it.requiresIndividualWarning }
        }
        if (!PackageOperationPolicy.matchesConfirmedBatch(confirmedPackageNames, candidates.map { it.packageName })) {
            return BatchResult(false, 0, "Выбранный список изменился. Ничего не отключено; проверь пакеты повторно.")
        }
        return applyDisableBatch(candidates, PackageOperationPolicy.Mode.MANUAL,
            PackageTrafficLightPolicy.Status.YELLOW, warningConfirmed = true)
    }

    private fun applyDisableBatch(
        candidates: List<Preview>,
        mode: PackageOperationPolicy.Mode,
        expectedTraffic: PackageTrafficLightPolicy.Status,
        warningConfirmed: Boolean
    ): BatchResult {
        val applied = mutableListOf<String>()
        for (candidate in candidates) {
            val result = disable(candidate.packageName, mode, warningConfirmed, expectedTraffic, expectedIndividualWarning = false)
            if (!result.success) {
                val failedActiveSnapshot = result.snapshot?.packageName
                    ?.takeIf { runCatching { store.activeSnapshot(it) != null }.getOrDefault(true) }
                val rollbackTargets = PackageOperationPolicy.rollbackTargets(applied, failedActiveSnapshot)
                val rollback = rollbackTargets.map { packageId ->
                    val restored = restore(packageId)
                    "$packageId: ${restored.message}"
                }
                return BatchResult(
                    false,
                    applied.size,
                    "Пакет ${candidate.packageName} не прошёл операцию: ${result.message}",
                    rollback
                )
            }
            applied += candidate.packageName
        }
        val title = if (mode == PackageOperationPolicy.Mode.AUTOMATIC) "Автоматическая очистка" else "Ручная операция"
        return BatchResult(true, applied.size, "$title завершена. Проверено отключённых пакетов: ${applied.size}.")
    }

    fun disable(
        packageName: String,
        mode: PackageOperationPolicy.Mode,
        warningConfirmed: Boolean,
        expectedTraffic: PackageTrafficLightPolicy.Status? = null,
        expectedIndividualWarning: Boolean? = null
    ): OperationResult {
        if (!store.integrityVerified()) {
            return OperationResult(
                false,
                "Snapshot/journal не прошли проверку целостности. Отключение пакетов заблокировано."
            )
        }
        // Re-evaluate current platform roles before each mutation, including each batch step.
        refreshProtectionSnapshot()
        val preview = previewWithVerifiedStore(packageName, mode)
            ?: return OperationResult(false, "Пакет не найден или его идентификатор недопустим.")
        if (!preview.decision.allowed) return OperationResult(false, preview.decision.reason)
        if ((preview.requiresIndividualWarning && expectedIndividualWarning != true) ||
            (expectedIndividualWarning != null && preview.requiresIndividualWarning != expectedIndividualWarning)) {
            return OperationResult(false, "Проверка связанных функций изменилась. Требуется отдельное подтверждение.")
        }
        if (expectedTraffic != null && preview.trafficLight != expectedTraffic) {
            return OperationResult(false, "Светофор пакета изменился. Операция отменена.")
        }
        if (mode == PackageOperationPolicy.Mode.MANUAL &&
            preview.trafficLight == PackageTrafficLightPolicy.Status.YELLOW && !warningConfirmed) {
            return OperationResult(false, "Для ручного отключения требуется отдельное подтверждение предупреждения.")
        }
        val app = try {
            packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        } catch (_: Exception) {
            return OperationResult(false, "Пакет больше не установлен.")
        }
        val packageInfo = currentPackageInfo(packageName)
            ?: return OperationResult(false, "Не удалось безопасно проверить идентичность установленного пакета.")
        val signingDigest = packageSigningDigest(packageInfo)
            ?: return OperationResult(false, "Не удалось получить сертификат подписи пакета. Отключение отменено.")
        if (packageInfo.firstInstallTime <= 0L) {
            return OperationResult(false, "PackageManager не предоставил время первоначальной установки. Отключение отменено.")
        }
        val service = serviceProvider()
            ?: return OperationResult(false, "Привилегированный канал отключился до сохранения snapshot.")
        val uid = try {
            service.uid
        } catch (_: Exception) {
            return OperationResult(false, "Не удалось повторно проверить UID привилегированного сервиса.")
        }
        val accessMode = serviceAccessModeProvider()
        val expectedUid = expectedUidForAccessMode(accessMode)
        if (expectedUid < 0 || uid != expectedUid) {
            return OperationResult(false, "Источник привилегированного доступа не совпадает с проверенным Local ADB UID.")
        }
        val originalState = preview.enabledSetting
        val operationId = TvManagerOperationStore.newOperationId()
        val snapshot = TvManagerOperationStore.Snapshot(
            operationId = operationId,
            packageName = packageName,
            userId = 0,
            originalEnabledSetting = originalState,
            applicationEnabled = app.enabled,
            originalHidden = false,
            provider = if (accessMode == PackageOperationPolicy.AccessMode.LOCAL_ADB_ROOT) {
                "Local ADB root"
            } else {
                "Local ADB shell"
            },
            deviceFingerprint = Build.FINGERPRINT,
            createdAt = System.currentTimeMillis(),
            firstInstallTime = packageInfo.firstInstallTime,
            signingCertificateSha256 = signingDigest
        )
        val snapshotSaved = try { store.saveSnapshotBeforeChange(snapshot) } catch (_: Exception) { false }
        if (!snapshotSaved) {
            return OperationResult(false, "Не удалось надёжно сохранить исходное состояние. Изменение не выполнялось.")
        }

        val commandResult = try {
            service.setEnabledSetting(packageName, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER, 0)
        } catch (error: Exception) {
            val failure = TvManagerBinderFailureRollback.execute(
                originalEnabledSetting = snapshot.originalEnabledSetting,
                readCurrentState = { currentState(packageName) },
                restore = { restoreState(service, snapshot) },
                recordFailure = {
                    runCatching { store.recordFailure(snapshot, error.message ?: "Ошибка Binder") }
                },
                recordRollback = { observedState, restored ->
                    runCatching {
                        store.recordRollback(
                            snapshot,
                            restored,
                            "Binder exception after setEnabledSetting: ${error.message ?: "unknown"}; observed state after exception: $observedState"
                        )
                    }
                },
                recordRestored = {
                    runCatching { store.recordRestored(snapshot, snapshot.originalEnabledSetting, true) }
                }
            )
            val message = when {
                !failure.rollbackAttempted -> "Ошибка канала управления: ${error.message ?: "Binder"}. Исходное состояние не изменилось."
                failure.restored -> "Binder оборвал ответ после изменения состояния; исходное состояние немедленно восстановлено."
                else -> "КРИТИЧЕСКАЯ ОШИБКА: Binder оборвал ответ после изменения состояния, автоматический откат не подтверждён. Не перезагружайте ТВ; используйте журнал и повторное восстановление."
            }
            return OperationResult(false, message, snapshot)
        }
        val verified = commandResult.startsWith("OK:") &&
            verifyState(packageName, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER)
        if (!verified) {
            val rollback = restoreState(service, snapshot)
            runCatching { store.recordRollback(snapshot, rollback, "Отключение не подтверждено. Ответ: $commandResult") }
            if (rollback) runCatching { store.recordRestored(snapshot, snapshot.originalEnabledSetting, true) }
            return OperationResult(
                false,
                if (rollback) "Отключение не подтверждено; исходное состояние восстановлено."
                else "КРИТИЧЕСКАЯ ОШИБКА: отключение и автоматический откат не подтверждены. Не перезагружайте ТВ; используйте журнал и повторное восстановление.",
                snapshot
            )
        }
        val journalSaved = try {
            store.recordApplied(snapshot, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER, true)
        } catch (_: Exception) {
            false
        }
        if (!journalSaved) {
            val rollback = restoreState(service, snapshot)
            runCatching { store.recordRollback(snapshot, rollback, "Не удалось записать результат операции в журнал.") }
            if (rollback) runCatching { store.recordRestored(snapshot, snapshot.originalEnabledSetting, true) }
            return OperationResult(
                false,
                if (rollback) "Не удалось сохранить журнал. Пакет возвращён в исходное состояние."
                else "КРИТИЧЕСКАЯ ОШИБКА: не удалось сохранить журнал и подтвердить откат.",
                snapshot
            )
        }
        return OperationResult(true, "Пакет отключён; новое состояние подтверждено.", snapshot)
    }

    fun restore(packageName: String): OperationResult = restoreInternal(packageName, previewOnly = false)

    /** Close an authenticated journal entry without issuing any package command. */
    fun reconcileAlreadyRestored(expected: TvManagerOperationStore.Snapshot): OperationResult {
        val packageName = expected.packageName
        val closed = runCatching {
            store.reconcileRestored(expected) {
                val info = currentPackageInfo(packageName)
                val digest = info?.let(::packageSigningDigest)
                info != null && digest != null && expected.deviceFingerprint == Build.FINGERPRINT &&
                    info.applicationInfo?.enabled == expected.applicationEnabled &&
                    TvManagerPackageIdentityPolicy.matches(expected.firstInstallTime,
                        expected.signingCertificateSha256, info.firstInstallTime, digest) &&
                    currentState(packageName) == expected.originalEnabledSetting
            }
        }.getOrDefault(false)
        return if (closed) OperationResult(true, "Исходное состояние подтверждено. Запись журнала закрыта.")
        else OperationResult(false, "Состояние, подпись или запись изменились. Журнал оставлен без изменений.")
    }

    private fun restoreInternal(
        packageName: String,
        previewOnly: Boolean,
        allowCatalogueIndependentRestore: Boolean = false
    ): OperationResult {
        val integrityStatus = store.integrityStatus()
        if (integrityStatus == TvManagerOperationStore.IntegrityStatus.INVALID) {
            return OperationResult(
                false,
                "Snapshot/journal не прошли проверку целостности. Восстановление заблокировано для защиты от подмены."
            )
        }
        val snapshot = try {
            store.activeSnapshot(packageName)
        } catch (_: Exception) {
            return OperationResult(false, "Журнал TV Manager повреждён или недоступен. Все операции заблокированы до восстановления целостности.")
        } ?: return OperationResult(false, "Нет сохранённого исходного состояния, изменённого RFTV.")
        if (snapshot.enableRollback) return recoverEnable(snapshot, previewOnly)
        val legacySnapshotRecorded = integrityStatus == TvManagerOperationStore.IntegrityStatus.LEGACY_RESTORE_ONLY &&
            store.hasLegacySnapshot(packageName)
        val legacyRestore = integrityStatus == TvManagerOperationStore.IntegrityStatus.LEGACY_RESTORE_ONLY &&
            store.canRestoreLegacySnapshot(packageName)
        if (integrityStatus != TvManagerOperationStore.IntegrityStatus.VERIFIED &&
            !legacyRestore && !legacySnapshotRecorded) {
            return OperationResult(
                false,
                "Старый snapshot не прошёл проверку происхождения. Разрешено только восстановление подтверждённой операции RFTV."
            )
        }
        val observedState = currentState(packageName)
        val identityMatches = if (integrityStatus == TvManagerOperationStore.IntegrityStatus.VERIFIED) {
            val currentInfo = currentPackageInfo(packageName)
            val currentDigest = currentInfo?.let(::packageSigningDigest)
            snapshot.hasPackageIdentity() && currentInfo != null && currentDigest != null &&
                TvManagerPackageIdentityPolicy.matches(
                    snapshot.firstInstallTime,
                    snapshot.signingCertificateSha256,
                    currentInfo.firstInstallTime,
                    currentDigest
                )
        } else {
            (legacyRestore && TvManagerPackageIdentityPolicy.canRestoreLegacy(
                deviceFingerprintMatches = snapshot.deviceFingerprint == Build.FINGERPRINT,
                currentEnabledSetting = observedState,
                journalHasDisableEvidence = true
            )) || TvManagerPackageIdentityPolicy.canCloseLegacySnapshot(
                snapshotWasRecorded = legacySnapshotRecorded,
                currentEnabledSetting = observedState,
                originalEnabledSetting = snapshot.originalEnabledSetting
            )
        }
        if (!identityMatches) {
            return OperationResult(
                false,
                "Идентичность установленного пакета отличается от сохранённой. Состояние не изменено; snapshot оставлен для ручной проверки.",
                snapshot
            )
        }
        if (observedState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER &&
            observedState != snapshot.originalEnabledSetting) {
            return OperationResult(
                false,
                "Состояние пакета уже изменено вне текущей операции RFTV. Чтобы не перезаписать действие пользователя, восстановление остановлено.",
                snapshot
            )
        }
        if (observedState == snapshot.originalEnabledSetting) {
            if (previewOnly) return OperationResult(false, "Пакет уже восстановлен.", snapshot)
            if (integrityStatus == TvManagerOperationStore.IntegrityStatus.VERIFIED &&
                (currentPackageInfo(packageName)?.applicationInfo?.enabled != snapshot.applicationEnabled ||
                    snapshot.deviceFingerprint != Build.FINGERPRINT)) {
                return OperationResult(false, "Исходное состояние не подтверждено полностью. Запись сохранена.", snapshot)
            }
            val closed = runCatching {
                store.recordRestored(snapshot, snapshot.originalEnabledSetting, true)
            }.getOrDefault(false)
            return if (closed) {
                OperationResult(true, "Исходное состояние уже восстановлено; snapshot закрыт.")
            } else {
                OperationResult(
                    false,
                    "Состояние уже исходное, но журнал не удалось обновить. Snapshot сохранён для повторной проверки.",
                    snapshot
                )
            }
        }
        refreshProtectionSnapshot()
        val liveInfo = currentPackageInfo(packageName)
        val liveApp = liveInfo?.applicationInfo
        if (liveApp == null || !protectionSnapshot().dynamicRolesKnown || protectionSnapshot().tvInputServicePackages == null ||
            isHardProtected(packageName, liveApp, liveInfo) || LocalAdbShellBridge.isHardProtectedPackage(packageName)) {
            return OperationResult(false, "Системная роль пакета защищена или не подтверждена. Состояние не изменено.", snapshot)
        }
        val preview = previewWithVerifiedStore(packageName, PackageOperationPolicy.Mode.MANUAL, true)
        // The red switch remains inactive. Only the settings recovery plan can undo an
        // authenticated, verified disable when catalogue evidence subsequently disappears.
        val catalogueIndependent = allowCatalogueIndependentRestore &&
            integrityStatus == TvManagerOperationStore.IntegrityStatus.VERIFIED &&
            preview != null && !preview.isProtected &&
            canRestoreAfterCatalogueChange(snapshot, liveInfo, observedState)
        if (preview == null || preview.isProtected || preview.isSuspended ||
            (!catalogueIndependent && (preview.localTrafficLight == PackageTrafficLightPolicy.Status.RED ||
                !preview.dependenciesVerified)) || !snapshot.applicationEnabled ||
            snapshot.originalEnabledSetting !in 0..1) {
            return OperationResult(false, "Безопасное включение пакета не подтверждено.", snapshot)
        }
        val service = serviceProvider()
            ?: return OperationResult(false, "Привилегированный канал недоступен.", snapshot)
        val uid = try {
            service.uid
        } catch (_: Exception) {
            return OperationResult(false, "Не удалось проверить UID привилегированного сервиса.", snapshot)
        }
        val accessMode = serviceAccessModeProvider()
        val expectedUid = expectedUidForAccessMode(accessMode)
        if (expectedUid < 0 || uid != expectedUid) {
            return OperationResult(false, "Источник привилегированного доступа не совпадает с проверенным Local ADB UID.", snapshot)
        }
        val decision = PackageOperationPolicy.canRestore(
            packageName = packageName,
            isOwnPackage = packageName == appContext.packageName,
            // Only this exact RFTV-owned snapshot may restore a formerly enabled package.
            isProtected = false,
            hasOriginalState = PackageOperationPolicy.EnabledSetting.from(snapshot.originalEnabledSetting) != null,
            changedByRftv = true,
            access = PackageOperationPolicy.Access(
                mode = accessMode,
                packageStateChange = uid == 0 || uid == 2000,
                hidePackage = false,
                verified = uid == 0 || uid == 2000
            )
        )
        if (!decision.allowed) return OperationResult(false, decision.reason, snapshot)
        if (previewOnly) return OperationResult(true, decision.reason, snapshot)
        if (catalogueIndependent &&
            !canRestoreAfterCatalogueChange(snapshot, currentPackageInfo(packageName), currentState(packageName))) {
            return OperationResult(false, "Состояние пакета или подтверждение операции изменилось.", snapshot)
        }
        val result = restoreState(service, snapshot)
        val verified = result && verifyState(packageName, snapshot.originalEnabledSetting) &&
            (!catalogueIndependent || currentPackageInfo(packageName)?.applicationInfo?.let {
                it.enabled && it.flags and ApplicationInfo.FLAG_SUSPENDED == 0
            } == true)
        if (!verified) {
            runCatching { store.recordRestored(snapshot, currentState(packageName), false) }
            return OperationResult(false, "Исходное состояние не подтверждено. Запись сохранена для повторной попытки.", snapshot)
        }
        val snapshotClosed = try { store.recordRestored(snapshot, snapshot.originalEnabledSetting, true) }
        catch (_: Exception) { false }
        if (!snapshotClosed) {
            return OperationResult(
                false,
                "Состояние восстановлено, но журнал не удалось обновить. Snapshot сохранён; повтори проверку.",
                snapshot
            )
        }
        return OperationResult(true, "Исходное состояние пакета восстановлено и проверено.")
    }

    private fun canRestoreAfterCatalogueChange(
        snapshot: TvManagerOperationStore.Snapshot,
        info: PackageInfo?,
        state: Int
    ): Boolean = try {
        val app = info?.applicationInfo
        if (info == null || app == null || info.packageName != snapshot.packageName ||
            app.packageName != snapshot.packageName) false
        else {
            val roles = protectionSnapshot()
            val digest = packageSigningDigest(info)
            val admins = (appContext.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as? android.app.admin.DevicePolicyManager)
            val accessibility = android.provider.Settings.Secure.getString(
                appContext.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty().split(':')
            val protectedRole = !roles.dynamicRolesKnown || roles.tvInputServicePackages == null ||
                admins == null || admins.activeAdmins.orEmpty().any { it.packageName == snapshot.packageName } ||
                accessibility.any { android.content.ComponentName.unflattenFromString(it)?.packageName == snapshot.packageName } ||
                isHardProtected(snapshot.packageName, app, info, roles) ||
                LocalAdbShellBridge.isHardProtectedPackage(snapshot.packageName)
            TvManagerPackageIdentityPolicy.canRestoreAfterCatalogueChange(
                TvManagerPackageIdentityPolicy.OwnedRestoreProof(
                    authenticatedDisable = store.hasVerifiedDisableEvidence(snapshot),
                    sameFirmware = snapshot.deviceFingerprint.isNotBlank() && snapshot.deviceFingerprint == Build.FINGERPRINT,
                    identityMatches = digest != null && TvManagerPackageIdentityPolicy.matches(
                        snapshot.firstInstallTime, snapshot.signingCertificateSha256, info.firstInstallTime, digest),
                    primaryUser = snapshot.userId == 0 && android.os.Process.myUid() / 100000 == 0 &&
                        app.uid / 100000 == 0,
                    originalEnabledSetting = snapshot.originalEnabledSetting,
                    originallyEnabled = snapshot.applicationEnabled,
                    originallyHidden = snapshot.originalHidden,
                    enableRollback = snapshot.enableRollback,
                    currentEnabledSetting = state,
                    currentlyEnabled = app.enabled,
                    suspended = app.flags and ApplicationInfo.FLAG_SUSPENDED != 0,
                    protectedOrUnverifiedRole = protectedRole,
                    soleUidOwner = packageManager.getPackagesForUid(app.uid)?.singleOrNull() == snapshot.packageName
                )
            )
        }
    } catch (_: Exception) {
        false
    }

    fun integrityVerified(): Boolean = store.integrityVerified()

    /** Whether saved RFTV operations may be displayed for restore (including legacy restore-only records). */
    fun restoreAvailable(): Boolean = try {
        when (store.integrityStatus()) {
            TvManagerOperationStore.IntegrityStatus.VERIFIED -> true
            TvManagerOperationStore.IntegrityStatus.LEGACY_RESTORE_ONLY -> store.hasLegacyActiveSnapshots()
            TvManagerOperationStore.IntegrityStatus.INVALID -> false
        }
    } catch (error: Exception) {
        android.util.Log.e("RFTVManager", "Unable to verify restoration records", error)
        false
    }

    fun activeSnapshots(): List<TvManagerOperationStore.Snapshot> =
        store.activeSnapshots().sortedByDescending { it.createdAt }

    data class EnableTarget(val state: Int, val installedAt: Long, val signer: String, val operationId: String?)
    data class EnablePlan(
        val ready: Map<String, EnableTarget>, val blocked: Map<String, Int>, val unreadable: Int,
        val ownedOnly: Boolean
    )

    private fun enableTarget(preview: Preview, info: PackageInfo, operationId: String?): EnableTarget? {
        val digest = packageSigningDigest(info) ?: return null
        if (info.firstInstallTime <= 0L || currentState(preview.packageName) != preview.enabledSetting) return null
        return EnableTarget(preview.enabledSetting, info.firstInstallTime, digest, operationId)
    }

    fun previewEnableAll(ownedOnly: Boolean = false): EnablePlan {
        val integrity = store.integrityStatus()
        val snapshots = if (restoreAvailable()) activeSnapshots().associateBy { it.packageName } else emptyMap()
        val ready = linkedMapOf<String, EnableTarget>()
        val blocked = linkedMapOf<String, Int>()
        var unreadable = 0
        fun block(reason: String) { blocked[reason] = (blocked[reason] ?: 0) + 1 }
        refreshProtectionSnapshot()
        for (app in packageManager.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)) {
            val id = app.packageName
            // Recovery for a family's TV must leave packages changed outside RFTV alone.
            // If integrity is unknown, keep the existing diagnostic block instead of
            // falsely claiming that no RFTV operations exist.
            val snapshot = snapshots[id]
            if (integrity == TvManagerOperationStore.IntegrityStatus.VERIFIED &&
                !PackageOperationPolicy.matchesRestoreScope(ownedOnly, snapshot?.operationId)) continue
            val disabled = when (currentState(id)) {
                0 -> !app.enabled
                1 -> false
                2, 3, 4 -> true
                else -> null
            }
            if (disabled == null) { unreadable++; continue }
            if (!disabled) continue
            if (integrity != TvManagerOperationStore.IntegrityStatus.VERIFIED) {
                block("Журнал не подтверждён")
                continue
            }
            val preview = previewWithVerifiedStore(id, PackageOperationPolicy.Mode.MANUAL, snapshot != null)
            val shouldEnable = when {
                preview == null -> { block("Пакет не проверен"); false }
                snapshot?.enableRollback == true -> { block("Требуется завершить откат"); false }
                preview.isProtected -> { block("Защита системы"); false }
                preview.isSuspended || !PackageOperationPolicy.canEnableState(preview.enabledSetting) -> {
                    block("Неподдерживаемое состояние"); false
                }
                snapshot != null -> restoreInternal(id, previewOnly = true, allowCatalogueIndependentRestore = true).let {
                    if (!it.success) block("Восстановление снимка недоступно")
                    it.success
                }
                preview.trafficLight == PackageTrafficLightPolicy.Status.RED -> { block("Недостаточно подтверждений"); false }
                !preview.canEnablePreExisting -> { block("Доступ или локальная проверка не подтверждены"); false }
                else -> true
            }
            if (shouldEnable && preview != null) {
                val target = currentPackageInfo(id)?.let { enableTarget(preview, it, snapshot?.operationId) }
                if (target == null) block("Идентичность или состояние изменились") else ready[id] = target
            }
        }
        val order = (snapshots.keys + ready.keys).mapNotNull { id -> ready[id]?.let { id to it } }
        return EnablePlan(order.toMap(), blocked, unreadable, ownedOnly)
    }

    fun enableConfirmed(plan: EnablePlan): List<OperationResult>? {
        if (plan.ready.isEmpty() ||
            plan.ready.values.any { !PackageOperationPolicy.matchesRestoreScope(plan.ownedOnly, it.operationId) } ||
            previewEnableAll(plan.ownedOnly) != plan) return null
        return plan.ready.map { (id, target) ->
            if (target.operationId == null) enablePreExisting(id, target)
            else if (runCatching { store.activeSnapshot(id)?.operationId == target.operationId }.getOrDefault(false))
                restoreInternal(id, previewOnly = false, allowCatalogueIndependentRestore = true)
            else OperationResult(false, "Запись о состоянии пакета изменилась.")
        }
    }

    private fun verifiedService(): ITvManagerShellService? {
        val expected = expectedUidForAccessMode(serviceAccessModeProvider())
        return serviceProvider()?.takeIf { expected >= 0 && runCatching { it.uid == expected }.getOrDefault(false) }
    }

    fun enablePreExisting(packageName: String, expected: EnableTarget? = null): OperationResult {
        fun blocked() = OperationResult(false, "Пакет нельзя включить: проверь состояние, доступ и защиту.")
        if (!store.integrityVerified()) return blocked()
        refreshProtectionSnapshot()
        val preview = previewWithVerifiedStore(packageName, PackageOperationPolicy.Mode.MANUAL) ?: return blocked()
        if (!preview.canEnablePreExisting) return blocked()
        val info = currentPackageInfo(packageName) ?: return blocked()
        val target = enableTarget(preview, info, null) ?: return blocked()
        if (expected != null && expected != target) return blocked()
        val service = verifiedService() ?: return blocked()
        val snapshot = TvManagerOperationStore.Snapshot(
            TvManagerOperationStore.newOperationId(), packageName, 0, target.state, false, false,
            "Local ADB", Build.FINGERPRINT, System.currentTimeMillis(), target.installedAt, target.signer,
            enableRollback = true
        )
        if (!runCatching { store.saveSnapshotBeforeChange(snapshot) }.getOrDefault(false)) return blocked()
        val outcome = PreExistingEnableTransaction.execute(target.state,
            enable = { service.setEnabledSetting(packageName, 1, 0).startsWith("OK:") },
            read = {
                if (verifyState(packageName, 1)) 1 else currentState(packageName)
            },
            rollback = { restoreEnabledAttempt(service, snapshot) },
            finish = { store.finishEnable(snapshot, it) },
            effectivelyEnabled = {
                val app = packageManager.getApplicationInfo(packageName, 0)
                app.enabled && app.flags and ApplicationInfo.FLAG_SUSPENDED == 0
            }
        )
        return when (outcome) {
            PreExistingEnableTransaction.Result.ENABLED -> OperationResult(true, "Пакет включён и проверен.")
            PreExistingEnableTransaction.Result.ROLLED_BACK -> OperationResult(false, "Включение не подтверждено. Исходное отключение восстановлено.")
            PreExistingEnableTransaction.Result.RECOVERY_REQUIRED ->
                OperationResult(false, "Включение не завершено. Проверь запись отката для этого пакета.", snapshot)
        }
    }

    private fun restoreEnabledAttempt(service: ITvManagerShellService, snapshot: TvManagerOperationStore.Snapshot): Boolean {
        val info = currentPackageInfo(snapshot.packageName) ?: return false
        val digest = packageSigningDigest(info) ?: return false
        if (!TvManagerPackageIdentityPolicy.matches(snapshot.firstInstallTime, snapshot.signingCertificateSha256,
                info.firstInstallTime, digest) || snapshot.deviceFingerprint != Build.FINGERPRINT ||
            currentState(snapshot.packageName) != 1) return false
        refreshProtectionSnapshot()
        val preview = previewWithVerifiedStore(snapshot.packageName, PackageOperationPolicy.Mode.MANUAL, true)
        if (preview == null || preview.isSuspended || !preview.dependenciesVerified ||
            preview.localTrafficLight == PackageTrafficLightPolicy.Status.RED) return false
        return restoreState(service, snapshot)
    }

    private fun recoverEnable(snapshot: TvManagerOperationStore.Snapshot, previewOnly: Boolean): OperationResult {
        val failed = OperationResult(false, "Откат включения не подтверждён. Запись сохранена.", snapshot)
        if (previewOnly || !store.integrityVerified()) return failed
        val info = currentPackageInfo(snapshot.packageName) ?: return failed
        val digest = packageSigningDigest(info) ?: return failed
        if (!TvManagerPackageIdentityPolicy.matches(snapshot.firstInstallTime, snapshot.signingCertificateSha256,
                info.firstInstallTime, digest) || snapshot.deviceFingerprint != Build.FINGERPRINT) return failed
        val alreadyRestored = currentState(snapshot.packageName) == snapshot.originalEnabledSetting
        if (!alreadyRestored && !restoreEnabledAttempt(verifiedService() ?: return failed, snapshot)) return failed
        // The same authenticated, read-only reconciliation verifies effective
        // disabled state as well as the raw setting, even after an ADB disconnect.
        return reconcileAlreadyRestored(snapshot)
    }

    fun journal(): List<TvManagerOperationStore.JournalEntry> = store.journal()

    @Suppress("DEPRECATION")
    private fun signingFlags() = if (Build.VERSION.SDK_INT >= 28) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }

    private fun currentPackageInfo(packageName: String): PackageInfo? = try {
        packageManager.getPackageInfo(packageName, signingFlags())
    } catch (_: Exception) {
        null
    }

    @Suppress("DEPRECATION")
    private fun packageSigningDigest(packageInfo: PackageInfo): String? {
        return try {
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                packageInfo.signatures
            } ?: return null
            if (signatures.isEmpty()) return null
            val signerDigests = signatures.map { signature ->
                MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                    .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
            }.sorted()
            MessageDigest.getInstance("SHA-256")
                .digest(signerDigests.joinToString(":").toByteArray(Charsets.UTF_8))
                .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        } catch (_: Exception) {
            null
        }
    }

    private fun restoreState(
        service: ITvManagerShellService,
        snapshot: TvManagerOperationStore.Snapshot
    ): Boolean {
        // Binder can throw after the remote service has already applied the restore.
        // The PackageManager read-back, not the transport response, is authoritative.
        try {
            service.setEnabledSetting(snapshot.packageName, snapshot.originalEnabledSetting, snapshot.userId)
        } catch (_: Exception) {
            // Still verify the effective state below; the operation may have completed remotely.
        }
        return verifyState(snapshot.packageName, snapshot.originalEnabledSetting)
    }

    private fun verifyState(packageName: String, expected: Int): Boolean {
        repeat(4) { attempt ->
            if (currentState(packageName) == expected) return true
            if (attempt < 3) Thread.sleep(150L)
        }
        return false
    }

    private fun currentState(packageName: String): Int = try {
        packageManager.getApplicationEnabledSetting(packageName)
    } catch (_: Exception) {
        Int.MIN_VALUE
    }

    // Only inspect detailed components for potential manual or exact candidates. Repeat
    // on the worker before writing a snapshot. Missing or ambiguous data fails closed.
    private fun checkDependencies(
        packageName: String,
        app: ApplicationInfo,
        roles: ProtectionSnapshot,
        permissionInventory: () -> List<PackageInfo>,
        donorFirmwares: Set<String>, trace: TraceRecorder, exactCapabilityGate: Boolean = false,
        optionalPlatformFeature: Boolean = false,
        dependencies: () -> Pair<PackageInfo, Array<String>?>
    ): LocalPackageComponents.Assessment {
        fun observed(code: TraceCode, result: LocalPackageComponents.Assessment): LocalPackageComponents.Assessment {
            trace.note(code)
            return result
        }
        fun capability(result: LocalPackageComponents.Assessment): LocalPackageComponents.Assessment {
            if (result.kind == LocalPackageComponents.Kind.CLEAR) trace.note(TraceCode.CAPABILITIES_CLEAR)
            else trace.noteAssessment(result)
            return result
        }
        return try {
            val (info, owners) = dependencies()
            if (info.packageName != packageName || info.applicationInfo?.uid != app.uid)
                return observed(TraceCode.METADATA_MISMATCH, LocalPackageComponents.UNKNOWN)
            if (info.sharedUserId != null || (owners != null && packageName in owners && owners.size > 1))
                return observed(if (info.sharedUserId != null) TraceCode.SHARED_USER_ID else TraceCode.UID_MULTIPLE_OWNERS,
                    LocalPackageComponents.HARD)
            val policy = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as? android.app.admin.DevicePolicyManager ?: return observed(TraceCode.ADMIN_QUERY_UNAVAILABLE, LocalPackageComponents.UNKNOWN)
            val accessibility = android.provider.Settings.Secure.getString(
                appContext.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty().split(':')
            when {
                policy.activeAdmins.orEmpty().any { it.packageName == packageName } ->
                    observed(TraceCode.ACTIVE_ADMIN, LocalPackageComponents.HARD)
                accessibility.any { android.content.ComponentName.unflattenFromString(it)?.packageName == packageName } ->
                    observed(TraceCode.ACCESSIBILITY, LocalPackageComponents.HARD)
                owners?.singleOrNull() != packageName -> observed(TraceCode.UID_OWNERS_UNKNOWN, LocalPackageComponents.UNKNOWN)
                info.firstInstallTime <= 0L ||
                    packageSigningDigest(info) == null -> observed(TraceCode.IDENTITY_UNVERIFIED, LocalPackageComponents.UNKNOWN)
                else -> {
                    trace.note(TraceCode.UID_SINGLE_OWNER)
                    val consumerProtected: (PackageInfo) -> Boolean = { consumer ->
                    val consumerApp = consumer.applicationInfo
                    val id = consumer.packageName
                    consumerApp == null || !roles.dynamicRolesKnown || roles.tvInputServicePackages == null ||
                        isHardProtected(id, consumerApp, consumer, roles) || LocalAdbShellBridge.isHardProtectedPackage(id) ||
                        policy.activeAdmins.orEmpty().any { it.packageName == id } ||
                        accessibility.any { android.content.ComponentName.unflattenFromString(it)?.packageName == id } ||
                        listOf("wifi", "connectivity", "networkstack", "bluetooth", "remote", "input", "irservice", "inputmethod").any { id.contains(it, true) } || id.endsWith(".ime", true)
                    }
                    val platformPermission: (String) -> Boolean = { permission ->
                        packageManager.getPermissionInfo(permission, 0).packageName == "android"
                    }
                    val ordinary = LocalPackageComponents.assess(info, permissionInventory, consumerProtected, platformPermission)
                    if (!(optionalPlatformFeature && !exactCapabilityGate && ordinary.code == TraceCode.PRINT_UNVERIFIED))
                        trace.noteAssessment(ordinary)
                    // Exact profiles keep strict behavior. Every nearby candidate must
                    // additionally pass the capability gate, even with ordinary CLEAR.
                    if (!roles.dynamicRolesKnown || roles.tvInputServicePackages == null) LocalPackageComponents.UNKNOWN
                    else if (LocalPackageComponents.isPeripheralFeature(packageName)) {
                        val capability = capability(LocalPackageComponents.assessNearbyCapabilities(info, essentialRolesKnown = true))
                        // A peripheral stub is no automatic grant, even on an exact
                        // model. Require real donor evidence, complete local role and
                        // UID checks, and an inert manifest on every fresh preview.
                        if (ordinary.kind != LocalPackageComponents.Kind.CLEAR) ordinary
                        else if (capability.kind != LocalPackageComponents.Kind.CLEAR) capability
                        else {
                            val stub = LocalPackageComponents.assessPeripheralStub(info, platformPermission)
                            trace.noteAssessment(stub)
                            if (stub.kind == LocalPackageComponents.Kind.HARD_BLOCK) stub
                            else if (exactCapabilityGate || donorFirmwares.isEmpty()) LocalPackageComponents.UNKNOWN
                            else stub
                        }
                    } else if (optionalPlatformFeature && !exactCapabilityGate &&
                        OptionalPlatformFeaturePolicy.supports(packageName, Build.VERSION.SDK_INT)) {
                        if (ordinary.code != TraceCode.PRINT_UNVERIFIED) return ordinary
                        val capability = capability(LocalPackageComponents.assessNearbyCapabilities(info, essentialRolesKnown = true))
                        if (capability.kind != LocalPackageComponents.Kind.CLEAR) capability
                        else OptionalPlatformFeaturePolicy.assessPrint(info, Build.VERSION.SDK_INT,
                            OptionalPlatformFeaturePolicy.readFacts(appContext), permissionInventory) {
                            val binding = packageManager.getPermissionInfo("android.permission.BIND_PRINT_SPOOLER_SERVICE", 0)
                            @Suppress("DEPRECATION")
                            binding.packageName == "android" && binding.protectionLevel and
                                android.content.pm.PermissionInfo.PROTECTION_MASK_BASE == android.content.pm.PermissionInfo.PROTECTION_SIGNATURE
                        }.also { trace.noteAssessment(it) }
                    } else if (exactCapabilityGate) {
                        val capability = capability(LocalPackageComponents.assessNearbyCapabilities(info, essentialRolesKnown = true))
                        if (capability.kind == LocalPackageComponents.Kind.CLEAR) ordinary else capability
                    } else if (donorFirmwares.isEmpty()) ordinary
                    else {
                        val capability = capability(LocalPackageComponents.assessNearbyCapabilities(
                            info, essentialRolesKnown = true))
                        if (capability.kind == LocalPackageComponents.Kind.UNKNOWN ||
                            capability.kind == LocalPackageComponents.Kind.HARD_BLOCK) capability
                        else {
                            val hasReview = ReviewedOptionalDependencyPolicy.recordFor(packageName,
                                ReviewedOptionalDependencies.platform()) != null
                            val local = LocalPackageComponents.resolveNearbyContract(ordinary, hasReview, {
                                ReviewedOptionalDependencies.assess(info, permissionInventory, donorFirmwares, consumerProtected, { name ->
                                    packageManager.getPackageInfo(name, PackageManager.GET_PERMISSIONS or
                                        PackageManager.MATCH_DISABLED_COMPONENTS or signingFlags())
                                }, platformPermission)?.also { trace.note(TraceCode.REVIEW_MATCHED) }
                            }, {
                                LocalPackageComponents.assessNearby(
                                    info, permissionInventory, consumerProtected, platformPermission,
                                    corroboratedFeatureLinks = donorFirmwares.size >= 2,
                                    essentialRolesKnown = true,
                                    uidOwners = packageManager::getPackagesForUid,
                                    declaredPermissionOwner = { permission -> packageManager.getPermissionInfo(permission, 0).packageName },
                                    isEssentialConsumer = { consumer ->
                                        consumer.packageName in roles.tvInputServicePackages.orEmpty() ||
                                            PackageAnalysisPolicy.isTvInputIdentity(consumer.packageName)
                                    }, trace = trace, sdk = Build.VERSION.SDK_INT,
                                    companionApiAbsent = {
                                        // Android 12 added CompanionDeviceService. A fork may backport
                                        // it, so do not waive a real component on the basis of SDK alone.
                                        val absentClass = try {
                                            Class.forName("android.companion.CompanionDeviceService", false, null)
                                            false
                                        } catch (_: ClassNotFoundException) { true }
                                        val absentPermission = try {
                                            packageManager.getPermissionInfo("android.permission.BIND_COMPANION_DEVICE_SERVICE", 0)
                                            false
                                        } catch (_: PackageManager.NameNotFoundException) { true }
                                        absentClass && absentPermission
                                    }
                                )?.also { trace.note(TraceCode.NEARBY_WARNING) }
                            }).also { if (it.code == TraceCode.REVIEW_MISMATCH) trace.noteAssessment(it) }
                            if (capability.kind == LocalPackageComponents.Kind.OPTIONAL_WARNING &&
                                local.kind in setOf(LocalPackageComponents.Kind.CLEAR, LocalPackageComponents.Kind.OPTIONAL_WARNING))
                                LocalPackageComponents.Assessment(LocalPackageComponents.Kind.OPTIONAL_WARNING,
                                    listOfNotNull(local.reason, capability.reason).distinct().joinToString(" "))
                            else local
                        }
                    }
                }
            }
        } catch (_: Exception) {
            observed(TraceCode.DEPENDENCY_QUERY_FAILED, LocalPackageComponents.UNKNOWN)
        }
    }

    private fun isHardProtected(
        packageName: String,
        app: ApplicationInfo,
        packageInfo: PackageInfo,
        roles: ProtectionSnapshot = protectionSnapshot()
    ): Boolean {
        val id = packageName.lowercase()
        if (id == appContext.packageName || PackageAnalysisPolicy.isProtectedPackage(id)) return true
        if (app.uid !in android.os.Process.FIRST_APPLICATION_UID..android.os.Process.LAST_APPLICATION_UID ||
            packageInfo.sharedUserId != null || packageName in roles.dynamicProtectedPackages) return true

        // These platform identities are hard-deny rules, independent of donor profiles.
        val tvInputPackages = roles.tvInputServicePackages.orEmpty()
        return PackageAnalysisPolicy.isHardProtectedMetadata(
            sharedUserId = packageInfo.sharedUserId,
            isPersistent = (app.flags and ApplicationInfo.FLAG_PERSISTENT) != 0,
            providesTvInputService = packageName in tvInputPackages
        )
    }

    private companion object {
        val PACKAGE_NAME = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

        fun expectedUidForAccessMode(mode: PackageOperationPolicy.AccessMode): Int = when (mode) {
            PackageOperationPolicy.AccessMode.LOCAL_ADB_ROOT -> 0
            PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL -> 2000
            else -> -1
        }
    }
}
