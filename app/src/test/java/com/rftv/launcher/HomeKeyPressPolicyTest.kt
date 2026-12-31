package com.rftv.launcher

import android.view.KeyEvent
import org.junit.Assert.*
import org.junit.Test

class HomeKeyPressPolicyTest {
    @Test fun onlyHomeDownAndMatchingUpAreConsumed() {
        val p = HomeKeyPressPolicy()
        var launches = 0
        fun event(code: Int, action: Int, repeat: Int = 0, device: Int = 1, time: Long = 100L,
                  armed: Boolean = true, success: Boolean = true) =
            p.handle(code, action, repeat, device, time, armed) { launches++; success }
        val down = KeyEvent.ACTION_DOWN
        val up = KeyEvent.ACTION_UP
        val home = KeyEvent.KEYCODE_HOME
        for (code in listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_TV_INPUT,
                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_APP_SWITCH)) {
            assertFalse(event(code, down))
            assertFalse(event(code, down, repeat = 1))
            assertFalse(event(code, up))
        }
        assertEquals(0, launches)
        assertFalse(event(home, down, armed = false))
        assertFalse(event(home, up))
        assertFalse(event(home, down, repeat = 1))
        assertTrue(event(home, down))
        assertTrue(event(home, down, repeat = 1))
        assertTrue(event(home, down, repeat = 2))
        assertFalse(event(home, up, device = 2))
        assertTrue(event(home, up))
        assertEquals(1, launches)
        assertFalse(event(home, up))
        assertFalse(event(home, down, time = 200L, success = false))
        assertFalse(event(home, up, time = 200L))
        assertEquals(2, launches)
        assertTrue(event(home, down, time = 300L))
        assertTrue(event(home, up, time = 300L))
        assertEquals(3, launches)
    }
}
