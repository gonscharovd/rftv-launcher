package com.rftv.launcher

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ScreensaverRejectedSessionTest {
    @Test
    fun rejectedManualScreensaverFinishesWithoutReleasingExistingSession() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val destroyed = CountDownLatch(1)
        val callback = ActivityLifecycleCallback { activity, stage ->
            if (activity is ScreensaverActivity && stage == Stage.DESTROYED) destroyed.countDown()
        }
        check(ScreensaverSession.tryAcquire()) { "Test must own the first screensaver session" }
        try {
            instrumentation.runOnMainSync {
                ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback)
                instrumentation.targetContext.startActivity(
                    Intent(instrumentation.targetContext, ScreensaverActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            assertTrue("Rejected screensaver must finish instead of accessing an unbuilt view",
                destroyed.await(15, TimeUnit.SECONDS))
            assertFalse("Rejected activity must not release another session's ownership", ScreensaverSession.tryAcquire())
        } finally {
            instrumentation.runOnMainSync {
                ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(callback)
            }
            ScreensaverSession.release()
        }
    }
}
