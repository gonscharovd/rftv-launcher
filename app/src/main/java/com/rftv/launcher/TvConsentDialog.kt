package com.rftv.launcher

import android.app.AlertDialog
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View

/** Package-changing confirmations default to Cancel and require a fresh remote click. */
internal fun AlertDialog.showWithSafeTvConsent(): AlertDialog {
    val openedAt = SystemClock.uptimeMillis()
    val pressed = mutableMapOf<Int, Long>()
    var directionGesture: Pair<Int, Long>? = null
    // An opening key can repeat or release in this new window. Do not let that
    // old gesture activate either button. Keep normal native fresh clicks, Back,
    // accessibility actions, and directional navigation intact.
    setOnKeyListener { _, key, event ->
        val gesture = key to event.downTime
        if (directionGesture == gesture) {
            if (event.action == KeyEvent.ACTION_UP) directionGesture = null
            return@setOnKeyListener true
        }
        // Some TV themes stack native dialog buttons vertically. Give the
        // physical left/right pair a deterministic route between the two
        // actions, independent of the platform's spatial FocusFinder.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            (key == KeyEvent.KEYCODE_DPAD_RIGHT || key == KeyEvent.KEYCODE_DPAD_LEFT)) {
            val cancel = getButton(AlertDialog.BUTTON_NEGATIVE)
            val confirm = getButton(AlertDialog.BUTTON_POSITIVE)
            val rtl = window?.decorView?.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val towardConfirm = key == (if (rtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
            val target = when {
                towardConfirm && cancel?.hasFocus() == true -> confirm
                !towardConfirm && confirm?.hasFocus() == true -> cancel
                else -> null
            }
            if (target?.isShown == true && target.isEnabled && target.requestFocus()) {
                directionGesture = gesture
                return@setOnKeyListener true
            }
        }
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
