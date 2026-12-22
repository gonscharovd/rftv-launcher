package com.rftv.launcher

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityRemoteInputSmokeTest {

    @Test
    fun mainActivitySurvivesDpadNavigationAndKeepsFocusInsideWindow() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val activity = instrumentation.startActivitySync(intent)
        instrumentation.waitForIdleSync()

        try {
            val decor = activity.window.decorView
            assertNotNull("MainActivity must create a window", decor)
            assertFalse("MainActivity must remain active after launch", activity.isFinishing)

            val remoteKeys = intArrayOf(
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER
            )
            remoteKeys.forEach { keyCode ->
                instrumentation.sendKeyDownUpSync(keyCode)
                instrumentation.waitForIdleSync()
                assertFalse("MainActivity finished after keyCode=$keyCode", activity.isFinishing)
                val focused: View? = decor.findFocus()
                if (focused != null) {
                    assertSame(
                        "Focus must remain inside the MainActivity window after keyCode=$keyCode",
                        decor,
                        focused.rootView
                    )
                }
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }
}
