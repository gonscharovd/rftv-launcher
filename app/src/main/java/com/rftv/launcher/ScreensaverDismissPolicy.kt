package com.rftv.launcher

import android.view.KeyEvent

/** Remote-input policy shared by the manual and system screensaver entry points. */
internal object ScreensaverDismissPolicy {
    /** Power-management keys belong to the TV system; ordinary remote input dismisses the saver. */
    fun shouldDismiss(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_SLEEP,
        KeyEvent.KEYCODE_WAKEUP -> false
        else -> true
    }

    /** Volume input still reaches Android after dismissing the screensaver. */
    fun shouldDelegateVolume(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE -> true
        else -> false
    }
}
