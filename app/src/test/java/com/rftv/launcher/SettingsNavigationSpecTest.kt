package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsNavigationSpecTest {
    @Test
    fun everySettingsSectionHasAnIcon() {
        assertEquals(4, SettingsNavigationSpec.SECTION_ICONS.size)
    }

    @Test
    fun missingFutureIconUsesSafeFallbackInsteadOfThrowing() {
        assertEquals("info", SettingsNavigationSpec.iconFor(5))
    }

    @Test
    fun visibleSectionsKeepTheirExpectedIcons() {
        assertEquals("theme", SettingsNavigationSpec.glyphFor(0))
        assertEquals("apps", SettingsNavigationSpec.glyphFor(1))
        assertEquals("tv", SettingsNavigationSpec.glyphFor(2))
        assertEquals("info", SettingsNavigationSpec.glyphFor(3))
    }

    @Test
    fun settingsIconsAreNotBlank() {
        assertFalse(SettingsNavigationSpec.SECTION_GLYPHS.any { it.isBlank() })
    }

    @Test
    fun nestedSettingsReturnTargetsAreStableAndUnique() {
        assertEquals(7, SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.size)
        assertEquals(
            SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.size,
            SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.toSet().size
        )
        assertFalse(SettingsNavigationSpec.SUBPAGE_RETURN_TAGS.any { it.isBlank() })
    }
}
