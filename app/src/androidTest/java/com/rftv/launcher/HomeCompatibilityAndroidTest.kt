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

    @Test fun directHomeKeyServiceRequiresSeparateConsentAndNoWindowContents() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = ctx.packageManager
        val info = pm.getServiceInfo(ComponentName(ctx, HomeKeyCompatibilityService::class.java), PackageManager.GET_META_DATA)
        assertEquals(Manifest.permission.BIND_ACCESSIBILITY_SERVICE, info.permission)
        assertTrue(info.exported)
        val parser = info.loadXmlMetaData(pm, "android.accessibilityservice")
        assertNotNull(parser)
        parser!!.use {
            while (it.eventType != XmlPullParser.START_TAG && it.eventType != XmlPullParser.END_DOCUMENT) it.next()
            val ns = "http://schemas.android.com/apk/res/android"
            assertEquals("accessibility-service", it.name)
            assertFalse(it.getAttributeBooleanValue(ns, "canRetrieveWindowContent", false))
            assertTrue(it.getAttributeBooleanValue(ns, "canRequestFilterKeyEvents", false))
            // The runtime filter flag is requested only after explicit in-app choice.
            assertNull(it.getAttributeValue(ns, "accessibilityFlags"))
        }
        assertFalse(HomeKeyCompatibility.armed(ctx))
        assertFalse(HomeKeyCompatibility.systemPermissionEnabled(ctx))
    }

    @Test fun shellHomeParserRequiresExactlyOneSafeComponent() {
        assertEquals("com.google.android.tvlauncher/com.google.android.tvlauncher.MainActivity",
            LocalAdbShellBridge.parseHomeComponent("priority=0 preferredOrder=0 match=0x100000 specificIndex=-1 isDefault=true\ncom.google.android.tvlauncher/.MainActivity\n"))
        assertEquals("com.google.android.tvlauncher/com.google.android.tvlauncher.MainActivity",
            LocalAdbShellBridge.parseHomeComponent("priority=0 preferredOrder=0 match=0x100000 specificIndex=-1 isDefault=true\ncom.google.android.tvlauncher/com.google.android.tvlauncher.MainActivity\n"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("Error: unresolved\ncom.google.android.tvlauncher/.MainActivity"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("Success"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("com.one.launcher/.Main\ncom.two.launcher/.Main"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("com.one.launcher/.Main;pm disable bad"))
        assertNull(LocalAdbShellBridge.parseHomeComponent("No activity found"))
    }

    @Test fun shellHomeQueryMustBeCompleteAndBothPackagesUnambiguous() {
        val stock = "com.stock.launcher/com.stock.launcher.Main"
        val own = "com.rftv.launcher/com.rftv.launcher.MainActivity"
        val metadata = " priority=0 preferredOrder=0 match=0x100000 specificIndex=-1 isDefault=true"
        fun output(vararg rows: String) = rows.mapIndexed { i, component ->
            " Activity #$i:\n$metadata\n $component"
        }.joinToString("\n", prefix = "${rows.size} activities found:\n")
        val normal = output("com.stock.launcher/.Main", own)
        val candidates = LocalAdbShellBridge.parseHomeCandidates(normal)
        assertEquals(listOf(stock, own), candidates)
        assertTrue(LocalAdbShellBridge.uniqueHomeForPackage(candidates, stock))
        assertTrue(LocalAdbShellBridge.uniqueHomeForPackage(candidates, own))
        val stockMulti = LocalAdbShellBridge.parseHomeCandidates(output(stock, "com.stock.launcher/.AnotherHome", own))
        assertFalse(LocalAdbShellBridge.uniqueHomeForPackage(stockMulti, stock))
        assertTrue(LocalAdbShellBridge.uniqueHomeForPackage(stockMulti, own))
        val ownMulti = LocalAdbShellBridge.parseHomeCandidates(output(stock, own, "com.rftv.launcher/.Second"))
        assertTrue(LocalAdbShellBridge.uniqueHomeForPackage(ownMulti, stock))
        assertFalse(LocalAdbShellBridge.uniqueHomeForPackage(ownMulti, own))
        assertFalse(LocalAdbShellBridge.uniqueHomeForPackage(candidates, "com.stock.launcher/.Wrong"))
        assertNull(LocalAdbShellBridge.parseHomeCandidates(normal.replace("2 activities", "3 activities")))
        assertNull(LocalAdbShellBridge.parseHomeCandidates(normal.replace("Activity #1", "Activity #0")))
        assertNull(LocalAdbShellBridge.parseHomeCandidates(normal + "\nError: incomplete response"))
        assertNull(LocalAdbShellBridge.parseHomeCandidates(output(stock, stock, own)))
        assertNull(LocalAdbShellBridge.parseHomeCandidates("No activities found"))
        assertNull(LocalAdbShellBridge.parseHomeCandidates("com.stock.launcher/.Main\ncom.rftv.launcher/.MainActivity"))
        assertFalse(LocalAdbShellBridge.uniqueHomeForPackage(null, stock))
    }

    @Test fun shellAssignmentRejectsNonOwnerOrAmbiguousUser() {
        assertTrue(LocalAdbShellBridge.isHomeUserZero("0\r\n"))
        assertFalse(LocalAdbShellBridge.isHomeUserZero("10\n"))
        assertFalse(LocalAdbShellBridge.isHomeUserZero("0\n10\n"))
        assertFalse(LocalAdbShellBridge.isHomeUserZero("Error: user unavailable"))
        assertFalse(LocalAdbShellBridge.isHomeUserZero(null))
    }


    @Test fun emulatorShellCandidateQueryIsReadableWithoutChangingHome() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun shell(command: String): String =
            android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
                .bufferedReader().use { it.readText() }
        val ctx = instrumentation.targetContext
        val ownerBefore = shell("cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME")
        assertTrue(LocalAdbShellBridge.isHomeUserZero(shell("am get-current-user")))
        val output = shell("cmd package query-activities --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME")
        val own = ComponentName(ctx, MainActivity::class.java).flattenToString()
        assertTrue("Expected strict complete HOME candidate list on the test emulator: $output",
            LocalAdbShellBridge.uniqueHomeForPackage(LocalAdbShellBridge.parseHomeCandidates(output), own))
        val ownerAfter = shell("cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME")
        assertEquals("Read-only queries must not change HOME", ownerBefore.trim(), ownerAfter.trim())
    }

}
