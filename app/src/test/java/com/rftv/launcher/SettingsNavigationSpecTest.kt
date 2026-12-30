package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun fallbackExplainsHowToRestoreHomeWhenFirmwareResetsTheChoice() {
        val noDefault = SettingsNavigationSpec.homeChoiceFallbackMessage(false, null)
        assertFalse(noDefault.contains("Сбросить настройки по умолчанию"))
        assertTrue(noDefault.contains("«Домой»") && noDefault.contains("RFTV") && noDefault.contains("«Всегда»"))
        val chosen = SettingsNavigationSpec.homeChoiceFallbackMessage(true, "RFTV")
        assertTrue(chosen.contains("Сейчас выбран: RFTV") && chosen.contains("Сбросить настройки по умолчанию"))
        val unknownLabel = SettingsNavigationSpec.homeChoiceFallbackMessage(true, null)
        assertTrue(unknownLabel.contains("выбранный лаунчер"))
    }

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
        assertEquals("clock", SettingsNavigationSpec.iconFor(1))
        assertEquals("apps", SettingsNavigationSpec.iconFor(2))
        assertEquals("tv", SettingsNavigationSpec.iconFor(3))
        assertEquals("info", SettingsNavigationSpec.iconFor(4))
    }

    @Test
    fun sectionIdentityAndLabelsStayStableWhenScreensaverIsSeparated() {
        val sections = SettingsNavigationSpec.sections
        assertEquals(listOf("Внешний вид", "Заставка и погода", "Приложения и ярлыки", "ТВ-менеджер", "Лаунчер и обновления"),
            sections.map { it.title })
        assertEquals(SettingsNavigationSpec.Section.SCREENSAVER_WEATHER, sections[1])
        assertEquals(SettingsNavigationSpec.Section.ABOUT, sections[4])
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
            SettingsNavigationSpec.RETURN_TV_RECOVERY,
            SettingsNavigationSpec.RETURN_TV_CLEANUP,
            SettingsNavigationSpec.RETURN_TV_DISABLED,
        )
        assertEquals(7, tags.size)
        assertEquals(tags.size, tags.toSet().size)
        assertFalse(tags.any { it.isBlank() })
    }

}
