package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Direct tests of the extracted OTA artifact boundary; no network or installation. */
class OtaArtifactRepositoryTest {
    private val repository = OtaArtifactRepository()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tag = "v9.8.7"
    private val digest = "a".repeat(64)

    private fun release(): JSONObject = JSONObject()
        .put("draft", false).put("prerelease", false).put("tag_name", tag)
        .put("assets", JSONArray().put(JSONObject()
            .put("name", "app-release.apk")
            .put("browser_download_url", OtaReleaseLookup.assetUrl(tag, "app-release.apk"))
            .put("digest", "sha256:$digest").put("size", 125000L)))

    private fun expectFailure(messagePart: String, block: () -> Unit) {
        try {
            block()
            fail("Expected failure: $messagePart")
        } catch (error: Exception) {
            assertTrue("Unexpected failure: ${error.message}", error.message.orEmpty().contains(messagePart))
        }
    }

    @Test
    fun metadataPreservesExactStableIdentityAndRejectsUntrustedAssets() {
        val (url, identity) = repository.readOtaArtifact(release())
        assertEquals(OtaReleaseLookup.assetUrl(tag, "app-release.apk"), url)
        assertEquals(OtaArtifactIdentity(tag, digest, 125000L), identity)
        expectFailure("стабильный релиз") { repository.readOtaArtifact(release().put("draft", true)) }
        expectFailure("стабильный релиз") { repository.readOtaArtifact(release().put("prerelease", true)) }
        val foreign = release().also {
            it.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://example.invalid/app-release.apk")
        }
        expectFailure("адрес APK") { repository.readOtaArtifact(foreign) }
        val missingDigest = release().also { it.getJSONArray("assets").getJSONObject(0).remove("digest") }
        expectFailure("SHA-256") { repository.readOtaArtifact(missingDigest) }
    }

    @Test
    fun currentInstalledApkCannotBeReinstalledAsAnUpdate() {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val apk = File(context.applicationInfo.sourceDir)
        val hash = MessageDigest.getInstance("SHA-256")
        apk.inputStream().buffered().use { input ->
            val bytes = ByteArray(32768)
            while (true) {
                val count = input.read(bytes)
                if (count < 0) break
                hash.update(bytes, 0, count)
            }
        }
        val actual = hash.digest().joinToString("") { "%02x".format(it) }
        val identity = OtaArtifactIdentity("v${info.versionName}", actual, apk.length())
        expectFailure("versionCode") {
            repository.verifyDownloadedApk(apk, identity, context.packageManager, context.packageName)
        }
        val wrong = if (actual == digest) "b".repeat(64) else digest
        expectFailure("SHA-256") {
            repository.verifyDownloadedApk(apk, identity.copy(sha256 = wrong), context.packageManager, context.packageName)
        }
        expectFailure("package name") {
            repository.verifyDownloadedApk(apk, identity, context.packageManager, "${context.packageName}.wrong")
        }
    }

    @Test
    fun rejectedDownloadNeverLeavesPartialOrUnverifiedApk() {
        val dir = File(context.cacheDir, "ota-test-${java.util.UUID.randomUUID()}")
        check(dir.mkdir())
        val apk = File(dir, "rftv-update.apk")
        val partial = File(dir, "rftv-update.apk.part")
        try {
            apk.writeText("stale")
            partial.writeText("stale")
            expectFailure("адрес APK") {
                repository.downloadVerifiedApk("https://example.invalid/app-release.apk",
                    OtaArtifactIdentity(tag, digest, 125000L), apk, dir,
                    context.packageManager, context.packageName) { _, _ -> fail("No progress for rejected URL") }
            }
            assertFalse(apk.exists())
            assertFalse(partial.exists())
            repository.cancelActiveConnection()
        } finally {
            apk.delete()
            partial.delete()
            dir.delete()
        }
    }
}
