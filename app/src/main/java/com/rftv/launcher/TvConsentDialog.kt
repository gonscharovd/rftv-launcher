package com.rftv.launcher

import android.app.AlertDialog
import android.os.SystemClock
import android.view.KeyEvent

/** Package-changing confirmations default to Cancel and require a fresh remote click. */
internal fun AlertDialog.showWithSafeTvConsent(): AlertDialog {
    val openedAt = SystemClock.uptimeMillis()
    val pressed = mutableMapOf<Int, Long>()
    // An opening key can repeat or release in this new window. Do not let that
    // old gesture activate either button. Keep normal native fresh clicks, Back,
    // accessibility actions, and directional navigation intact.
    setOnKeyListener { _, key, event ->
        if (key != KeyEvent.KEYCODE_DPAD_CENTER && key != KeyEvent.KEYCODE_ENTER &&
            key != KeyEvent.KEYCODE_NUMPAD_ENTER && key != KeyEvent.KEYCODE_BUTTON_A) {
            false
        } else when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount != 0 || event.downTime < openedAt) true
                else {
                    pressed[key] = event.downTime
                    false
                }
            }
            KeyEvent.ACTION_UP -> pressed.remove(key) != event.downTime
            else -> true
        }
    }
    show()
    getButton(AlertDialog.BUTTON_NEGATIVE)?.requestFocus()
    return this
}
