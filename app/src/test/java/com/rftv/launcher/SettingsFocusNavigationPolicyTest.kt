package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsFocusNavigationPolicyTest {
    @Test
    fun horizontalMovementStaysWithinTheCurrentControlRow() {
        val bounds = listOf(
            FocusBounds(0, 0, 80, 48),
            FocusBounds(90, 0, 170, 48),
            FocusBounds(180, 0, 260, 48),
            FocusBounds(0, 64, 260, 112)
        )
        assertEquals(1, SettingsFocusNavigationPolicy.nearestIndex(0, bounds, SettingsFocusDirection.RIGHT))
        assertEquals(1, SettingsFocusNavigationPolicy.nearestIndex(2, bounds, SettingsFocusDirection.LEFT))
        assertNull(SettingsFocusNavigationPolicy.nearestIndex(0, bounds, SettingsFocusDirection.LEFT))
    }

    @Test
    fun verticalMovementChoosesNearestRowAndClosestHorizontalAlignment() {
        val bounds = listOf(
            FocusBounds(0, 0, 80, 48),
            FocusBounds(90, 0, 170, 48),
            FocusBounds(0, 70, 80, 118),
            FocusBounds(90, 70, 170, 118),
            FocusBounds(0, 140, 170, 188)
        )
        assertEquals(2, SettingsFocusNavigationPolicy.nearestIndex(0, bounds, SettingsFocusDirection.DOWN))
        assertEquals(0, SettingsFocusNavigationPolicy.nearestIndex(2, bounds, SettingsFocusDirection.UP))
        assertEquals(4, SettingsFocusNavigationPolicy.nearestIndex(2, bounds, SettingsFocusDirection.DOWN))
    }

    @Test
    fun noTargetIsReturnedWhenThereIsNoCandidateInRequestedDirection() {
        val bounds = listOf(FocusBounds(0, 0, 80, 48), FocusBounds(90, 0, 170, 48))
        assertNull(SettingsFocusNavigationPolicy.nearestIndex(0, bounds, SettingsFocusDirection.UP))
        assertNull(SettingsFocusNavigationPolicy.nearestIndex(0, bounds, SettingsFocusDirection.LEFT))
    }
}
