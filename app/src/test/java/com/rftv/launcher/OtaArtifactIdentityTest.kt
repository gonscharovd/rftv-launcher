package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class OtaArtifactIdentityTest {
    private val digest = "a".repeat(64)
    private val identity = OtaArtifactIdentity("v0.9.29", digest, 12_000_000L)

    @Test fun metadataLimitCountsBytesAndClosesOversizedBodies() {
        val text = "Обновление"
        assertEquals(text, OtaArtifactIdentity.readReleaseMetadata(text.byteInputStream()))
        val limit = OtaArtifactIdentity.MAX_METADATA_BYTES
        assertEquals(limit, OtaArtifactIdentity.readReleaseMetadata(ByteArray(limit).inputStream()).length)
        var closed = false
        val oversized = object : java.io.ByteArrayInputStream(ByteArray(limit + 1)) {
            override fun close() { closed = true }
        }
        assertTrue(runCatching { OtaArtifactIdentity.readReleaseMetadata(oversized) }.exceptionOrNull() is IllegalStateException)
        assertTrue(closed)
    }

    @Test fun exactArtifactIsRequiredEvenAfterPermissionRoundTrip() {
        assertTrue(identity.matchesFile(12_000_000L, digest))
        assertFalse(identity.matchesFile(12_000_001L, digest))
        assertFalse(identity.matchesFile(12_000_000L, "b".repeat(64)))
        assertTrue(identity.matchesVersion("0.9.29"))
        assertFalse(identity.matchesVersion("0.9.30"))
        assertFalse(identity.matchesVersion(null))
    }

    @Test fun missingOrMalformedIdentityFailsClosed() {
        assertTrue(runCatching { OtaArtifactIdentity("", digest, 12_000_000L) }.isFailure)
        assertTrue(runCatching { OtaArtifactIdentity("v0.9.29-rc1", digest, 12_000_000L) }.isFailure)
        assertTrue(runCatching { OtaArtifactIdentity("v0.9.29", "", 12_000_000L) }.isFailure)
        assertTrue(runCatching { OtaArtifactIdentity("v0.9.29", digest, 0) }.isFailure)
        assertTrue(runCatching { OtaArtifactIdentity("v0.9.29", digest, 251L * 1024L * 1024L) }.isFailure)
    }

    @Test fun abiUsesActualDeviceRatherThanHardcodedArmV7() {
        assertTrue(OtaArtifactIdentity.supportsDeviceAbi(emptySet(), setOf("arm64-v8a")))
        assertTrue(OtaArtifactIdentity.supportsDeviceAbi(setOf("arm64-v8a"), setOf("arm64-v8a")))
        assertTrue(OtaArtifactIdentity.supportsDeviceAbi(setOf("armeabi-v7a"), setOf("armeabi-v7a")))
        assertFalse(OtaArtifactIdentity.supportsDeviceAbi(setOf("armeabi-v7a"), setOf("arm64-v8a")))
        assertFalse(OtaArtifactIdentity.supportsDeviceAbi(setOf("x86_64"), setOf("armeabi-v7a")))
    }
}
