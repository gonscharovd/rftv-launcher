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
            assertEquals("Do not delay the narrow window event", 0,
                it.getAttributeIntValue(ns, "notificationTimeout", -1))
            assertFalse(it.getAttributeBooleanValue(ns, "canRetrieveWindowContent", false))
            assertFalse(it.getAttributeBooleanValue(ns, "canRequestFilterKeyEvents", false))
            assertNull(it.getAttributeValue(ns, "accessibilityFlags"))
        }
        // CI has not enabled the service; installing RFTV must not grant permission.
        val setup = HomeCompatibility.setupState(ctx)
        assertNotEquals(HomeCompatibilityPolicy.SwitchState.ON, setup.configured)
        assertFalse(setup.bound)
        assertFalse(setup.scopeReady)
    }

    @Test fun redirectLaunchRequestsNoTransitionAnimationAndOnlyOwnHome() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = HomeCompatibilityService.redirectIntent(ctx)
        assertEquals(android.content.Intent.ACTION_MAIN, intent.action)
        assertEquals(setOf(android.content.Intent.CATEGORY_HOME), intent.categories)
        assertEquals(ComponentName(ctx, MainActivity::class.java), intent.component)
        assertEquals(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION,
            intent.flags)
        assertNull(intent.extras)
    }

    @Test fun onlyOneAccessibilityServiceAndNoActiveConnectionOnFreshInstall() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val services = ctx.packageManager.queryIntentServices(
            android.content.Intent(android.accessibilityservice.AccessibilityService.SERVICE_INTERFACE)
                .setPackage(ctx.packageName), 0)
        assertEquals(listOf(HomeCompatibilityService::class.java.name),
            services.map { it.serviceInfo.name })
        assertNull(HomeCompatibilityService.connectedTarget)
        assertFalse(HomeCompatibilityService.isBound)
    }

    @Test fun actualStockHomeWindowReturnsToRftvWithoutChangingDefault() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        val automation = instrumentation.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        fun shell(command: String): String =
            android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
                .bufferedReader().use { it.readText().trim() }
        // Never change real-device settings, even if this suite is run manually.
        org.junit.Assume.assumeTrue(shell("getprop ro.kernel.qemu") == "1")
        val enabledBefore = shell("settings get secure enabled_accessibility_services")
        val accessibilityBefore = shell("settings get secure accessibility_enabled")
        org.junit.Assume.assumeTrue(enabledBefore == "null" || enabledBefore.isEmpty())
        fun restoreSetting(key: String, value: String) {
            if (value == "null") shell("settings delete secure $key")
            else shell("settings put secure $key '$value'")
        }
        fun waitFor(message: String, predicate: () -> Boolean) {
            val deadline = android.os.SystemClock.elapsedRealtime() + 15_000
            while (android.os.SystemClock.elapsedRealtime() < deadline) {
                if (predicate()) return
                android.os.SystemClock.sleep(250)
            }
            assertTrue(message + "\nFocus: " + shell("dumpsys -t 3 window").lineSequence()
                .filter { it.contains("mCurrentFocus=") }.joinToString("\n"), predicate())
        }
        // On TV this is commonly com.android.tv.settings, not phone Settings.
        // On Android 11 the current focus may be in the display section rather
        // than the filtered "windows" dump. Read only the focus lines.
        fun focusReport(): String = shell("dumpsys -t 3 window").lineSequence()
            .filter { it.contains("mCurrentFocus=") }.joinToString("\n")
        fun focusedPackage(packageName: String): Boolean =
            focusReport().lineSequence().any { it.contains("$packageName/") }
        val homeBefore = shell("cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME")
        val stock = requireNotNull(HomeCompatibility.automaticCandidate(ctx)) { "No unambiguous safe emulator stock HOME" }
        val service = ComponentName(ctx, HomeCompatibilityService::class.java).flattenToString()
        val settings = requireNotNull(ctx.packageManager.resolveActivity(
            android.content.Intent(android.provider.Settings.ACTION_SETTINGS),
            PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo)
        val settingsComponent = ComponentName(settings.packageName, settings.name)
        assertTrue(settings.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0)
        assertNotEquals(stock.component.packageName, settings.packageName)
        assertNotEquals(ctx.packageName, settings.packageName)
        fun mark(stage: String) { android.util.Log.i("RFTV_HOME_TEST", stage) }
        try {
            mark("Starting resolved Settings: $settingsComponent")
            val startSettings = shell("am start -a android.settings.SETTINGS -n " + settingsComponent.flattenToString())
            waitFor("Start in resolved system Settings: $settingsComponent; $startSettings") {
                focusedPackage(settings.packageName)
            }
            mark("Settings focused; arming stock HOME: " + stock.component.flattenToString())
            assertTrue(HomeCompatibility.arm(ctx, stock.component))
            mark("Test permission setup")
            shell("settings put secure enabled_accessibility_services $service")
            shell("settings put secure accessibility_enabled 1")
            mark("Waiting for service binding")
            waitFor("Enabled service must actually bind") {
                HomeCompatibilityService.connectedTarget == stock.component.flattenToString()
            }
            val setup = HomeCompatibility.setupState(ctx)
            assertEquals(HomeCompatibilityPolicy.SwitchState.ON, setup.configured)
            assertTrue(setup.bound)
            assertTrue(setup.scopeReady)
            assertTrue(HomeCompatibility.diagnosticSummary(ctx, setup).contains("Переключатель в ТВ: включён"))
            // Non-HOME system activity stays in front; only the real stock HOME window redirects.
            assertTrue("Unexpected focus: " + focusReport(), focusedPackage(settings.packageName))
            // Do not wait for the stock activity to draw: the service deliberately
            // moves it to the background, so am start -W can stall on newer Android.
            // Verify the visible result independently with bounded window dumps.
            mark("Service connected; launching actual stock HOME")
            val redirectTestStart = android.os.SystemClock.elapsedRealtime()
            val startStock = shell("am start -a android.intent.action.MAIN -c android.intent.category.HOME -n " +
                stock.component.flattenToString())
            mark("Stock start returned: $startStock")
            assertFalse("Stock HOME launch failed: $startStock", startStock.contains("Error:"))
            waitFor("Actual stock HOME window should bring RFTV forward") { focusedPackage(ctx.packageName) }
            mark("RFTV focused; end-to-end emulator shell/focus observation: " +
                (android.os.SystemClock.elapsedRealtime() - redirectTestStart) + " ms (not a display frame measurement)")
            assertEquals(homeBefore, shell("cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME"))
            // Exercise the same disarm entry used by the stock-return button.
            assertTrue(HomeCompatibility.disarmForStockReturn(ctx))
            waitFor("Stock return disconnects the redirect service") {
                HomeCompatibilityService.connectedTarget == null && HomeCompatibility.selected(ctx) == null
            }
            assertFalse(HomeCompatibility.preferences(ctx).contains(HomeCompatibility.TARGET))
            shell("am start -a android.intent.action.MAIN -c android.intent.category.HOME -n " + stock.component.flattenToString())
            waitFor("Stock HOME remains usable after disarming") { focusedPackage(stock.component.packageName) }
            android.os.SystemClock.sleep(1200)
            assertTrue("No delayed RFTV redirect", focusedPackage(stock.component.packageName))
            assertEquals(homeBefore, shell("cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME"))
            mark("Stock return verified")
        } finally {
            mark("Restoring emulator service settings")
            HomeCompatibility.clear(ctx)
            restoreSetting("enabled_accessibility_services", enabledBefore)
            restoreSetting("accessibility_enabled", accessibilityBefore)
            waitFor("Service disconnected after test") { HomeCompatibilityService.connectedTarget == null }
            shell("am start -a android.settings.SETTINGS")
            mark("Restored")
        }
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
