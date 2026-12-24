package com.rftv.launcher

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Process

/** Facts from the already loaded inventory survive a missing preview or a failed journal check. */
internal fun installedTraceFacts(app: ApplicationInfo): List<TraceCode> = buildList {
    val system = app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    add(if (system) TraceCode.SYSTEM_APP else TraceCode.USER_APP)
    if (app.uid !in Process.FIRST_APPLICATION_UID..Process.LAST_APPLICATION_UID) add(TraceCode.NON_APPLICATION_UID)
    if (app.flags and ApplicationInfo.FLAG_PERSISTENT != 0) add(TraceCode.PERSISTENT)
    if (app.flags and ApplicationInfo.FLAG_SUSPENDED != 0) add(TraceCode.SUSPENDED)
    if (!app.enabled) add(TraceCode.NOT_EFFECTIVELY_ENABLED)
    PackageAnalysisPolicy.identityReason(app.packageName)?.let { add(it) }
    if (LocalAdbShellBridge.isHardProtectedPackage(app.packageName)) add(TraceCode.BRIDGE_DENY)
}

/** Output adapter only. The observed facts and booleans have already been decided by the controller. */
internal fun TraceRecorder.finishPreview(
    app: ApplicationInfo, info: PackageInfo, setting: Int, disabled: Boolean, suspended: Boolean,
    roles: TvManagerPackageController.ProtectionSnapshot, mode: PackageOperationPolicy.Mode,
    evidence: ManualPackageEvidence.Assessment, raw: Boolean, exactCandidate: Boolean, exact: Boolean,
    facts: PackageTrafficLightPolicy.Facts, protected: Boolean, needsCheck: Boolean,
    dependency: LocalPackageComponents.Kind, checked: Boolean, warning: Boolean,
    accessVerified: Boolean, accessMode: PackageOperationPolicy.AccessMode, pending: Boolean,
    status: PackageTrafficLightPolicy.Status, disable: Boolean, enable: Boolean, restore: Boolean
): DecisionTrace {
    installedTraceFacts(app).forEach { note(it) }
    if (disabled) note(TraceCode.DISABLED)
    if (suspended) note(TraceCode.SUSPENDED)
    if (PackageOperationPolicy.EnabledSetting.from(setting) == null) note(TraceCode.UNKNOWN_SETTING)
    if (info.sharedUserId != null) note(TraceCode.SHARED_USER_ID)
    if (!roles.dynamicRolesKnown) note(TraceCode.ROLES_INCOMPLETE)
    if (roles.tvInputServicePackages == null) note(TraceCode.TV_INPUT_QUERY_FAILED)
    if (facts.providesTvInputService) note(TraceCode.TV_INPUT)
    if (app.packageName in roles.dynamicProtectedPackages) {
        note(TraceCode.DYNAMIC_ROLE)
        roles.roleEvidence[app.packageName]?.forEach { note(it) }
    }
    if (facts.isNetworkOrConnectivity) note(TraceCode.NETWORK_NAME)
    if (facts.isBluetooth) note(TraceCode.BLUETOOTH_NAME)
    if (facts.isRemoteOrInput) note(TraceCode.REMOTE_INPUT_NAME)
    // isInputMethod also includes every dynamic role in the legacy classifier.
    if (facts.isInputMethod && app.packageName !in roles.dynamicProtectedPackages) note(TraceCode.IME_NAME)
    if (protected) note(TraceCode.PROTECTED)
    note(if (raw) TraceCode.RAW_MATCH else TraceCode.NO_RAW_MATCH)
    if (evidence.riskProfile != null) note(TraceCode.HIGH_RISK)
    if (evidence.keepProfile != null) note(when {
        evidence.conflict -> TraceCode.RELATED_KEEP
        evidence.keepIfUsed -> TraceCode.KEEP_IF_USED
        else -> TraceCode.EXACT_KEEP
    })
    if (evidence.eligible) note(TraceCode.DONOR_ELIGIBLE)
    if (evidence.sparsePrimary) note(TraceCode.SPARSE_PRIMARY)
    if (evidence.observations.isEmpty()) note(TraceCode.NO_COMPATIBLE_OBSERVATION)
    if (evidence.onlyOwnerRun) note(TraceCode.REBOOT_UNCONFIRMED)
    if (evidence.onlyOwnerRun && evidence.observations.none { it.ownerRunConfirmed }) note(TraceCode.OWNER_LIST_ONLY)
    note(if (exactCandidate) TraceCode.EXACT_CANDIDATE else TraceCode.NO_EXACT_CANDIDATE)
    if (exact) note(TraceCode.EXACT_VERIFIED)
    if (!needsCheck || (facts.isCriticalOemOrSoc && dependency == LocalPackageComponents.Kind.UNKNOWN))
        note(TraceCode.DEPENDENCY_SKIPPED)
    else note(when (dependency) {
        LocalPackageComponents.Kind.HARD_BLOCK -> TraceCode.DEPENDENCY_HARD
        LocalPackageComponents.Kind.UNKNOWN -> TraceCode.DEPENDENCY_UNKNOWN
        LocalPackageComponents.Kind.CLEAR -> TraceCode.DEPENDENCY_CLEAR
        LocalPackageComponents.Kind.OPTIONAL_WARNING -> TraceCode.OPTIONAL_CONTRACT
    })
    if (warning) note(TraceCode.INDIVIDUAL_WARNING)
    if (status == PackageTrafficLightPolicy.Status.YELLOW) note(TraceCode.MANUAL_ONLY)
    if (pending) note(TraceCode.SNAPSHOT_PENDING)
    note(when {
        accessVerified -> TraceCode.ADB_VERIFIED
        accessMode == PackageOperationPolicy.AccessMode.NONE -> TraceCode.ADB_UNAVAILABLE
        else -> TraceCode.ADB_UID_MISMATCH
    })
    note(if (disable) TraceCode.DISABLE_ALLOWED else TraceCode.DISABLE_DENIED)
    val donors = evidence.observations.map {
        DecisionTrace.Donor(it.profileId, it.basis, when {
            it.rebootChecked -> DecisionTrace.Strength.REBOOT
            it.ownerRunConfirmed -> DecisionTrace.Strength.OWNER_RUN
            else -> DecisionTrace.Strength.LIST
        }, it.overlap, it.total, it.vendorMatches)
    }
    return DecisionTrace(app.packageName, mode, setting, status, disable, enable, restore, checked,
        warning, snapshot(), donors, evidence.riskProfile, evidence.keepProfile, clients(), platformPermissions())
}
