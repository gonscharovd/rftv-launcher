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

    @Suppress("DEPRECATION")
    @Test fun printContractRequiresAbsentFeatureExactManifestAndNoClients() {
        val id = OptionalPlatformFeaturePolicy.PRINT
        val bind = "android.permission.BIND_PRINT_SPOOLER_SERVICE"
        val declared = arrayOf("$id.permission.ACCESS_ALL_PRINT_JOBS", "android.permission.START_PRINT_SERVICE_CONFIG_ACTIVITY")
        val info = PackageInfo().apply {
            packageName = id; versionCode = 28
            applicationInfo = ApplicationInfo().apply { packageName = id; uid = 12001; enabled = true
                flags = ApplicationInfo.FLAG_SYSTEM; sourceDir = "/system/app/PrintSpooler/PrintSpooler.apk" }
            permissions = declared.map { p -> PermissionInfo().apply { packageName = id; name = p
                protectionLevel = PermissionInfo.PROTECTION_SIGNATURE } }.toTypedArray()
            requestedPermissions = declared + arrayOf("android.permission.WAKE_LOCK", "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION", "android.permission.READ_PRINT_SERVICES", "android.permission.READ_PRINT_SERVICE_RECOMMENDATIONS")
            requestedPermissionsFlags = IntArray(requireNotNull(requestedPermissions).size) { PackageInfo.REQUESTED_PERMISSION_GRANTED }
            services = arrayOf(ServiceInfo().apply { packageName = id; name = "$id.model.PrintSpoolerService"; exported = true; permission = bind },
                ServiceInfo().apply { packageName = id; name = "$id.renderer.PdfManipulationService"; exported = false; flags = ServiceInfo.FLAG_ISOLATED_PROCESS })
            activities = arrayOf(android.content.pm.ActivityInfo().apply { packageName = id; name = "$id.ui.PrintActivity"; exported = true; permission = bind },
                android.content.pm.ActivityInfo().apply { packageName = id; name = "$id.ui.SelectPrinterActivity" },
                android.content.pm.ActivityInfo().apply { packageName = id; name = "$id.ui.AddPrinterActivity" })
            receivers = arrayOf(android.content.pm.ActivityInfo().apply { packageName = id; name = "$id.model.NotificationController\$NotificationBroadcastReceiver" })
        }
        val proof = OptionalPlatformFeaturePolicy.FeatureFacts(true, true, true, true)
        fun check(facts: OptionalPlatformFeaturePolicy.FeatureFacts? = proof, inventory: List<PackageInfo> = listOf(info), permission: Boolean = true, sdk: Int = 28) =
            OptionalPlatformFeaturePolicy.assessPrint(info, sdk, facts, { inventory }, { permission }).kind
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, check())
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, check(null))
        for (f in listOf(proof.copy(featureAbsent = false), proof.copy(advertisedAbsent = false),
            proof.copy(noPrintServices = false), proof.copy(noEnabledPrintServices = false)))
            assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, check(f))
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, check(permission = false))
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, check(inventory = emptyList()))
        val consumer = PackageInfo().apply { packageName = "org.example.consumer"; applicationInfo = ApplicationInfo().apply { uid = 12002 }
            requestedPermissions = arrayOf(declared[0]) }
        assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, check(inventory = listOf(info, consumer)))
        info.providers = arrayOf(ProviderInfo().apply { packageName = id; exported = true })
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, check())
        info.providers = null
        requireNotNull(info.services)[0].permission = "android.permission.BIND_INPUT_METHOD"
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, check())
        requireNotNull(info.services)[0].permission = bind
        info.versionCode = 30
        info.requestedPermissions = requireNotNull(info.requestedPermissions) + "android.permission.QUERY_ALL_PACKAGES"
        info.requestedPermissionsFlags = requireNotNull(info.requestedPermissionsFlags) + PackageInfo.REQUESTED_PERMISSION_GRANTED
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, check(sdk = 30))
    }

    @Test fun peripheralStubRequiresInertManifestAcrossVendors() {
        for (packageId in listOf("ru.sberdevices.gamepad.service", "org.another.joystick.helper")) {
            val info = PackageInfo().apply {
                packageName = packageId
                applicationInfo = ApplicationInfo().apply { packageName = packageId; uid = 12001 }
                receivers = arrayOf(android.content.pm.ActivityInfo().apply {
                    packageName = packageId; this.name = "androidx.profileinstaller.ProfileInstallReceiver"
                    permission = "android.permission.DUMP"; exported = true
                })
            }
            assertEquals(false, PackageAnalysisPolicy.isProtectedPackage(packageId))
            assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, LocalPackageComponents.assessPeripheralStub(info) { true }.kind)
            assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, LocalPackageComponents.assessPeripheralStub(info) { false }.kind)
            info.services = arrayOf(ServiceInfo().apply { packageName = packageId; this.name = "$packageId.InputService" })
            assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, LocalPackageComponents.assessPeripheralStub(info) { true }.kind)
            info.services = null
            info.providers = arrayOf(ProviderInfo().apply { packageName = packageId; exported = true })
            assertEquals(LocalPackageComponents.Kind.HARD_BLOCK, LocalPackageComponents.assessPeripheralStub(info) { true }.kind)
        }
        assertEquals(true, PackageAnalysisPolicy.isProtectedPackage("com.android.inputdevices"))
        assertEquals(true, PackageAnalysisPolicy.isProtectedPackage("com.google.android.tv.remote.service"))
    }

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

    @Test fun essentialBinderRoleIsHardBlockNotJustUnknownEvidence() {
        val info = candidate()
        for (binding in listOf("BIND_TV_INPUT", "BIND_INPUT_METHOD", "BIND_ACCESSIBILITY_SERVICE", "BIND_VPN_SERVICE", "BIND_DEVICE_ADMIN")) {
            info.services = arrayOf(ServiceInfo().apply {
                packageName = id; name = "$id.Essential"; exported = true
                permission = "android.permission.$binding"
            })
            assertEquals(binding, LocalPackageComponents.Kind.HARD_BLOCK, evaluate(info))
            assertEquals(null, LocalPackageComponents.assessNearby(info, { listOf(info) }, { false }, { true }))
        }
        // Ordinary unverified services still fail closed but are not called an essential role.
        info.services = arrayOf(ServiceInfo().apply { packageName = id; name = "$id.Ordinary"; exported = true })
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, evaluate(info))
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

    @Test fun nearbyDonorSupportsOrdinaryFeatureWarningButNeverCoreInterfaces() {
        val info = candidate()
        val declaration = requireNotNull(info.permissions)[0]
        declaration.protectionLevel = PermissionInfo.PROTECTION_NORMAL
        val client = consumer(true, true)
        fun nearby(vararg apps: PackageInfo, critical: Boolean = false) =
            LocalPackageComponents.assessNearby(info, { listOf(info) + apps }, { critical }, { true })
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, nearby(client)?.kind)
        assertEquals(null, nearby(client, critical = true))
        assertEquals(null, nearby(consumer(true, true, false)))
        info.providers = arrayOf(ProviderInfo().apply {
            packageName = id; name = "$id.Provider"; authority = "$id.provider"; exported = true
            readPermission = permission
        })
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, nearby(client)?.kind)
        info.services = arrayOf(ServiceInfo().apply {
            packageName = id; name = "$id.CoreService"; exported = true
            permission = "android.permission.BIND_TV_INPUT"
        })
        assertEquals(null, nearby(client))
        info.services = null
        info.requestedPermissions = arrayOf("android.permission.WRITE_SECURE_SETTINGS")
        info.requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        assertEquals(null, nearby(client))
    }

    @Test fun corroboratedVendorFeatureToProtectedClientIsWarningOnlyWithCompleteUidIdentity() {
        val info = candidate()
        val client = consumer(true, true).apply { applicationInfo!!.uid = 1000 }
        val sibling = PackageInfo().apply {
            packageName = "org.example.platform"; applicationInfo = ApplicationInfo().apply {
                packageName = "org.example.platform"; uid = 1000; enabled = true
            }
        }
        fun assess(corroborated: Boolean = true, roles: Boolean = true,
                   owners: Array<String>? = arrayOf(client.packageName, sibling.packageName),
                   essential: Boolean = false, trace: TraceRecorder? = null) =
            LocalPackageComponents.assessNearby(info, { listOf(info, client, sibling) }, { true }, { true },
                corroboratedFeatureLinks = corroborated, essentialRolesKnown = roles, uidOwners = { owners }, isEssentialConsumer = { essential }, trace = trace)
        val warning = assess()
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, warning?.kind)
        org.junit.Assert.assertTrue(warning?.reason.orEmpty().contains(client.packageName))
        assertEquals(null, assess(corroborated = false))
        assertEquals(null, assess(roles = false))
        assertEquals(null, assess(owners = null))
        assertEquals(null, assess(owners = arrayOf(client.packageName)))
        val blocked = TraceRecorder()
        assertEquals(null, assess(essential = true, trace = blocked))
        assertEquals(setOf(client.packageName), blocked.clients()[TraceCode.ESSENTIAL_CONSUMER])
        val incomplete = TraceRecorder()
        assertEquals(null, assess(owners = null, trace = incomplete))
        assertEquals(setOf(client.packageName), incomplete.clients()[TraceCode.CONSUMER_UID_UNKNOWN])
        info.services = arrayOf(ServiceInfo().apply {
            packageName = id; name = "$id.PlatformService"; exported = true
            permission = "android.permission.BIND_TV_INPUT"
        })
        assertEquals(null, assess())
    }

    @Test fun privilegedCapabilityAloneIsNotMandatoryRoleButCoreControlRemainsBlocked() {
        val info = candidate()
        fun assess(roles: Boolean = true) =
            LocalPackageComponents.assessNearby(info, { listOf(info) }, { false }, { true },
                corroboratedFeatureLinks = true, essentialRolesKnown = roles)
        info.requestedPermissions = arrayOf("android.permission.INSTALL_PACKAGES",
            "android.permission.WRITE_SECURE_SETTINGS")
        info.requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED,
            PackageInfo.REQUESTED_PERMISSION_GRANTED)
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, assess()?.kind)
        assertEquals(null, assess(roles = false))
        info.requestedPermissions = arrayOf("android.permission.TV_INPUT_HARDWARE")
        info.requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        assertEquals(null, assess())
    }

    @Test fun sharedVendorPermissionRequiresAuthoritativeOwnershipAndCorroboration() {
        val info = candidate()
        val declaration = requireNotNull(info.permissions)[0]
        declaration.name = "org.example.permission.FEATURE"
        declaration.protectionLevel = PermissionInfo.PROTECTION_DANGEROUS
        val client = consumer(true, true).apply { requestedPermissions = arrayOf(declaration.name) }
        fun assess(owner: String? = id, corroborated: Boolean = true) =
            LocalPackageComponents.assessNearby(info, { listOf(info, client) }, { false }, { true },
                corroboratedFeatureLinks = corroborated, essentialRolesKnown = true,
                declaredPermissionOwner = { owner })
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, assess()?.kind)
        assertEquals(null, assess(owner = null))
        assertEquals(null, assess(owner = "org.example.other"))
        assertEquals(null, assess(corroborated = false))
        declaration.name = "com.unrelated.permission.FEATURE"
        assertEquals(null, assess())
    }

    @Test fun legacyCompanionAndMeasurementLibrariesAreNotEssentialTvServices() {
        // Model the observed library combination, independently of OEM/package names.
        for (packageId in listOf("org.example.smarthome", "org.another.home.control")) {
            val info = PackageInfo().apply {
                packageName = packageId
                applicationInfo = ApplicationInfo().apply { packageName = packageId; uid = 12001; enabled = true }
                val marker = "$packageId.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
                permissions = arrayOf(PermissionInfo().apply {
                    packageName = packageId; name = marker; protectionLevel = PermissionInfo.PROTECTION_SIGNATURE
                })
                requestedPermissions = arrayOf(marker)
                requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
                providers = arrayOf(ProviderInfo().apply {
                    packageName = packageId; name = "$packageId.Provider"; authority = "$packageId.provider"
                    exported = true
                })
                services = arrayOf(ServiceInfo().apply {
                    packageName = packageId; name = "com.google.android.gms.measurement.AppMeasurementJobService"
                    permission = "android.permission.BIND_JOB_SERVICE"; exported = false
                }, ServiceInfo().apply {
                    packageName = packageId; name = "com.thingclips.smart.android.common.cdmbluetooth.CdmBleCompanionService"
                    permission = "android.permission.BIND_COMPANION_DEVICE_SERVICE"; exported = true
                })
            }
            fun nearby(sdk: Int = 28, absent: Boolean = true, platform: Boolean = true,
                       roles: Boolean = true) = LocalPackageComponents.assessNearby(info, { listOf(info) },
                { false }, { platform }, essentialRolesKnown = roles, sdk = sdk,
                companionApiAbsent = { absent })?.kind
            assertEquals(LocalPackageComponents.Kind.UNKNOWN,
                LocalPackageComponents.assess(info, { listOf(info) }, { false }, { true }).kind)
            assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, nearby())
            assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING, nearby(sdk = 30))
            assertEquals(null, nearby(sdk = 31))
            assertEquals(null, nearby(absent = false))
            assertEquals(null, nearby(platform = false))
            assertEquals(null, nearby(roles = false))
            val jobs = requireNotNull(info.services)
            jobs[0].exported = true
            assertEquals(null, nearby())
            jobs[0].exported = false
            jobs[1].flags = ServiceInfo.FLAG_EXTERNAL_SERVICE
            assertEquals(null, nearby())
            jobs[1].flags = 0
            jobs[1].permission = "android.permission.BIND_TV_INPUT"
            assertEquals(null, nearby())
            jobs[1].permission = "android.permission.BIND_COMPANION_DEVICE_SERVICE"
            jobs[1].name = "$packageId.UnknownService"
            assertEquals(null, nearby())
        }
    }

    @Test fun nearbyCapabilityGateAppliesEvenToOrdinaryClearManifest() {
        val info = candidate().apply { permissions = null }
        assertEquals(LocalPackageComponents.Kind.CLEAR, evaluate(info))
        assertEquals(LocalPackageComponents.Kind.CLEAR,
            LocalPackageComponents.assessNearbyCapabilities(info, true).kind)
        info.requestedPermissions = arrayOf("android.permission.TV_INPUT_HARDWARE")
        info.requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        assertEquals(LocalPackageComponents.Kind.CLEAR, evaluate(info))
        assertEquals(LocalPackageComponents.Kind.HARD_BLOCK,
            LocalPackageComponents.assessNearbyCapabilities(info, true).kind)
        info.requestedPermissions = arrayOf("android.permission.WRITE_SECURE_SETTINGS")
        assertEquals(LocalPackageComponents.Kind.UNKNOWN,
            LocalPackageComponents.assessNearbyCapabilities(info, false).kind)
        assertEquals(LocalPackageComponents.Kind.OPTIONAL_WARNING,
            LocalPackageComponents.assessNearbyCapabilities(info, true).kind)
    }
}
