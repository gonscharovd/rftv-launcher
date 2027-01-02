package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherHelpTextTest {
    @Test fun controlCenterHelpDescribesScreensaverNotPowerSleep() {
        val text = LauncherHelpText.launcherSteps.first { it.title == "Пункт управления" }.text
        assertTrue(text.contains("заставка"))
        assertTrue(text.contains("не выключает ТВ"))
        assertTrue(text.contains("Системный таймер сна"))
        assertFalse(text.contains("таймера сна. Источники"))
    }
}
