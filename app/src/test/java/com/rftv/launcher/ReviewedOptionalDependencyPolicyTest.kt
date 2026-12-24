package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewedOptionalDependencyPolicyTest {
    private val platform = ReviewedOptionalDependencyPolicy.Platform(
        "MediaTek/m7332_eu/m7332_eu:9/PPR2.180905.006.A1/tuz_starosfw_jenkins06181502:user/release-keys",
        "TVOS-04.16.031.01.12", 28, "SaluteTV", "m7332_eu")
    private val record = requireNotNull(ReviewedOptionalDependencyPolicy.recordFor("ru.sberdevices.survey", platform))
    private val evidence = ReviewedOptionalDependencyPolicy.Evidence(platform, record.candidate,
        record.consumers, record.consumerIdentities, record.declarations, record.externalComponents,
        record.donorFirmwares, true, true)

    @Test fun exactRecordOnly() {
        assertTrue(ReviewedOptionalDependencyPolicy.matches(record, evidence))
        assertNull(ReviewedOptionalDependencyPolicy.recordFor("ru.sberdevices.videos", platform))
        assertNull(ReviewedOptionalDependencyPolicy.recordFor(record.candidate.packageName, platform.copy(sdk = 30)))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(platform = platform.copy(incremental = "other"))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record.copy(version = 2), evidence))
    }

    @Test fun changesToIdentityOrProofFailClosedIncludingFreshRecheck() {
        assertTrue(ReviewedOptionalDependencyPolicy.matches(record, evidence))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(candidate = record.candidate.copy(versionCode = 10503))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(candidate = record.candidate.copy(apkSha256 = "0".repeat(64)))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(candidate = record.candidate.copy(signerSha256 = setOf("0".repeat(64))))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(candidate = record.candidate.copy(apkBytes = 1))))
        val consumer = evidence.consumerIdentities.single()
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(consumerIdentities = setOf(consumer.copy(apkSha256 = "")))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(consumerIdentities = setOf(consumer.copy(versionCode = 999)))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(consumerIdentities = setOf(consumer.copy(signerSha256 = emptySet())))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(currentRolesSafe = false)))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(inventoryComplete = false)))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(donorFirmwares = emptySet())))
    }

    @Test fun extraPermissionConsumerOrExportFailsClosed() {
        val client = record.consumers.single()
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(consumers = record.consumers + client.copy(packageName = "com.android.systemui"))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(consumers = setOf(client.copy(granted = false)))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(consumers = setOf(client.copy(enabled = false)))))
        val item = record.externalComponents.first()
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(externalComponents = record.externalComponents - item)))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(externalComponents = record.externalComponents + ReviewedOptionalDependencyPolicy.Component("provider", "ExtraProvider"))))
        assertFalse(ReviewedOptionalDependencyPolicy.matches(record, evidence.copy(declarations = record.declarations + ReviewedOptionalDependencyPolicy.Declaration("other.permission", record.candidate.packageName, 0))))
    }
}
