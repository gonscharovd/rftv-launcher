package com.rftv.launcher

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.xmlpull.v1.XmlPullParser

class HomeCompatibilityAndroidTest {
    @Test fun serviceIsConsentOnlyAndDoesNotRequestKeysOrWindowContents() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = ctx.packageManager
        val info = pm.getServiceInfo(ComponentName(ctx, HomeCompatibilityService::class.java), PackageManager.GET_META_DATA)
        assertEquals(Manifest.permission.BIND_ACCESSIBILITY_SERVICE, info.permission)
        assertTrue(info.exported)
        val parser = info.loadXmlMetaData(pm, "android.accessibilityservice")
        assertNotNull(parser)
        parser!!.use {
            while (it.eventType != XmlPullParser.START_TAG && it.eventType != XmlPullParser.END_DOCUMENT) it.next()
            assertEquals("accessibility-service", it.name)
            val ns = "http://schemas.android.com/apk/res/android"
            assertEquals(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                it.getAttributeIntValue(ns, "accessibilityEventTypes", 0))
            assertEquals("com.rftv.launcher", it.getAttributeValue(ns, "packageNames"))
            assertFalse(it.getAttributeBooleanValue(ns, "canRetrieveWindowContent", false))
            assertFalse(it.getAttributeBooleanValue(ns, "canRequestFilterKeyEvents", false))
            assertNull(it.getAttributeValue(ns, "accessibilityFlags"))
        }
        // CI has not enabled the service; installing RFTV must not grant permission.
        assertFalse(HomeCompatibility.systemPermissionEnabled(ctx))
    }

    @Test fun shellHomeParserRequiresExactlyOneSafeComponent() {
        assertEquals("com.google.android.tvlauncher/com.google.android.tvlauncher.MainActivity",
            LocalAdbShellBridge.parseHomeComponent("priority=0 preferredOrder=0 match=0x100000\ncom.google.android.tvlauncher/.MainActivity\n"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("Success"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("com.one.launcher/.Main\ncom.two.launcher/.Main"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("com.one.launcher/.Main;pm disable bad"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("No activity found"))
    }
}
