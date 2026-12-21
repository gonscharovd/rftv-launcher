package com.rftv.launcher

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensaverDismissPolicyTest {
    @Test
    fun ordinaryRemoteButtonsDismissTheScreensaver() {
        listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME
        ).forEach { keyCode ->
            assertTrue("keyCode=$keyCode", ScreensaverDismissPolicy.shouldDismiss(keyCode))
        }
    }

    @Test
    fun powerManagementKeysRemainOwnedByTheTvSystem() {
        listOf(
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_SLEEP,
            KeyEvent.KEYCODE_WAKEUP
        ).forEach { keyCode ->
            assertFalse("keyCode=$keyCode", ScreensaverDismissPolicy.shouldDismiss(keyCode))
        }
    }

    @Test
    fun volumeKeysDismissButAreStillDelegatedToAndroid() {
        listOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE
        ).forEach { keyCode ->
            assertTrue(ScreensaverDismissPolicy.shouldDismiss(keyCode))
            assertTrue(ScreensaverDismissPolicy.shouldDelegateVolume(keyCode))
        }
        assertFalse(ScreensaverDismissPolicy.shouldDelegateVolume(KeyEvent.KEYCODE_DPAD_CENTER))
    }
}
