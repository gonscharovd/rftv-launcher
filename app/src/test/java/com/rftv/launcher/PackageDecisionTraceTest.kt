package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class PackageDecisionTraceTest {
    private fun red(vararg codes: TraceCode) = DecisionTrace(
        "com.mediatek.example", PackageOperationPolicy.Mode.MANUAL, 0,
        PackageTrafficLightPolicy.Status.RED, false, false, false, false, false, codes.toList())

    @Test fun diagnosticsDistinguishNamesFromIdentitiesWithoutChangingLegacyProtection() {
        val examples = mapOf(
            "com.android.systemui" to TraceCode.EXACT_PROTECTED_ID,
            "com.mediatek.androidbox" to TraceCode.EXACT_PROTECTED_ID,
            "com.mediatek.example" to TraceCode.PROTECTED_PREFIX,
            "com.cvte.example" to TraceCode.PROTECTED_PREFIX,
            "com.droidlogic.example" to TraceCode.PROTECTED_PREFIX,
            "org.example.unrelated" to null
        )
        examples.forEach { (id, code) ->
            assertEquals(id, code, PackageAnalysisPolicy.identityReason(id))
            assertEquals(id, code != null, PackageAnalysisPolicy.isProtectedPackage(id))
        }
    }

    @Test fun reviewNeverGrantsAndDoesNotSuggestRelaxingKnownHardStops() {
        val candidate = red(TraceCode.PROTECTED_PREFIX, TraceCode.PROTECTED, TraceCode.DONOR_ELIGIBLE)
        assertEquals(listOf("VERIFY_OPTIONAL_ROLE_ON_THIS_BUILD", "VERIFY_UID_OWNERS_AND_SIGNER",
            "VERIFY_GRANTED_CAPABILITIES", "VERIFY_FEATURE_CONTRACTS_AND_CLIENTS"), candidate.reviewRequirements())
        assertFalse(candidate.canDisable)
        assertEquals(PackageTrafficLightPolicy.Status.RED, candidate.status)
        for (code in listOf(TraceCode.SHARED_USER_ID, TraceCode.NON_APPLICATION_UID, TraceCode.UID_MULTIPLE_OWNERS,
            TraceCode.HIGH_RISK, TraceCode.RELATED_KEEP, TraceCode.DYNAMIC_ROLE, TraceCode.TV_INPUT,
            TraceCode.DEPENDENCY_HARD, TraceCode.PERSISTENT, TraceCode.EXACT_PROTECTED_ID)) {
            assertTrue(code.name, candidate.copy(codes = candidate.codes + code).reviewRequirements().isEmpty())
        }
    }

    @Test fun recorderDeduplicatesAndFreezesEvidencePerPackage() {
        val log = TraceRecorder()
        repeat(3) { log.note(TraceCode.ACTIVE_GRANT, "org.example.client") }
        val clients = log.clients()
        val codes = log.snapshot()
        log.note(TraceCode.ACTIVE_GRANT, "org.example.other")
        log.note(TraceCode.INDIVIDUAL_WARNING)
        assertEquals(listOf(TraceCode.ACTIVE_GRANT), codes)
        assertEquals(setOf("org.example.client"), clients.getValue(TraceCode.ACTIVE_GRANT))
        val missing = DecisionTrace.unavailable("android", null, TraceCode.STORE_UNVERIFIED)
        assertEquals(listOf(TraceCode.STORE_UNVERIFIED, TraceCode.NO_PREVIEW, TraceCode.DISABLE_DENIED), missing.codes)
        assertFalse(missing.canDisable || missing.canEnable || missing.canRestore || missing.checked)
    }
}
