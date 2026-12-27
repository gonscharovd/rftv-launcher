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

    @Test fun apkUrlMustBeExactOwnedStableAsset() {
        val url = OtaReleaseLookup.assetUrl("v0.9.71", "app-release.apk")
        assertEquals(url, OtaReleaseLookup.ownedApkUrl("v0.9.71", url))
        for (invalid in listOf(url + "?x=1", url.replace("0.9.71", "0.9.70"),
            url.replace("gonscharovd", "another-owner"), "https://example.com/app-release.apk",
            url.replace("app-release.apk", "other.apk"))) {
            assertTrue(invalid, runCatching { OtaReleaseLookup.ownedApkUrl("v0.9.71", invalid) }.isFailure)
        }
    }

    @Test fun everyAssetRedirectMustRemainOnOfficialHttpsHostsAndBeBounded() {
        val first = URL(OtaReleaseLookup.assetUrl("v0.9.71", "app-release.apk"))
        val signed = "https://release-assets.githubusercontent.com/object?token=example"
        val cdn = OtaReleaseLookup.nextAssetRedirect(first, signed, 0)
        assertEquals(signed, cdn.toString())
        assertEquals("https://objects.githubusercontent.com/next?x=1",
            OtaReleaseLookup.nextAssetRedirect(cdn, "https://objects.githubusercontent.com/next?x=1", 1).toString())
        assertEquals("https://release-assets.githubusercontent.com/relative",
            OtaReleaseLookup.nextAssetRedirect(cdn, "/relative", 4).toString())
        for (bad in listOf(null, "", "http://github.com/x", "https://example.com/x",
            "//github.com.evil.example/x", "https://user@github.com/x", "https://github.com:8443/x")) {
            assertTrue(runCatching { OtaReleaseLookup.nextAssetRedirect(first, bad, 0) }.isFailure)
        }
        assertTrue(runCatching { OtaReleaseLookup.nextAssetRedirect(first, signed, 5) }.isFailure)
        assertTrue(OtaReleaseLookup.isAssetRedirect(307))
        assertFalse(OtaReleaseLookup.isAssetRedirect(304))
    }

    @Test fun officialAssetHostMustUseHttps() {
        assertTrue(OtaReleaseLookup.isOfficialAssetHost(URL("https://release-assets.githubusercontent.com/x")))
        assertTrue(OtaReleaseLookup.isOfficialAssetHost(URL("https://github.com/x")))
        assertFalse(OtaReleaseLookup.isOfficialAssetHost(URL("http://github.com/x")))
        assertFalse(OtaReleaseLookup.isOfficialAssetHost(URL("https://github.com.evil.example/x")))
        assertFalse(OtaReleaseLookup.isOfficialAssetHost(URL("https://github.com:8443/x")))
    }
}
