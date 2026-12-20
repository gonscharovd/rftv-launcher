package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsNavigationSpecTest {
    @Test
    fun everySettingsSectionHasAnIcon() {
        assertEquals(4, SettingsNavigationSpec.SECTION_GLYPHS.size)
    }

    @Test
    fun missingFutureGlyphUsesSafeFallbackInsteadOfThrowing() {
        assertEquals("•", SettingsNavigationSpec.glyphFor(5))
    }

    @Test
    fun visibleSectionsKeepTheirExpectedGlyphs() {
        assertEquals("◉", SettingsNavigationSpec.glyphFor(0))
        assertEquals("▦", SettingsNavigationSpec.glyphFor(1))
        assertEquals("▤", SettingsNavigationSpec.glyphFor(2))
        assertEquals("ⓘ", SettingsNavigationSpec.glyphFor(3))
    }

    @Test
    fun settingsGlyphsAreNotBlank() {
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
