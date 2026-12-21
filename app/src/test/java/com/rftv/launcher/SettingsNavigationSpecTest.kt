package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsNavigationSpecTest {
    @Test
    fun everySettingsSectionHasAnIcon() {
        assertEquals(5, SettingsNavigationSpec.SECTION_ICONS.size)
    }

    @Test
    fun missingFutureIconUsesSafeFallbackInsteadOfThrowing() {
        assertEquals("info", SettingsNavigationSpec.iconFor(5))
    }

    @Test
    fun visibleSectionsKeepTheirExpectedIcons() {
        assertEquals("theme", SettingsNavigationSpec.iconFor(0))
        assertEquals("apps", SettingsNavigationSpec.iconFor(1))
        assertEquals("tv", SettingsNavigationSpec.iconFor(2))
        assertEquals("info", SettingsNavigationSpec.iconFor(3))
        assertEquals("settings", SettingsNavigationSpec.iconFor(4))
    }

    @Test
    fun settingsIconsAreNotBlank() {
        assertFalse(SettingsNavigationSpec.SECTION_ICONS.any { it.isBlank() })
    }

    @Test
    fun nestedSettingsReturnTargetsAreStableAndUnique() {
        assertEquals(6, SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.size)
        assertEquals(
            SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.size,
            SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.toSet().size
        )
        assertFalse(SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.any { it.isBlank() })
    }
}
