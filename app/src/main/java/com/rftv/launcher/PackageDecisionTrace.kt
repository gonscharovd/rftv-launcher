package com.rftv.launcher

/** Stable identifiers, not translated UI messages. Changes to their meaning require a schema bump. */
internal enum class TraceSource(val stage: String) {
    ReferenceDatabase("catalogue"), ManualPackageEvidence("compatibility"), ExactCatalogueProfilePolicy("compatibility"),
    PackageManager("installed"), UidOwners("uid"), ProtectionSnapshot("roles"),
    PackageAnalysisPolicy("protection"), LocalAdbShellBridge("protection"), TrafficLight("protection"),
    LocalPackageComponents("dependency"), ReviewedOptionalDependencies("dependency"),
    GrantedCapabilities("capability"), AdbSession("access"), OperationStore("operation"),
    PackageOperationPolicy("operation"), Preview("operation")
}

internal enum class TraceCode(val source: TraceSource) {
    RAW_MATCH(TraceSource.ReferenceDatabase), NO_RAW_MATCH(TraceSource.ReferenceDatabase),
    HIGH_RISK(TraceSource.ReferenceDatabase), RELATED_KEEP(TraceSource.ReferenceDatabase),
    EXACT_KEEP(TraceSource.ReferenceDatabase), KEEP_IF_USED(TraceSource.ReferenceDatabase),
    SPARSE_PRIMARY(TraceSource.ManualPackageEvidence),
    DONOR_ELIGIBLE(TraceSource.ManualPackageEvidence), NO_COMPATIBLE_OBSERVATION(TraceSource.ManualPackageEvidence),
    OWNER_LIST_ONLY(TraceSource.ManualPackageEvidence), REBOOT_UNCONFIRMED(TraceSource.ManualPackageEvidence),
    EXACT_CANDIDATE(TraceSource.ExactCatalogueProfilePolicy), NO_EXACT_CANDIDATE(TraceSource.ExactCatalogueProfilePolicy),
    EXACT_VERIFIED(TraceSource.ExactCatalogueProfilePolicy),
    STRICT_CLEAR(TraceSource.LocalPackageComponents), STRICT_WARNING(TraceSource.LocalPackageComponents),
    STRICT_HARD(TraceSource.LocalPackageComponents), STRICT_UNKNOWN(TraceSource.LocalPackageComponents),
    SYSTEM_APP(TraceSource.PackageManager), USER_APP(TraceSource.PackageManager),
    DISABLED(TraceSource.PackageManager), SUSPENDED(TraceSource.PackageManager),
    PERSISTENT(TraceSource.PackageManager), PACKAGE_UNREADABLE(TraceSource.PackageManager),
    APP_UNREADABLE(TraceSource.PackageManager), STATE_UNREADABLE(TraceSource.PackageManager),
    METADATA_MISMATCH(TraceSource.PackageManager), IDENTITY_UNVERIFIED(TraceSource.PackageManager),
    NON_APPLICATION_UID(TraceSource.UidOwners), SHARED_USER_ID(TraceSource.UidOwners),
    UID_MULTIPLE_OWNERS(TraceSource.UidOwners), UID_OWNERS_UNKNOWN(TraceSource.UidOwners),
    UID_SINGLE_OWNER(TraceSource.UidOwners),
    HOME(TraceSource.ProtectionSnapshot), SETTINGS(TraceSource.ProtectionSnapshot),
    IME(TraceSource.ProtectionSnapshot), SCREENSAVER(TraceSource.ProtectionSnapshot),
    INSTALLER(TraceSource.ProtectionSnapshot), VERIFIER(TraceSource.ProtectionSnapshot),
    AUTHENTICATOR(TraceSource.ProtectionSnapshot), VPN(TraceSource.ProtectionSnapshot),
    TV_INPUT(TraceSource.ProtectionSnapshot), TV_VIEWER(TraceSource.ProtectionSnapshot), ACTIVE_ADMIN(TraceSource.ProtectionSnapshot),
    ACCESSIBILITY(TraceSource.ProtectionSnapshot), DYNAMIC_ROLE(TraceSource.ProtectionSnapshot),
    ROLES_INCOMPLETE(TraceSource.ProtectionSnapshot), TV_INPUT_QUERY_FAILED(TraceSource.ProtectionSnapshot),
    ADMIN_QUERY_UNAVAILABLE(TraceSource.ProtectionSnapshot),
    EXACT_PROTECTED_ID(TraceSource.PackageAnalysisPolicy), PROTECTED_PREFIX(TraceSource.PackageAnalysisPolicy),
    BRIDGE_DENY(TraceSource.LocalAdbShellBridge),
    NETWORK_NAME(TraceSource.TrafficLight), BLUETOOTH_NAME(TraceSource.TrafficLight),
    REMOTE_INPUT_NAME(TraceSource.TrafficLight), IME_NAME(TraceSource.TrafficLight),
    PROTECTED(TraceSource.TrafficLight),
    DEPENDENCY_SKIPPED(TraceSource.LocalPackageComponents), DEPENDENCY_UNKNOWN(TraceSource.LocalPackageComponents),
    DEPENDENCY_HARD(TraceSource.LocalPackageComponents), DEPENDENCY_CLEAR(TraceSource.LocalPackageComponents),
    INDIVIDUAL_WARNING(TraceSource.LocalPackageComponents), BINDER_ROLE(TraceSource.LocalPackageComponents),
    PRINT_UNVERIFIED(TraceSource.LocalPackageComponents), OPTIONAL_PLATFORM_FEATURE(TraceSource.LocalPackageComponents), INVENTORY_INCOMPLETE(TraceSource.LocalPackageComponents),
    MARKER_CONSUMER(TraceSource.LocalPackageComponents), MARKER_UNKNOWN(TraceSource.LocalPackageComponents),
    PERMISSION_CONTRACT(TraceSource.LocalPackageComponents), PROTECTED_CONSUMER(TraceSource.LocalPackageComponents),
    ACTIVE_GRANT(TraceSource.LocalPackageComponents), EXPORTED_PROVIDER(TraceSource.LocalPackageComponents),
    EXTERNAL_SERVICE(TraceSource.LocalPackageComponents), GRANTS_UNKNOWN(TraceSource.LocalPackageComponents),
    OPTIONAL_CONTRACT(TraceSource.LocalPackageComponents), NEARBY_WARNING(TraceSource.LocalPackageComponents),
    ESSENTIAL_CONSUMER(TraceSource.LocalPackageComponents), CONSUMER_UID_UNKNOWN(TraceSource.LocalPackageComponents),
    CORROBORATION_REQUIRED(TraceSource.LocalPackageComponents), DEPENDENCY_QUERY_FAILED(TraceSource.LocalPackageComponents),
    PERIPHERAL_STUB(TraceSource.LocalPackageComponents), PERIPHERAL_UNVERIFIED(TraceSource.LocalPackageComponents),
    REVIEW_MATCHED(TraceSource.ReviewedOptionalDependencies), REVIEW_MISMATCH(TraceSource.ReviewedOptionalDependencies),
    CORE_GRANT(TraceSource.GrantedCapabilities), ROLE_CAPABILITY(TraceSource.GrantedCapabilities),
    CAPABILITIES_CLEAR(TraceSource.GrantedCapabilities), CAPABILITIES_UNKNOWN(TraceSource.GrantedCapabilities),
    ADB_VERIFIED(TraceSource.AdbSession), ADB_UNAVAILABLE(TraceSource.AdbSession), ADB_UID_MISMATCH(TraceSource.AdbSession),
    STORE_UNVERIFIED(TraceSource.OperationStore), SNAPSHOT_UNREADABLE(TraceSource.OperationStore),
    SNAPSHOT_PENDING(TraceSource.OperationStore), RESTORE_ORIGIN_MATCH(TraceSource.OperationStore),
    RESTORE_ORIGIN_MISMATCH(TraceSource.OperationStore), OWN_PACKAGE(TraceSource.Preview),
    UNSUPPORTED_USER(TraceSource.Preview), INVALID_ID(TraceSource.Preview),
    NO_PREVIEW(TraceSource.Preview), MANUAL_ONLY(TraceSource.PackageOperationPolicy),
    UNKNOWN_SETTING(TraceSource.PackageOperationPolicy), NOT_EFFECTIVELY_ENABLED(TraceSource.PackageOperationPolicy),
    DISABLE_ALLOWED(TraceSource.PackageOperationPolicy), DISABLE_DENIED(TraceSource.PackageOperationPolicy)
}

/** Observes the existing checks in execution order. No PackageManager, journal or shell calls. */
internal class TraceRecorder {
    private val codes = linkedSetOf<TraceCode>()
    private var links: MutableMap<TraceCode, MutableSet<String>>? = null
    private var platform: MutableMap<TraceCode, List<String>>? = null
    fun noteAssessment(result: LocalPackageComponents.Assessment) {
        val code = result.code ?: return
        note(code, result.client)
        if (result.platformPermissions.isNotEmpty()) {
            val map = platform ?: linkedMapOf<TraceCode, List<String>>().also { platform = it }
            map[code] = result.platformPermissions
        }
    }
    fun platformPermissions() = platform?.toMap().orEmpty()
    fun note(code: TraceCode, client: String? = null) {
        codes.add(code)
        if (client != null) {
            val map = links ?: linkedMapOf<TraceCode, MutableSet<String>>().also { links = it }
            map.getOrPut(code) { linkedSetOf() }.add(client)
        }
    }
    fun clients(): Map<TraceCode, Set<String>> = links?.mapValues { it.value.toSet() }.orEmpty()
    fun snapshot(): List<TraceCode> = codes.toList()
}

internal data class DecisionTrace(
    val packageId: String,
    val mode: PackageOperationPolicy.Mode,
    val setting: Int?,
    val status: PackageTrafficLightPolicy.Status,
    val canDisable: Boolean,
    val canEnable: Boolean,
    val canRestore: Boolean,
    val checked: Boolean,
    val individualWarning: Boolean,
    val codes: List<TraceCode>,
    val donors: List<Donor> = emptyList(),
    val riskProfile: String? = null,
    val keepProfile: String? = null,
    val clients: Map<TraceCode, Set<String>> = emptyMap(),
    val platformPermissions: Map<TraceCode, List<String>> = emptyMap()
) {
    data class Donor(val profile: String, val basis: MatchBasis, val strength: Strength,
                     val overlap: Int, val total: Int, val vendorMatches: Int?)
    enum class MatchBasis { IDENTITY, SINGLE_FAMILY, COMBINED, MAKER_FOOTPRINT, PRODUCT_REBOOT, OEM_REBOOT, PREFIX_REBOOT, PRODUCT_CODE_REBOOT, PLATFORM_FEATURE_REBOOT, VARIANT_REBOOT, INDEPENDENT_APP, UNSPECIFIED }
    enum class Strength { LIST, OWNER_RUN, REBOOT }

    // This is a review queue only. Even if every item is supplied, it never authorizes a change.
    fun reviewRequirements(): List<String> {
        if (TraceCode.NO_PREVIEW in codes || status != PackageTrafficLightPolicy.Status.RED ||
            codes.none { it == TraceCode.PROTECTED_PREFIX || it == TraceCode.NETWORK_NAME ||
                it == TraceCode.BLUETOOTH_NAME || it == TraceCode.REMOTE_INPUT_NAME || it == TraceCode.IME_NAME })
            return emptyList()
        if (codes.any { it == TraceCode.EXACT_PROTECTED_ID || it == TraceCode.NON_APPLICATION_UID ||
                it == TraceCode.SHARED_USER_ID || it == TraceCode.UID_MULTIPLE_OWNERS ||
                it == TraceCode.PERSISTENT || it == TraceCode.DYNAMIC_ROLE ||
                it == TraceCode.TV_INPUT || it == TraceCode.HIGH_RISK || it == TraceCode.RELATED_KEEP ||
                it == TraceCode.DEPENDENCY_HARD }) return emptyList()
        return buildList {
            if (TraceCode.DONOR_ELIGIBLE !in codes) add("COMPATIBLE_OWNER_EVIDENCE")
            add("VERIFY_OPTIONAL_ROLE_ON_THIS_BUILD")
            if (TraceCode.UID_SINGLE_OWNER !in codes) add("VERIFY_UID_OWNERS_AND_SIGNER")
            if (TraceCode.CAPABILITIES_CLEAR !in codes) add("VERIFY_GRANTED_CAPABILITIES")
            if (TraceCode.DEPENDENCY_CLEAR !in codes) add("VERIFY_FEATURE_CONTRACTS_AND_CLIENTS")
        }
    }

    companion object {
        fun unavailable(id: String, setting: Int?, reason: TraceCode, facts: List<TraceCode> = emptyList()) =
            DecisionTrace(id, PackageOperationPolicy.Mode.MANUAL, setting, PackageTrafficLightPolicy.Status.RED,
                false, false, false, false, false,
                (facts + reason + TraceCode.NO_PREVIEW + TraceCode.DISABLE_DENIED).distinct())
    }
}
