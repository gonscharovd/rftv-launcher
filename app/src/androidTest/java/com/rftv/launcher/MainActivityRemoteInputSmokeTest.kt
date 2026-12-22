package com.rftv.launcher

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import java.util.concurrent.atomic.AtomicReference
import java.util.regex.Pattern
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityRemoteInputSmokeTest {

    private val instrumentation
        get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun dockMovesInBothDirectionsAndCatalogBackRestoresAllAppsFocus() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            val allApps = waitForView(decor, ALL_APPS_TAG)
            waitForDockFavorite(allApps) // Wait for the actual favorite sibling, not any tagged descendant.
            val dockRow = allApps.parent as View
            val expectedInitialDockFocus = (dockRow as? ViewGroup)?.getChildAt(0)
            assertNotNull("The Dock must contain its first favorite tile", expectedInitialDockFocus)
            val actualInitialDockFocus = waitUntil("MainActivity must initially focus the first favorite Dock tile") {
                focusedView(decor)?.takeIf { it === expectedInitialDockFocus }
            }
            assertSame("Initial focus must land on the first favorite Dock tile", expectedInitialDockFocus, actualInitialDockFocus)
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            assertSame("LEFT at the first Dock tile must not escape the Dock", expectedInitialDockFocus, focusedView(decor))
            val previousDockTile = previousDockFavorite(allApps)
            assertNotSame("All apps must have a favorite immediately before it", allApps, previousDockTile)

            focus(allApps)
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            assertSame("LEFT from All apps must focus the previous Dock tile", previousDockTile, focusedView(decor))

            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertSame("RIGHT must return to the All apps Dock tile", allApps, focusedView(decor))
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertSame("RIGHT at the Dock boundary must not escape to another surface", allApps, focusedView(decor))

            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val catalogFocus = waitUntil("the catalog must focus a real installed application tile") {
                focusedView(decor)?.takeIf { focused ->
                    focused !== allApps &&
                        focused.tag is String &&
                        focused.contentDescription != null &&
                        isDescendantOf(focused, decor)
                }
            }
            assertTrue("Catalog focus must be a real app tile", catalogFocus.tag is String)
            val grid = catalogFocus.parent as? android.widget.GridLayout
            assertNotNull("Catalog app tiles must be direct children of the app grid", grid)
            val appGrid = grid!!
            val nextCatalogTile = appGrid.getChildAt(appGrid.indexOfChild(catalogFocus) + 1)
            assertNotNull("The first catalog row must contain a horizontal neighbour", nextCatalogTile)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertSame("RIGHT must move to the adjacent catalog app", nextCatalogTile, focusedView(decor))
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            assertSame("LEFT must return to the original catalog app", catalogFocus, focusedView(decor))

            val nextRowTile = appGrid.getChildAt(appGrid.indexOfChild(catalogFocus) + appGrid.columnCount)
            assertNotNull("The catalog must contain a tile in the next row", nextRowTile)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            assertSame("DOWN must move to the corresponding tile in the next catalog row", nextRowTile, focusedView(decor))
            press(KeyEvent.KEYCODE_DPAD_UP)
            assertSame("UP must return to the original catalog row", catalogFocus, focusedView(decor))

            val rightBoundaryTile = appGrid.getChildAt(minOf(appGrid.columnCount - 1, appGrid.childCount - 1))
            focus(rightBoundaryTile)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertSame("RIGHT at the catalog row boundary must not wrap or escape", rightBoundaryTile, focusedView(decor))

            val bottomBoundaryTile = appGrid.getChildAt(appGrid.childCount - 1)
            focus(bottomBoundaryTile)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            assertSame("DOWN at the catalog grid boundary must not escape to another surface", bottomBoundaryTile, focusedView(decor))
            focus(catalogFocus)

            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from the catalog must restore the All apps Dock tile") {
                findViewOnMain(decor) { it.tag == ALL_APPS_TAG }?.hasFocus() == true
            }
            assertSame(findViewOnMain(decor) { it.tag == ALL_APPS_TAG }, focusedView(decor))
        }
    }

    @Test
    fun controlCenterMovesFocusAndBackRestoresTheExactTriggerAcrossRepeatedOpenClose() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)

            repeat(2) {
                focus(trigger)
                press(KeyEvent.KEYCODE_DPAD_CENTER)

                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                val firstFocus = waitUntil("Control Center must acquire focus inside its overlay") {
                    focusedView(decor)?.takeIf { isDescendantOf(it, overlay) }
                }
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                val secondFocus = focusedView(decor)
                assertNotNull("DPAD_RIGHT must leave a focused Control Center item", secondFocus)
                assertNotSame("DPAD_RIGHT must move to another Control Center tile", firstFocus, secondFocus)
                assertTrue("Focus must remain inside Control Center", isDescendantOf(secondFocus!!, overlay))

                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back must restore focus to the exact Control Center trigger") {
                    trigger.hasFocus() && findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG } == null
                }
                assertSame(trigger, focusedView(decor))
            }
        }
    }

    @Test
    fun settingsSidebarMovesFocusWithDpadAfterOpeningFromControlCenter() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            focus(trigger)
            press(KeyEvent.KEYCODE_ENTER)

            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val settingsTile = waitUntil("Control Center must expose the launcher Settings tile") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            }
            focus(settingsTile)
            press(KeyEvent.KEYCODE_DPAD_CENTER)

            val firstSettingsFocus = waitUntil("Settings must establish an initial focus") {
                focusedView(decor)?.takeIf { isDescendantOf(it, decor) && it !== settingsTile }
            }
            val appearanceSection = waitUntil("Settings must expose the initial Appearance navigation item") {
                findViewOnMain(decor) { view ->
                    view is android.widget.LinearLayout && view.isFocusable && findView(view) {
                        it is android.widget.TextView && it.text == "Внешний вид"
                    } != null
                }
            }
            assertSame("Settings must initially focus the Appearance section", appearanceSection, firstSettingsFocus)

            press(KeyEvent.KEYCODE_DPAD_DOWN)
            val nextSettingsFocus = focusedView(decor)
            val applicationsSection = waitUntil("Settings must expose the Applications navigation item") {
                findViewOnMain(decor) { view ->
                    view is android.widget.LinearLayout && view.isFocusable && findView(view) {
                        it is android.widget.TextView && it.text == "Приложения"
                    } != null
                }
            }
            assertSame("DPAD_DOWN must move focus from Appearance to Applications", applicationsSection, nextSettingsFocus)
            assertTrue("Settings focus must remain inside the Activity window", isDescendantOf(nextSettingsFocus!!, decor))

            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            val appCatalogEntry = waitUntil("the Applications section must expose its catalog subpage") {
                findViewOnMain(decor) { it.tag == SETTINGS_APP_CATALOG_TAG }
            }
            assertSame("RIGHT from the Settings sidebar must enter its detail column", appCatalogEntry, focusedView(decor))

            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("the Settings catalog subpage must open") {
                focusedView(decor)?.takeIf { it !== appCatalogEntry && isDescendantOf(it, decor) }
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from the Settings subpage must restore its exact entry tile") {
                findViewOnMain(decor) { it.tag == SETTINGS_APP_CATALOG_TAG }?.hasFocus() == true
            }
        }
    }

    @Test
    fun dockActionsDialogDismissesWithBackAndRestoresTheFocusedTile() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            val allApps = waitForView(decor, ALL_APPS_TAG)
            val dockTile = waitForDockFavorite(allApps)
            assertTrue("The selected Dock favorite must be a direct sibling of All apps", dockTile.parent === allApps.parent)

            focus(dockTile)
            instrumentation.runOnMainSync {
                assertTrue("The focused Dock tile must expose its actions dialog", dockTile.performLongClick())
            }
            waitUntilTrue("The Dock actions dialog must take window focus") {
                !activity.hasWindowFocus()
            }

            val device = UiDevice.getInstance(instrumentation)
            assertTrue(
                "The Dock actions dialog must expose its Cancel button",
                device.wait(Until.hasObject(By.text(Pattern.compile("(?i)отмена"))), WAIT_TIMEOUT_MS)
            )
            val cancelButton = device.findObject(By.text(Pattern.compile("(?i)отмена")) )
            var attempts = 0
            while (!cancelButton.isFocused && attempts < 5) {
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                attempts++
            }
            assertTrue("DPAD navigation must reach the dialog Cancel button", cancelButton.isFocused)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("OK must dismiss the dialog and restore the original Dock focus") {
                activity.hasWindowFocus() && focusedView(decor) === dockTile
            }

            instrumentation.runOnMainSync {
                assertTrue("The Dock actions dialog must reopen for Back coverage", dockTile.performLongClick())
            }
            assertTrue(
                "The Dock actions dialog must reopen",
                device.wait(Until.hasObject(By.text("Отмена")), WAIT_TIMEOUT_MS)
            )
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back must dismiss the dialog and restore the original Dock focus") {
                activity.hasWindowFocus() && focusedView(decor) === dockTile
            }
        }
    }

    @Test
    fun screensaverLaunchesAndDismissesOnOrdinaryRemoteInput() {
        withMainActivity { activity ->
            val monitor = instrumentation.addMonitor(ScreensaverActivity::class.java.name, null, false)
            var screensaver: ScreensaverActivity? = null
            try {
                val decor = activity.window.decorView
                val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                focus(trigger)
                press(KeyEvent.KEYCODE_DPAD_CENTER)

                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                val screensaverTile = waitUntil("Control Center must expose the Screensaver tile") {
                    findViewOnMain(overlay) { it.contentDescription == "Заставка" }
                }
                focus(screensaverTile)
                press(KeyEvent.KEYCODE_DPAD_CENTER)

                screensaver = instrumentation.waitForMonitorWithTimeout(monitor, WAIT_TIMEOUT_MS)
                    as? ScreensaverActivity
                assertNotNull("Selecting Screensaver must launch ScreensaverActivity", screensaver)
                waitUntilTrue("ScreensaverActivity must receive window focus before remote input") {
                    screensaver!!.hasWindowFocus()
                }

                press(KeyEvent.KEYCODE_DPAD_LEFT)
                waitUntilTrue("An ordinary remote key must dismiss the ScreensaverActivity") {
                    screensaver!!.isFinishing || screensaver.isDestroyed
                }
                waitUntilTrue("MainActivity must regain window focus after dismissing the screensaver") {
                    activity.hasWindowFocus()
                }
                assertEquals("One remote action must not launch duplicate ScreensaverActivity instances", 1, monitor.hits)
            } finally {
                instrumentation.runOnMainSync { screensaver?.finish() }
                instrumentation.removeMonitor(monitor)
            }
        }
    }

    private fun withMainActivity(block: (Activity) -> Unit) {
        val context = instrumentation.targetContext
        val preferences = context.getSharedPreferences(
            "rftv_preferences",
            android.content.Context.MODE_PRIVATE
        )
        // Tests need deterministic favorites, but must never leave test state in app preferences.
        val originalPreferences = preferences.all
        var activity: Activity? = null
        try {
            seedLaunchableFavorites(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val launchedActivity = instrumentation.startActivitySync(intent)
            activity = launchedActivity
            instrumentation.waitForIdleSync()
            assertTrue("MainActivity must remain active after launch", !launchedActivity.isFinishing)
            block(launchedActivity)
        } finally {
            activity?.let { launched ->
                instrumentation.runOnMainSync { launched.finish() }
                instrumentation.waitForIdleSync()
            }
            // Restore the complete original preference snapshot, including absent keys and
            // values written by MainActivity while the test was running.
            val restore = preferences.edit().clear()
            originalPreferences.forEach { (key, value) ->
                when (value) {
                    is String -> restore.putString(key, value)
                    is Boolean -> restore.putBoolean(key, value)
                    is Int -> restore.putInt(key, value)
                    is Long -> restore.putLong(key, value)
                    is Float -> restore.putFloat(key, value)
                    is Set<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        restore.putStringSet(key, value as Set<String>)
                    }
                }
            }
            check(restore.commit()) { "Failed to restore original RFTV preferences after instrumentation test" }
        }
    }

    private fun seedLaunchableFavorites(context: android.content.Context) {
        val packageManager = context.packageManager
        val preferences = context.getSharedPreferences(
            "rftv_preferences",
            android.content.Context.MODE_PRIVATE
        )
        val hiddenPackages = preferences.getStringSet("hidden_packages", emptySet()) ?: emptySet()
        // Mirror MainActivity's inventory source and launchability checks exactly.
        val favorites = packageManager.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA)
            .asSequence()
            .filter { it.packageName != context.packageName }
            .filter { it.packageName !in hiddenPackages }
            .mapNotNull { application ->
                val packageName = application.packageName
                val launchIntent = packageManager.getLeanbackLaunchIntentForPackage(packageName)
                    ?: packageManager.getLaunchIntentForPackage(packageName)
                packageName.takeIf { launchIntent != null }
            }
            .distinct()
            .sorted()
            .take(7)
            .toList()
        check(favorites.size == 7) {
            "The API 28 TV emulator must provide at least seven launchable, visible apps for deterministic Dock and catalog coverage; found ${favorites.size}"
        }
        check(preferences.edit()
            .putString("favorite_packages_order", favorites.joinToString("|"))
            .putBoolean("favorites_initialized", false)
            .commit()) {
            "Failed to seed deterministic Dock favorites before MainActivity launch"
        }
    }

    private fun waitForView(root: View, tag: String): View =
        waitUntil("view with tag '$tag' must be present") {
            findViewOnMain(root) { it.tag == tag }
        }

    private fun waitForDockFavorite(allApps: View): View {
        val deadline = SystemClock.elapsedRealtime() + WAIT_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            val result = AtomicReference<View?>()
            instrumentation.runOnMainSync {
                val row = allApps.parent as? ViewGroup
                val index = row?.indexOfChild(allApps) ?: -1
                if (row != null && index > 0) {
                    result.set(row.getChildAt(index - 1).takeIf {
                        it.tag is String && it.tag != ALL_APPS_TAG
                    })
                }
            }
            result.get()?.let { return it }
            instrumentation.waitForIdleSync()
            SystemClock.sleep(POLL_INTERVAL_MS)
        }

        val context = instrumentation.targetContext
        val preferences = context.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
        val storedFavorites = preferences.getString("favorite_packages_order", "").orEmpty()
        val hiddenPackages = preferences.getStringSet("hidden_packages", emptySet()) ?: emptySet()
        val packageManager = context.packageManager
        val launchablePackages = packageManager
            .getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA)
            .asSequence()
            .filter { it.packageName != context.packageName }
            .filter { application ->
                packageManager.getLeanbackLaunchIntentForPackage(application.packageName) != null ||
                    packageManager.getLaunchIntentForPackage(application.packageName) != null
            }
            .map { it.packageName }
            .toList()
        val rowState = AtomicReference("unavailable")
        instrumentation.runOnMainSync {
            val row = allApps.parent as? ViewGroup
            rowState.set(
                if (row == null) "parent=${allApps.parent?.javaClass?.name}"
                else "childCount=${row.childCount}, index=${row.indexOfChild(allApps)}, tags=" +
                    (0 until row.childCount).joinToString(",") { row.getChildAt(it).tag?.toString() ?: "<null>" }
            )
        }
        var owner: android.content.Context? = allApps.context
        while (owner != null && owner !is Activity) {
            owner = (owner as? android.content.ContextWrapper)?.baseContext
        }
        fun readActivityField(name: String): Any? = runCatching {
            val activity = owner ?: return@runCatching null
            activity.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(activity)
        }.getOrNull()
        fun packageNames(value: Any?): List<String> = (value as? List<*>)?.mapNotNull { app ->
            app?.javaClass?.getDeclaredField("packageName")?.let { field ->
                field.isAccessible = true
                field.get(app) as? String
            }
        }.orEmpty()
        val runtimeInstalled = packageNames(readActivityField("installedApps"))
        val runtimeFavorites = (readActivityField("favoritePackages") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val runtimeHidden = (readActivityField("hiddenPackages") as? Set<*>)?.filterIsInstance<String>().orEmpty()
        val runtimePage = readActivityField("page")
        throw AssertionError(
            "Dock favorite missing. storedFavorites=$storedFavorites; hiddenPackages=$hiddenPackages; " +
                "launchablePackageCount=${launchablePackages.size}; launchableSample=${launchablePackages.take(12)}; " +
                "runtimeInstalledCount=${runtimeInstalled.size}; runtimeInstalledSample=${runtimeInstalled.take(20)}; " +
                "runtimeFavorites=$runtimeFavorites; runtimeHidden=$runtimeHidden; runtimePage=$runtimePage; " +
                "favoriteIntersection=${runtimeFavorites.intersect(runtimeInstalled.toSet())}; dockRow={$rowState}"
        )
    }

    private fun previousDockFavorite(allApps: View): View {
        val result = AtomicReference<View?>()
        instrumentation.runOnMainSync {
            val row = allApps.parent as? ViewGroup
                ?: throw AssertionError("All apps must be a direct child of the Dock row")
            val allAppsIndex = row.indexOfChild(allApps)
            assertTrue("All apps must have a favorite immediately before it", allAppsIndex > 0)
            val previous = row.getChildAt(allAppsIndex - 1)
            assertTrue(
                "The previous Dock sibling must be a launchable favorite",
                previous.tag is String && previous.tag != ALL_APPS_TAG
            )
            result.set(previous)
        }
        return result.get() ?: throw AssertionError("The previous Dock favorite must exist")
    }

    private fun focusedView(root: View): View? {
        val result = AtomicReference<View?>()
        instrumentation.runOnMainSync { result.set(root.findFocus()) }
        return result.get()
    }

    private fun focusSearch(view: View, direction: Int): View? {
        val result = AtomicReference<View?>()
        instrumentation.runOnMainSync { result.set(view.focusSearch(direction)) }
        return result.get()
    }

    private fun findViewOnMain(root: View, predicate: (View) -> Boolean): View? {
        val result = AtomicReference<View?>()
        instrumentation.runOnMainSync { result.set(findView(root, predicate)) }
        return result.get()
    }

    private fun focus(view: View) {
        instrumentation.runOnMainSync {
            assertTrue("Expected view must be visible and focusable: tag=${view.tag}", view.requestFocus())
        }
        instrumentation.waitForIdleSync()
        assertSame(view, focusedView(view.rootView))
    }

    private fun press(keyCode: Int) {
        // UiAutomation.sendKeyDownUpSync injects from the instrumentation UID and
        // requires INJECT_EVENTS on API 28. Run the Android input command as shell
        // through UiDevice so the test exercises the same global remote-key path.
        UiDevice.getInstance(instrumentation).executeShellCommand("input keyevent $keyCode")
        instrumentation.waitForIdleSync()
    }

    private fun waitUntil(description: String, condition: () -> View?): View {
        val deadline = SystemClock.elapsedRealtime() + WAIT_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            condition()?.let { return it }
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        val result = condition()
        assertNotNull("Timed out: $description", result)
        return result!!
    }

    private fun waitUntilTrue(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + WAIT_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            if (condition()) return
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        assertTrue("Timed out: $description", condition())
    }

    private fun findView(root: View, predicate: (View) -> Boolean): View? {
        if (predicate(root)) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findView(root.getChildAt(index), predicate)?.let { return it }
            }
        }
        return null
    }

    private fun isDescendantOf(view: View, container: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current === container) return true
            current = current.parent as? View
        }
        return false
    }

    private companion object {
        const val ALL_APPS_TAG = "rftv-all-apps-trigger"
        const val CONTROL_CENTER_TRIGGER_TAG = "rftv-control-center-trigger"
        const val CONTROL_CENTER_TAG = "rftv-control-center"
        const val SETTINGS_APP_CATALOG_TAG = "settings:return:app-catalog"
        const val WAIT_TIMEOUT_MS = 30_000L
        const val POLL_INTERVAL_MS = 50L
    }
}
