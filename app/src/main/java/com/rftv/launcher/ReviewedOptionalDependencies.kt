package com.rftv.launcher

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Runtime verifier for the static local review records; no network or writes. */
internal object ReviewedOptionalDependencies {
    fun platform() = ReviewedOptionalDependencyPolicy.Platform(
        Build.FINGERPRINT, Build.VERSION.INCREMENTAL, Build.VERSION.SDK_INT, Build.MODEL, Build.BOARD
    )

    @Suppress("DEPRECATION")
    private fun version(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String>? {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        if (signatures.isNullOrEmpty()) return null
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).hex()
        }.toSet().takeIf { it.size == signatures.size }
    }

    private fun ByteArray.hex() = joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    /**
     * Only hash PM-provided installed base APKs, after cheaply checking expected
     * code/signers/length. Never inspect app data. Reject split APKs and any
     * identity/file change during hashing. At most the two audited APKs are read
     * for a matching record; each mutation starts a fresh preview.
     */
    private fun verifyIdentity(
        info: PackageInfo, expected: ReviewedOptionalDependencyPolicy.Identity,
        freshLookup: (String) -> PackageInfo
    ): ReviewedOptionalDependencyPolicy.Identity? {
        val app = info.applicationInfo ?: return null
        val source = app.sourceDir ?: return null
        if (info.packageName != expected.packageName || version(info) != expected.versionCode ||
            signers(info) != expected.signerSha256 || !app.splitSourceDirs.isNullOrEmpty() ||
            !info.splitNames.isNullOrEmpty() || info.firstInstallTime <= 0L || info.lastUpdateTime <= 0L) return null
        val file = File(source)
        if (!file.isFile || file.length() != expected.apkBytes || !file.canRead()) return null
        val modified = file.lastModified()
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        file.inputStream().buffered().use { stream ->
            val bytes = ByteArray(64 * 1024)
            while (true) {
                val n = stream.read(bytes)
                if (n < 0) break
                if (n == 0) return null
                size += n
                if (size > expected.apkBytes) return null
                digest.update(bytes, 0, n)
            }
        }
        if (size != expected.apkBytes || file.length() != size || file.lastModified() != modified ||
            digest.digest().hex() != expected.apkSha256) return null
        val fresh = freshLookup(info.packageName)
        val freshApp = fresh.applicationInfo ?: return null
        if (fresh.packageName != info.packageName || version(fresh) != version(info) ||
            signers(fresh) != expected.signerSha256 || fresh.firstInstallTime != info.firstInstallTime ||
            fresh.lastUpdateTime != info.lastUpdateTime || freshApp.sourceDir != source ||
            !freshApp.splitSourceDirs.isNullOrEmpty() || !fresh.splitNames.isNullOrEmpty() ||
            freshApp.uid != app.uid || freshApp.enabled != app.enabled || freshApp.flags != app.flags ||
            fresh.sharedUserId != info.sharedUserId ||
            !fresh.requestedPermissions.orEmpty().contentEquals(info.requestedPermissions.orEmpty()) ||
            !(fresh.requestedPermissionsFlags ?: intArrayOf()).contentEquals(info.requestedPermissionsFlags ?: intArrayOf()) ||
            file.length() != size || file.lastModified() != modified) return null
        return expected
    }

    @Suppress("DEPRECATION")
    private fun declarations(info: PackageInfo): Set<ReviewedOptionalDependencyPolicy.Declaration>? {
        val raw = info.permissions ?: return null
        return raw.map {
            ReviewedOptionalDependencyPolicy.Declaration(it.name, it.packageName, it.protectionLevel)
        }.toSet().takeIf { it.size == raw.size }
    }

    private fun consumers(
        candidate: PackageInfo, inventory: List<PackageInfo>, names: Set<String>
    ): Set<ReviewedOptionalDependencyPolicy.Consumer>? {
        if (inventory.map { it.packageName }.distinct().size != inventory.size ||
            inventory.none { it.packageName == candidate.packageName }) return null
        val edges = mutableSetOf<ReviewedOptionalDependencyPolicy.Consumer>()
        for (consumer in inventory) {
            if (consumer.packageName == candidate.packageName) continue
            val app = consumer.applicationInfo ?: return null
            val requests = consumer.requestedPermissions.orEmpty()
            val matches = requests.indices.filter { requests[it] in names }
            if (matches.isEmpty()) continue
            val flags = consumer.requestedPermissionsFlags ?: return null
            if (flags.size != requests.size || matches.map { requests[it] }.distinct().size != matches.size) return null
            for (i in matches) {
                edges += ReviewedOptionalDependencyPolicy.Consumer(consumer.packageName, requests[i],
                    flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0, app.enabled)
            }
        }
        return edges
    }

    private fun components(info: PackageInfo, isPlatformPermission: (String) -> Boolean):
        Set<ReviewedOptionalDependencyPolicy.Component>? {
        val providers = info.providers ?: return null
        val services = info.services ?: return null
        val receivers = info.receivers ?: return null
        val activities = info.activities ?: return null
        val result = mutableListOf<ReviewedOptionalDependencyPolicy.Component>()
        for (item in providers) {
            if (item.packageName != info.packageName) return null
            if (item.exported) result += ReviewedOptionalDependencyPolicy.Component(
                "provider", item.name, authority = item.authority,
                readPermission = item.readPermission, writePermission = item.writePermission)
        }
        for (item in services) {
            if (item.packageName != info.packageName) return null
            if (item.exported || item.permission?.startsWith("android.permission.BIND_") == true) {
                if (item.permission?.startsWith("android.permission.BIND_") == true &&
                    !isPlatformPermission(item.permission)) return null
                result += ReviewedOptionalDependencyPolicy.Component("service", item.name, item.permission,
                    unsafeServiceFlags = item.flags and (ServiceInfo.FLAG_ISOLATED_PROCESS or ServiceInfo.FLAG_EXTERNAL_SERVICE))
            }
        }
        for (item in receivers) {
            if (item.packageName != info.packageName) return null
            if (item.exported) {
                if (item.permission == "android.permission.DUMP" && !isPlatformPermission(item.permission)) return null
                result += ReviewedOptionalDependencyPolicy.Component("receiver", item.name, item.permission)
            }
        }
        for (item in activities) {
            if (item.packageName != info.packageName) return null
            if (item.exported) result += ReviewedOptionalDependencyPolicy.Component(
                "activity", item.name, item.permission, targetActivity = item.targetActivity)
        }
        return result.toSet().takeIf { it.size == result.size }
    }

    /**
     * A record is considered only after the controller has passed all hard
     * identity/role guards, verified credible foreign donors and collected
     * complete current-user package / application inventories.
     */
    fun assess(
        info: PackageInfo,
        inventory: () -> List<PackageInfo>,
        donorFirmwares: Set<String>,
        isProtectedConsumer: (PackageInfo) -> Boolean,
        freshLookup: (String) -> PackageInfo,
        isPlatformPermission: (String) -> Boolean
    ): LocalPackageComponents.Assessment? {
        return try {
        val platform = platform()
        val record = ReviewedOptionalDependencyPolicy.recordFor(info.packageName, platform) ?: return null
        if (!donorFirmwares.containsAll(record.donorFirmwares)) return null
        val declared = declarations(info) ?: return null
        if (declared != record.declarations) return null
        val exposed = components(info, isPlatformPermission) ?: return null
        if (exposed != record.externalComponents) return null
        val names = declared.map { it.name }.toSet()
        val packages = inventory()
        val app = info.applicationInfo ?: return null
        val indexedCandidate = packages.singleOrNull { it.packageName == info.packageName } ?: return null
        if (indexedCandidate.applicationInfo?.uid != app.uid ||
            indexedCandidate.applicationInfo?.enabled != app.enabled ||
            version(indexedCandidate) != version(info)) return null
        val edges = consumers(info, packages, names) ?: return null
        if (edges != record.consumers) return null
        val candidateIdentity = verifyIdentity(info, record.candidate, freshLookup) ?: return null
        val consumerIdentities = mutableSetOf<ReviewedOptionalDependencyPolicy.Identity>()
        for (expected in record.consumerIdentities) {
            val indexed = packages.singleOrNull { it.packageName == expected.packageName } ?: return null
            val current = freshLookup(expected.packageName)
            val currentApp = current.applicationInfo ?: return null
            val indexedApp = indexed.applicationInfo ?: return null
            if (isProtectedConsumer(current) || currentApp.uid != indexedApp.uid ||
                currentApp.enabled != indexedApp.enabled || version(current) != version(indexed) ||
                consumers(info, listOf(info, current), names) != edges.filter { it.packageName == expected.packageName }.toSet()) return null
            consumerIdentities += verifyIdentity(current, expected, freshLookup) ?: return null
        }
        if (ReviewedOptionalDependencyPolicy.matches(record, ReviewedOptionalDependencyPolicy.Evidence(
                platform, candidateIdentity, edges, consumerIdentities, declared, exposed, donorFirmwares,
                currentRolesSafe = true, inventoryComplete = true)))
            LocalPackageComponents.Assessment(LocalPackageComponents.Kind.OPTIONAL_WARNING, record.warning)
        else null
        } catch (_: Exception) { null }
    }
}
