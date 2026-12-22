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
    fun nestedSettingsReturnTargetsRemainStableAndUnique() {
        val tags = listOf(
            SettingsNavigationSpec.RETURN_APP_CATALOG,
            SettingsNavigationSpec.RETURN_HIDDEN_APPS,
            SettingsNavigationSpec.RETURN_TV_DEVICE_INFO,
            SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS,
            SettingsNavigationSpec.RETURN_TV_CLEANUP,
            SettingsNavigationSpec.RETURN_TV_DISABLED,
            SettingsNavigationSpec.RETURN_TV_LOG
        )
        assertEquals(7, tags.size)
        assertEquals(tags.size, tags.toSet().size)
        assertFalse(tags.any { it.isBlank() })
    }

}
