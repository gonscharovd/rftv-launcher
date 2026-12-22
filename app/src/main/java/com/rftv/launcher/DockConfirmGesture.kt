package com.rftv.launcher

/** Suppresses only the gesture that opened the Dock dialog, across both windows. */
internal class DockConfirmGesture {
    private var keyCode: Int? = null
    private var downTime: Long = 0

    fun begin(keyCode: Int, downTime: Long) {
        this.keyCode = keyCode
        this.downTime = downTime
    }

    fun consume(keyCode: Int, downTime: Long, isUp: Boolean): Boolean {
        if (this.keyCode == null) return false
        if (this.keyCode != keyCode || this.downTime != downTime) {
            clear()
            return false
        }
        if (isUp) clear()
        return true
    }

    fun clear() { keyCode = null }
}
