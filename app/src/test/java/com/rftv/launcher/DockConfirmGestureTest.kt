package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockConfirmGestureTest {
    @Test fun repeatsAndReleaseOfOriginalGestureAreConsumed() {
        val gesture = DockConfirmGesture()
        gesture.begin(23, 100)
        assertTrue(gesture.consume(23, 100, false))
        assertTrue(gesture.consume(23, 100, true))
        assertFalse(gesture.consume(23, 100, true))
    }

    @Test fun missingReleaseDoesNotSwallowTheNextOrdinaryClick() {
        val gesture = DockConfirmGesture()
        gesture.begin(23, 100)
        assertFalse(gesture.consume(23, 200, false))
        assertFalse(gesture.consume(23, 200, true))
    }

    @Test fun enterIsIndependentOfThePreviousCenterGesture() {
        val gesture = DockConfirmGesture()
        gesture.begin(23, 100)
        assertFalse(gesture.consume(66, 200, false))
        gesture.begin(66, 200)
        assertTrue(gesture.consume(66, 200, true))
    }
}
