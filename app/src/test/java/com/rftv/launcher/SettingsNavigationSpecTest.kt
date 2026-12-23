package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsNavigationSpecTest {
    @Test
    fun homePickerRejectsKnownNoOpButAllowsUnknownResolvers() {
        assertEquals(true, SettingsNavigationSpec.isEmptySettingsStub("com.android.tv.settings.EmptyStubActivity"))
        assertEquals(true, SettingsNavigationSpec.isEmptySettingsStub(".EmptyStubActivity"))
        assertEquals(false, SettingsNavigationSpec.isEmptySettingsStub("com.android.settings.HomeSettings"))
        assertEquals(false, SettingsNavigationSpec.isEmptySettingsStub(null))
    }

    @Test
    fun everySettingsSectionHasAnIcon() {
        assertEquals(6, SettingsNavigationSpec.SECTION_ICONS.size)
    }

    @Test
    fun missingFutureIconUsesSafeFallbackInsteadOfThrowing() {
        assertEquals("info", SettingsNavigationSpec.iconFor(6))
    }

    @Test
    fun visibleSectionsKeepTheirExpectedIcons() {
        assertEquals("theme", SettingsNavigationSpec.iconFor(0))
        assertEquals("clock", SettingsNavigationSpec.iconFor(1))
        assertEquals("apps", SettingsNavigationSpec.iconFor(2))
        assertEquals("tv", SettingsNavigationSpec.iconFor(3))
        assertEquals("info", SettingsNavigationSpec.iconFor(4))
        assertEquals("settings", SettingsNavigationSpec.iconFor(5))
    }

    @Test
    fun sectionIdentityAndLabelsStayStableWhenScreensaverIsSeparated() {
        val sections = SettingsNavigationSpec.sections
        assertEquals(listOf("Внешний вид", "Заставка и погода", "Приложения", "TV Manager", "О лаунчере", "Система"),
            sections.map { it.title })
        assertEquals(SettingsNavigationSpec.Section.SCREENSAVER_WEATHER, sections[1])
        assertEquals(SettingsNavigationSpec.Section.ABOUT, sections[4])
        assertEquals(SettingsNavigationSpec.Section.SYSTEM, sections[5])
        assertEquals(sections.size, sections.toSet().size)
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
        )
        assertEquals(6, tags.size)
        assertEquals(tags.size, tags.toSet().size)
        assertFalse(tags.any { it.isBlank() })
    }

}
