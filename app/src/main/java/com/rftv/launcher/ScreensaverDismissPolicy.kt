package com.rftv.launcher

import android.view.KeyEvent

/** Remote-input policy shared by the manual and system screensaver entry points. */
internal object ScreensaverDismissPolicy {
    /** Power-management keys belong to the TV system; ordinary remote input dismisses the saver. */
    fun shouldDismiss(keyCode: Int): Boolean = keyCode !in setOf(
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_SLEEP,
        KeyEvent.KEYCODE_WAKEUP
    )

    /** Volume input still reaches Android after dismissing the screensaver. */
    fun shouldDelegateVolume(keyCode: Int): Boolean = keyCode in setOf(
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE
    )
}
