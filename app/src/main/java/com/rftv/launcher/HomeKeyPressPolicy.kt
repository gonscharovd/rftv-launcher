package com.rftv.launcher

import android.view.KeyEvent

/** Tracks only the current consumed Home gesture; no key history or other key data. */
internal class HomeKeyPressPolicy {
    private data class Press(val deviceId: Int, val downTime: Long)
    private var active: Press? = null

    fun handle(keyCode: Int, action: Int, repeat: Int, deviceId: Int, downTime: Long,
               armed: Boolean, launch: () -> Boolean): Boolean {
        if (keyCode != KeyEvent.KEYCODE_HOME) return false
        val press = Press(deviceId, downTime)
        if (action == KeyEvent.ACTION_UP) {
            if (active != press) return false
            active = null
            return true
        }
        if (action != KeyEvent.ACTION_DOWN) return false
        if (active == press) return true
        if (!armed || repeat != 0) return false
        active = null
        if (!launch()) return false
        active = press
        return true
    }
}
