package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class RftvControlIconTintPolicyTest {

    @Test
    fun themeFillUsesCurrentTintAcrossLightAndDarkFocusStates() {
        val states = listOf(
            RftvDesignSystem.ColorTokens.CONTROL_CENTER_ICON, // dark, unfocused
            RftvDesignSystem.ColorTokens.LIGHT_CONTROL_CENTER_ICON, // light, unfocused
            RftvDesignSystem.controlCenterFocusedText(true), // dark, focused
            RftvDesignSystem.controlCenterFocusedText(false) // light, focused
        )

        states.forEach { tint ->
            assertEquals(tint, RftvControlIconTintPolicy.themeFillColor(tint))
        }

        assertEquals(4, states.distinct().size)
    }
}
