package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class ReviewedContractResolutionTest {
    private val warning = LocalPackageComponents.Assessment(LocalPackageComponents.Kind.OPTIONAL_WARNING)
    @Test fun anExistingReviewMustNotFallThroughWhenIdentityChanges() {
        for (ordinary in listOf(LocalPackageComponents.CLEAR, LocalPackageComponents.HARD, LocalPackageComponents.UNKNOWN, warning)) {
            val result = LocalPackageComponents.resolveNearbyContract(ordinary, true, { null }, { error("No fallback") })
            assertEquals(LocalPackageComponents.Kind.UNKNOWN, result.kind)
            assertEquals(TraceCode.REVIEW_MISMATCH, result.code)
        }
    }
    @Test fun essentialBinderAndMarkerConsumerNeverUseAnException() {
        for (code in listOf(TraceCode.BINDER_ROLE, TraceCode.MARKER_CONSUMER)) {
            val hard = LocalPackageComponents.HARD.copy(code = code)
            assertEquals(hard, LocalPackageComponents.resolveNearbyContract(hard, true,
                { error("No exception") }, { error("No fallback") }))
        }
        assertTrue(LocalPackageComponents.isPeripheralFeature("vendor.gamepad.stub"))
        assertTrue(LocalPackageComponents.isPeripheralFeature("org.another.joystick.helper"))
        assertFalse(LocalPackageComponents.isPeripheralFeature("com.android.inputdevices"))
        assertFalse(LocalPackageComponents.isPeripheralFeature("vendor.gamepadmanager"))
    }
    @Test fun exactReviewStillPermitsItsIndividualWarning() {
        assertEquals(warning, LocalPackageComponents.resolveNearbyContract(LocalPackageComponents.HARD, true,
            { warning }, { error("No fallback") }))
    }
    @Test fun independentOrdinaryChecksDoNotRequireAnAuditRecord() {
        assertEquals(LocalPackageComponents.CLEAR, LocalPackageComponents.resolveNearbyContract(LocalPackageComponents.CLEAR, false,
            { error("No record") }, { error("Not needed") }))
        assertEquals(warning, LocalPackageComponents.resolveNearbyContract(LocalPackageComponents.HARD, false,
            { error("No record") }, { warning }))
        assertEquals(LocalPackageComponents.HARD, LocalPackageComponents.resolveNearbyContract(LocalPackageComponents.HARD, false,
            { error("No record") }, { null }))
    }
}
