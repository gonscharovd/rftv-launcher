package com.rftv.launcher

import android.widget.Switch
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManualEvidenceAndroidTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test fun realAssetsSeparateVerifiedObservationsFromNamesAndConflicts() {
        val profiles = CleanYourTvReferenceDatabase.load(instrumentation.targetContext)
        val index = TvManagerReferenceIndex.profilesByPackage(profiles)
        val device = ManualPackageEvidence.Device("Sber", "Sber", "Different", "other")
        fun assess(id: String) = ManualPackageEvidence.assess(id, index[id].orEmpty(), device)
        val result = assess("ru.sberdevices.survey")
        assertTrue(result.examples, result.eligible)
        assertTrue(result.observations.size >= 2)
        assertTrue(assess("ru.sberdevices.starlauncher").conflict)
        assertFalse(assess("ru.sberdevices.survey.extra").eligible)
        assertFalse(assess("ru.sberdevices.music").eligible)
    }

    @Test fun observedStateSurvivesCancellationFailureAndBlockedAttempts() {
        val candidate = PackageOperationPolicy.Candidate("org.example.survey", false, false, false,
            false, PackageOperationPolicy.Confidence.MEDIUM, true, false, true, true, true)
        val access = PackageOperationPolicy.Access(PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL, true, false, true)
        val manual = PackageOperationPolicy.canDisable(candidate, access, PackageOperationPolicy.Mode.MANUAL)
        assertTrue(manual.allowed)
        assertFalse(PackageOperationPolicy.canDisable(candidate, access).allowed)
        instrumentation.runOnMainSync {
            val control = Switch(instrumentation.targetContext)
            var requests = 0
            control.bindPackageRequest(true, manual.allowed) { requests++ }
            control.performClick()
            assertTrue(control.isChecked)
            assertFalse(control.isEnabled)
            control.isEnabled = true // cancellation
            control.performClick()
            assertEquals(2, requests)
            assertTrue(control.isChecked)
            control.bindPackageRequest(true, false) { fail("Blocked request") } // failed read-back
            assertTrue(control.isChecked)
            assertFalse(control.isEnabled)
        }
    }
}
