package com.rftv.launcher

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PermissionInfo
import android.content.pm.ProviderInfo
import android.content.pm.ServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalDependencyEvidenceAndroidTest {
    private val id = "org.example.candidate"
    private val permission = "$id.OPTIONAL"
    private fun candidate() = PackageInfo().apply {
        packageName = id
        applicationInfo = ApplicationInfo().apply { packageName = id; uid = 12001; enabled = true }
        permissions = arrayOf(PermissionInfo().apply {
            packageName = id; name = permission; protectionLevel = PermissionInfo.PROTECTION_SIGNATURE
        })
    }

    private fun consumer(enabled: Boolean, granted: Boolean, knownFlags: Boolean = true) = PackageInfo().apply {
        packageName = "org.example.consumer"
        applicationInfo = ApplicationInfo().apply { packageName = "org.example.consumer"; uid = 12002; this.enabled = enabled }
        requestedPermissions = arrayOf(permission)
        if (knownFlags) requestedPermissionsFlags = intArrayOf(if (granted) PackageInfo.REQUESTED_PERMISSION_GRANTED else 0)
    }

    private fun evaluate(info: PackageInfo, vararg clients: PackageInfo, critical: Boolean = false) =
        LocalPackageComponents.assess(info, { listOf(info) + clients }, { critical }, { true }).kind

    @Test fun permitsOnlyIndividualWarningForSignatureDeclarationWithoutActiveAuthorizedClient() {
        val info = candidate()
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, evaluate(info))
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, evaluate(info, consumer(true, false)))
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, evaluate(info, consumer(false, true)))
        assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, evaluate(info, consumer(true, true)))
        assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, evaluate(info, consumer(false, true), critical = true))
        assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, evaluate(info, consumer(true, false), critical = true))
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info, consumer(true, false, false)))
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, LocalPackageComponents.assess(info, { emptyList() }, { false }, { true }).kind)
    }

    @Test fun retainsManifestPublicAndPrivilegedBlocks() {
        val info = candidate()
        requireNotNull(info.permissions)[0].protectionLevel = PermissionInfo.PROTECTION_NORMAL
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info))
        requireNotNull(info.permissions)[0].protectionLevel = PermissionInfo.PROTECTION_SIGNATURE or PermissionInfo.PROTECTION_FLAG_PRIVILEGED
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info))
        requireNotNull(info.permissions)[0].protectionLevel = PermissionInfo.PROTECTION_SIGNATURE
        info.providers = arrayOf(ProviderInfo().apply { packageName = id; exported = true })
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info))
        info.providers = null
        info.services = arrayOf(ServiceInfo().apply { packageName = id; exported = true; name = "$id.Exposed" })
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info))
        info.services = null
        info.packageName = "com.android.printspooler"
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info))
    }

    @Test fun preservesStrictGeneratedMarkerAndNamedExternalBlocker() {
        val info = candidate()
        val declared = requireNotNull(info.permissions)[0]
        val live = consumer(false, true)
        declared.protectionLevel = PermissionInfo.PROTECTION_NORMAL
        val normal = LocalPackageComponents.assess(info, { listOf(info, live) }, { false }, { true })
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, normal.kind)
        org.junit.Assert.assertTrue(normal.reason.orEmpty().contains(live.packageName))
        declared.protectionLevel = PermissionInfo.PROTECTION_SIGNATURE
        declared.name = "$id.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        info.requestedPermissions = arrayOf(declared.name)
        assertEquals(LocalPackageComponents.Kind.CLEAR, evaluate(info))
        live.requestedPermissions = info.requestedPermissions
        assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, evaluate(info, live))
        declared.name = "com.example.CUSTOM"
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info))
    }
}
