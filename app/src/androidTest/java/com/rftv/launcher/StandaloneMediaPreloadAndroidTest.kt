package com.rftv.launcher

import android.content.pm.ApplicationInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class StandaloneMediaPreloadAndroidTest {
    private fun app() = ApplicationInfo().apply {
        packageName = "com.amazon.amazonvideo.livingroom"
        uid = 11000
        flags = ApplicationInfo.FLAG_SYSTEM
        sourceDir = "/product/app/Example/Example.apk"
        category = ApplicationInfo.CATEGORY_VIDEO
    }
    @Test fun onlyOrdinaryPreloadedMediaWithAnExportedLauncherCanUsePackageEvidence() {
        fun matches(info: ApplicationInfo = app(), sdk: Int = 30, launcher: Boolean = true) =
            StandaloneMediaPreloadPolicy.matches(info, sdk) { launcher }
        assertTrue(matches())
        assertTrue(matches(app().apply { enabled = false })) // restoring must remain possible
        assertTrue(matches(app().apply { sourceDir = "/system/app/Example.apk"; category = ApplicationInfo.CATEGORY_AUDIO }, 28))
        assertFalse(matches(app().apply { packageName = "com.netflix.tokenmanager" }))
        assertFalse(matches(app().apply { packageName = "org.example.streaming" }))
        assertFalse(matches(sdk = 25))
        assertFalse(matches(launcher = false))
        assertFalse(matches(app().apply { flags = 0 }))
        assertFalse(matches(app().apply { flags = flags or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP }))
        assertFalse(matches(app().apply { flags = flags or ApplicationInfo.FLAG_PERSISTENT }))
        assertFalse(matches(app().apply { uid = 1000 }))
        assertFalse(matches(app().apply { category = ApplicationInfo.CATEGORY_UNDEFINED }))
        assertFalse(matches(app().apply { sourceDir = "/system/priv-app/Example/Example.apk" }))
        assertFalse(matches(app().apply { sourceDir = "/data/app/Example.apk" }))
        assertFalse(StandaloneMediaPreloadPolicy.matches(app(), 30) { error("PackageManager unavailable") })
    }
    @Test fun realCatalogueCanRecommendReviewedMediaWithoutItsOwnDeviceProfile() {
        val profiles = CleanYourTvReferenceDatabase.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val p = profiles.single { it.id == "panasonic-th-40hs550k" }
        val sdk = (24..36).first { ExactCatalogueProfilePolicy.androidMatches(p.android, it) }
        val fw = p.primaryFirmwareIdentity
        val pr = p.primaryProductIdentity
        val fp = fw?.fingerprint.orEmpty()
        val build = fw?.buildId.orEmpty()
        val inc = fw?.incremental.orEmpty()
        val target = ManualPackageEvidence.Device(pr?.manufacturer ?: p.manufacturer.orEmpty(),
            pr?.model ?: p.primaryAndroidModel ?: p.model.orEmpty(), p.board.orEmpty(),
            listOf(fp, inc, "$build.$inc", "$build/$inc", p.firmware.orEmpty()), p.primaryPackages,
            pr?.device ?: p.device.orEmpty(), sdk, build, inc, p.manufacturer.orEmpty(), fp, p.primaryProductCode.orEmpty())
        val id = "com.amazon.amazonvideo.livingroom"
        val rows = TvManagerReferenceIndex.profilesByPackage(profiles)[id].orEmpty().filter { it.id != p.id }
        assertFalse(ManualPackageEvidence.assess(id, rows, target).eligible)
        val media = ManualPackageEvidence.assess(id, rows, target, standalonePreload = true)
        assertTrue(media.eligible)
        assertTrue(media.independentApp)
        assertTrue(media.strictManual)
        assertTrue(media.capabilityFirmwares.isEmpty())
        assertTrue(media.observations.any { it.rebootChecked })
        assertFalse(id in ExactCatalogueProfilePolicy.trustedPackages(rows, target))
    }
    @Test fun android9CatalogueHasIndependentNetflixAnchorFromReviewedReadback() {
        val profiles = CleanYourTvReferenceDatabase.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val id = "com.netflix.ninja"
        val rows = TvManagerReferenceIndex.profilesByPackage(profiles)[id].orEmpty()
        val target = ManualPackageEvidence.Device("Unknown OEM", "Unknown Android 9 TV", "unknown",
            listOf("Unknown1"), setOf(id), "unknown", 28)
        val local = app().apply { packageName = id }
        assertFalse(ManualPackageEvidence.assess(id, rows, target).eligible)
        assertTrue(StandaloneMediaPreloadPolicy.matches(local, 28) { true })
        val result = ManualPackageEvidence.assess(id, rows, target, standalonePreload = true)
        assertTrue(result.eligible)
        assertTrue(result.strictManual)
        assertTrue(result.capabilityFirmwares.isEmpty())
        assertTrue(result.observations.any { it.profileId == "external-alex777x-aquaman-2055-netflix" && it.rebootChecked })
        assertFalse(id in ExactCatalogueProfilePolicy.trustedPackages(rows, target))
        assertFalse(StandaloneMediaPreloadPolicy.matches(local.apply { sourceDir = "/system/priv-app/Netflix/Netflix.apk" }, 28) { true })
    }

    @Test fun reviewedGoogleMediaClientsAreNotAPlatformException() {
        val movies = "com.google.android.videos"
        val music = "com.google.android.youtube.tvmusic"
        for (id in listOf(movies, music)) {
            val info = app().apply { packageName = id; category = ApplicationInfo.CATEGORY_VIDEO }
            assertTrue(StandaloneMediaPreloadPolicy.matches(info, 28) { true })
            assertFalse(StandaloneMediaPreloadPolicy.matches(info, 28) { false })
            assertFalse(StandaloneMediaPreloadPolicy.matches(info.apply { category = ApplicationInfo.CATEGORY_GAME }, 28) { true })
            assertFalse(StandaloneMediaPreloadPolicy.matches(info.apply {
                category = ApplicationInfo.CATEGORY_VIDEO; sourceDir = "/system/priv-app/Media/Media.apk"
            }, 28) { true })
        }
        assertFalse(StandaloneMediaPreloadPolicy.matches(app().apply { packageName = "com.google.android.gms" }, 28) { true })
        assertFalse(StandaloneMediaPreloadPolicy.matches(app().apply { packageName = "com.google.android.play.games" }, 28) { true })
        assertFalse(StandaloneMediaPreloadPolicy.matches(app().apply { packageName = "com.google.android.youtube.tv" }, 28) { true })
        val profiles = CleanYourTvReferenceDatabase.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val p = profiles.single { it.id == "dialog-viu-sei103dl" }
        val sdk = (24..36).first { ExactCatalogueProfilePolicy.androidMatches(p.android, it) }
        val fw = p.primaryFirmwareIdentity; val pr = p.primaryProductIdentity
        val fp = fw?.fingerprint.orEmpty(); val build = fw?.buildId.orEmpty(); val inc = fw?.incremental.orEmpty()
        val target = ManualPackageEvidence.Device(pr?.manufacturer ?: p.manufacturer.orEmpty(),
            pr?.model ?: p.primaryAndroidModel ?: p.model.orEmpty(), p.board.orEmpty(),
            listOf(fp, inc, "$build.$inc", "$build/$inc", p.firmware.orEmpty()), p.primaryPackages,
            pr?.device ?: p.device.orEmpty(), sdk, build, inc, p.manufacturer.orEmpty(), fp, p.primaryProductCode.orEmpty())
        for (id in listOf(movies, music)) {
            val rows = TvManagerReferenceIndex.profilesByPackage(profiles)[id].orEmpty().filter { it.id != p.id }
            assertFalse(ManualPackageEvidence.assess(id, rows, target).eligible)
            val a = ManualPackageEvidence.assess(id, rows, target, standalonePreload = true)
            assertTrue(a.eligible)
            assertTrue(a.independentApp)
            assertTrue(a.strictManual)
            assertTrue(a.capabilityFirmwares.isEmpty())
            assertFalse(ExactCatalogueProfilePolicy.trustedPackages(rows, target).contains(id))
        }
    }

}

