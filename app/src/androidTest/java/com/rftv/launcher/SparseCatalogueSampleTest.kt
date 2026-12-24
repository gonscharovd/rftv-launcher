package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Copy this test unchanged to the baseline to compare the source gate on identical synthetic devices. */
@RunWith(AndroidJUnit4::class)
class SparseCatalogueSampleTest {
    @Test fun samplePrimaryRebootEntries() {
        val profiles = CleanYourTvReferenceDatabase.load(InstrumentationRegistry.getInstrumentation().targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val versions = mapOf("Android TV 8" to 26, "Android TV 8.0" to 26, "Android TV 9" to 28,
            "Android TV 10" to 29, "Android TV 11" to 30, "Android TV 14" to 34,
            "Google TV 11" to 30, "Google TV 12" to 31, "Google TV 14" to 34)
        var tested = 0
        var eligible = 0
        for (profile in profiles) {
            val maker = profile.manufacturer.orEmpty()
            val sdk = versions[profile.android] ?: continue
            val anchors = profile.rebootCheckedPackages.filter {
                it.startsWith("com." + maker.lowercase() + ".") && it in profile.primaryPackages
            }.sorted()
            val product = profile.primaryProductIdentity
            if (anchors.size < 2 && product == null) continue
            for (id in profile.rebootCheckedPackages.sorted()) {
                val others = if (product == null) anchors.filter { it != id }.take(2) else emptyList()
                val device = ManualPackageEvidence.Device(product?.manufacturer ?: maker,
                    product?.model ?: "Fixture-392", "other-board", listOf("Fixture.9800"),
                    others.toSet() + id, product?.device ?: "other-device", sdk)
                val result = ManualPackageEvidence.assess(id, index.getValue(id), device)
                tested++
                if (result.eligible) {
                    eligible++
                    assertFalse(result.conflict)
                    assertTrue(result.observations.isNotEmpty())
                }
            }
        }
        assertTrue(tested > 0)
        assertTrue(eligible in 1 until tested)
        android.util.Log.i("RFTV_SPARSE", "eligible=$eligible tested=$tested")
    }
}
