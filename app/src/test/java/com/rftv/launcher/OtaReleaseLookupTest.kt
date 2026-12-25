package com.rftv.launcher

import java.net.URL
import java.net.UnknownHostException
import org.junit.Assert.*
import org.junit.Test

class OtaReleaseLookupTest {
    @Test fun onlyStableOwnedReleaseRedirectIsAccepted() {
        val base = OtaReleaseLookup.RELEASES
        assertEquals("v0.9.61", OtaReleaseLookup.stableTagFromRedirect("$base/tag/v0.9.61"))
        for (invalid in listOf(null, "$base/tag/v0.9.61-rc1", "$base/tag/v0.9.61?x=1", "$base/tag/../v0.9.61", "https://example.com/tag/v0.9.61")) {
            assertTrue(runCatching { OtaReleaseLookup.stableTagFromRedirect(invalid) }.isFailure)
        }
    }

    @Test fun checksumMustIdentifyTheExpectedFile() {
        val digest = "2".repeat(64)
        assertEquals(digest, OtaReleaseLookup.checksumFromAsset("$digest  app-release.apk\n"))
        assertEquals(digest, OtaReleaseLookup.checksumFromAsset("$digest *app-release.apk"))
        for (invalid in listOf("$digest  wrong.apk", "$digest  app-release.apk\n$digest  app-release.apk", "xyz app-release.apk")) {
            assertTrue(runCatching { OtaReleaseLookup.checksumFromAsset(invalid) }.isFailure)
        }
    }

    @Test fun recoverOnlyTransportErrorsNeverTrustFailures() {
        val dns = UnknownHostException("api.github.com")
        assertTrue(OtaReleaseLookup.isTransportFailure(dns))
        assertTrue(OtaReleaseLookup.isTransportFailure(java.io.IOException(dns)))
        assertTrue(OtaReleaseLookup.message(dns).contains("DNS"))
        assertTrue(OtaReleaseLookup.isTransportFailure(java.net.SocketTimeoutException()))
        assertFalse(OtaReleaseLookup.isTransportFailure(javax.net.ssl.SSLHandshakeException("bad certificate")))
        assertFalse(OtaReleaseLookup.isTransportFailure(IllegalStateException("bad checksum")))
    }

    @Test fun fallbackPinsAllRequestsToOneStableReleaseAndRequiresSize() {
        val base = OtaReleaseLookup.RELEASES
        val digest = "2".repeat(64)
        var latestRequests = 0
        val identity = OtaReleaseLookup.fallbackIdentity(
            { latestRequests++; "$base/tag/v0.9.61" },
            { assertEquals("$base/download/v0.9.61/app-release.apk.sha256", it); "$digest  app-release.apk" },
            { assertEquals("$base/download/v0.9.61/app-release.apk", it); 12433290L }
        )
        assertEquals(1, latestRequests)
        assertTrue(identity.matchesFile(12433290L, digest))
        assertTrue(identity.matchesVersion("0.9.61"))
        assertTrue(runCatching { OtaReleaseLookup.fallbackIdentity({ "$base/tag/v0.9.61" }, { "$digest  app-release.apk" }, { 0 }) }.isFailure)
    }

    @Test fun officialAssetHostMustUseHttps() {
        assertTrue(OtaReleaseLookup.isOfficialAssetHost(URL("https://release-assets.githubusercontent.com/x")))
        assertTrue(OtaReleaseLookup.isOfficialAssetHost(URL("https://github.com/x")))
        assertFalse(OtaReleaseLookup.isOfficialAssetHost(URL("http://github.com/x")))
        assertFalse(OtaReleaseLookup.isOfficialAssetHost(URL("https://github.com.evil.example/x")))
        assertFalse(OtaReleaseLookup.isOfficialAssetHost(URL("https://github.com:8443/x")))
    }
}
