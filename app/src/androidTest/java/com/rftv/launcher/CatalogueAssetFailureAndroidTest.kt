package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogueAssetFailureAndroidTest {
    @Test
    fun failedPrimaryRetainsOnlyIndependentFallbackAndDoesNotCertifyAutomaticCleanup() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val legacy = assets.open("tv_manager/cleanyourtv-reference.json").bufferedReader().use { it.readText() }
        val revisions = mutableListOf<String>()
        val fallback = CleanYourTvReferenceDatabase.loadAssets({ name ->
            if (name == "tv_profiles.json") throw java.io.IOException("Test asset unavailable")
            else legacy
        }, { revisions += it })
        assertTrue(revisions.isEmpty())
        assertEquals(6, fallback.size) // two bundled v1 references and four separately reviewed manual Xiaomi observations
        assertTrue(fallback.none { it.exactOwnerProfile })
        val unknown = ManualPackageEvidence.Device("Unknown", "Fixture", "", emptyList(),
            setOf("org.example.unknown"), "fixture", 30)
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(fallback, unknown).isEmpty())
        assertFalse(ManualPackageEvidence.assess("org.example.unknown", fallback, unknown).eligible)

        val bothAbsent = CleanYourTvReferenceDatabase.loadAssets({ null })
        assertEquals(ReviewedVendorObservations.profiles().map { it.id }, bothAbsent.map { it.id })
        assertTrue(ExactCatalogueProfilePolicy.trustedPackages(bothAbsent, unknown).isEmpty())
        assertFalse(ManualPackageEvidence.assess("org.example.unknown", bothAbsent, unknown).eligible)
    }

    @Test
    fun malformedSourceCannotContaminateValidFallbackPackageFacts() {
        val prefix = """{"license":"MIT","source":"https://github.com/Gathin23/cleanyourtv","schemaVersion":"""
        val badPrimary = prefix + """2,"sourceRevision":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
             "commonPackages":[{"packageName":"com.example.optional","label":"Wrong label","risk":"Высокий"}]}"""
        val validFallback = prefix + """1,"profiles":[{"id":"fixture","title":"Fixture",
             "manufacturer":"Fixture","model":"Fixture","packages":["com.example.optional"]}]}"""
        val revisions = mutableListOf<String>()
        fun load(primary: String?): List<CleanYourTvReferenceDatabase.ProfileReference> =
            CleanYourTvReferenceDatabase.loadAssets({ name ->
                if (name == "tv_profiles.json") primary else validFallback
            }, { revisions += it })
        val missing = load(null)
        assertEquals(missing, load(badPrimary))
        assertEquals(missing, load("{"))
        assertTrue(revisions.isEmpty())
        val p = missing.single { it.id == "fixture" }
        assertEquals("com.example.optional", p.packages.single().label)
        assertEquals("Не оценён", p.packages.single().observedRisk)
        assertFalse(p.exactOwnerProfile)
        assertTrue(p.rebootCheckedPackages.isEmpty())
    }

    @Test
    fun healthyPrimaryStillLoadsWhenLegacyAssetCannotBeRead() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val raw = assets.open("tv_manager/tv_profiles.json").bufferedReader().use { it.readText() }
        val revisions = mutableListOf<String>()
        val generated = CleanYourTvReferenceDatabase.loadAssets({ name ->
            if (name == "tv_profiles.json") raw else throw java.io.IOException("Test asset unavailable")
        }, { revisions += it })
        assertEquals(1, revisions.size)
        assertTrue(generated.size >= 565)
        assertTrue(generated.any { it.id == "tcl-g08-au-android12" && it.reviewedAndroidModel == "Smart TV Pro" })
        assertTrue(generated.any { it.id == "reviewed-xiaomi-mooq1-android11-9021" })
    }
}
