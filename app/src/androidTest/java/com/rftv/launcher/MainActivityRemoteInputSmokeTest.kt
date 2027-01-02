package com.rftv.launcher

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import android.view.ViewGroup
import java.util.concurrent.atomic.AtomicReference
import java.util.regex.Pattern
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityRemoteInputSmokeTest {

    private val instrumentation
        get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun cleanupConfirmationsRequireFreshRemoteConsent() {
        for (scale in listOf(50, 125)) withMainActivity(launcherScale = scale, seedFavorites = false) { activity ->
            val launcher = activity as MainActivity
            val confirms = java.util.concurrent.atomic.AtomicInteger()
            val cancels = java.util.concurrent.atomic.AtomicInteger()
            val warning = AtomicReference<android.app.AlertDialog?>()
            val trigger = AtomicReference<android.widget.Button>()
            val host = AtomicReference<android.app.Dialog>()
            fun open(mode: Int): android.app.AlertDialog = when (mode) {
                0 -> launcher.confirmYellowPackageDisable("Fixture only", { cancels.incrementAndGet() }, { confirms.incrementAndGet() })
                1 -> launcher.confirmAutomaticCleanup("• Fixture only") { confirms.incrementAndGet() }
                2 -> launcher.confirmHomePreferenceChange(false, "Fixture launcher") { confirms.incrementAndGet() }
                3 -> launcher.confirmHomePreferenceChange(true, "Fixture launcher") { confirms.incrementAndGet() }
                4 -> launcher.confirmHomeCompatibilityEnable { confirms.incrementAndGet() }
                else -> launcher.confirmStockHomeReturn { confirms.incrementAndGet() }
            }
            fun focused(which: Int): Boolean {
                val result = java.util.concurrent.atomic.AtomicBoolean()
                instrumentation.runOnMainSync {
                    val dialog = warning.get()
                    result.set(dialog?.window?.decorView?.hasWindowFocus() == true &&
                        dialog.getButton(which)?.hasFocus() == true)
                }
                return result.get()
            }
            for (mode in 0..5) {
                val before = confirms.get()
                instrumentation.runOnMainSync {
                    val parent = android.app.Dialog(launcher)
                    val button = android.widget.Button(launcher).apply {
                        text = "Fixture"
                        isFocusable = true
                        setOnKeyListener { _, key, event ->
                            if (key != KeyEvent.KEYCODE_DPAD_CENTER) false
                            else {
                                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                                    warning.set(open(mode))
                                }
                                true
                            }
                        }
                    }
                    parent.setContentView(button)
                    parent.show()
                    button.requestFocus()
                    host.set(parent)
                    trigger.set(button)
                }
                try {
                    waitUntilTrue("Fixture focused before held OK") { trigger.get().hasWindowFocus() && trigger.get().hasFocus() }
                    pressHeld(KeyEvent.KEYCODE_DPAD_CENTER) {
                        waitUntilTrue("Cancel initially focused") { focused(android.app.AlertDialog.BUTTON_NEGATIVE) }
                    }
                    waitUntilTrue("Held repeat and release do not activate the warning") {
                        warning.get()?.isShowing == true && focused(android.app.AlertDialog.BUTTON_NEGATIVE)
                    }
                    assertEquals(before, confirms.get())
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntilTrue("Fresh default OK cancels") { warning.get()?.isShowing == false }
                    assertEquals(before, confirms.get())
                    if (mode == 0) assertEquals(1, cancels.get())

                    instrumentation.runOnMainSync { warning.set(open(mode)) }
                    waitUntilTrue("Cancel focused on reopening") { focused(android.app.AlertDialog.BUTTON_NEGATIVE) }
                    press(KeyEvent.KEYCODE_DPAD_RIGHT)
                    waitUntilTrue("Explicit selection focuses the action") { focused(android.app.AlertDialog.BUTTON_POSITIVE) }
                    press(KeyEvent.KEYCODE_DPAD_LEFT)
                    waitUntilTrue("Left returns to Cancel without changes") { focused(android.app.AlertDialog.BUTTON_NEGATIVE) }
                    assertEquals(before, confirms.get())
                    press(KeyEvent.KEYCODE_DPAD_RIGHT)
                    waitUntilTrue("Right returns to the action") { focused(android.app.AlertDialog.BUTTON_POSITIVE) }
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntilTrue("Deliberate confirmation closes the warning") { warning.get()?.isShowing == false }
                    assertEquals(before + 1, confirms.get())
                } finally {
                    instrumentation.runOnMainSync {
                        warning.get()?.dismiss()
                        host.get()?.dismiss()
                    }
                    waitUntilTrue("Activity focus restored") { launcher.hasWindowFocus() }
                }
            }
        }
    }

    @Test
    fun recoveryDialogRequiresDeliberateRemoteConfirmationForNonemptyPlan() {
        for (scale in listOf(50, 125)) withMainActivity(launcherScale = scale, seedFavorites = false) { activity ->
            val owner = TvManagerPackageController.EnableTarget(2, 1L, "fixture", "fixture-operation")
            val external = TvManagerPackageController.EnableTarget(2, 1L, "fixture", null)
            val scoped = TvManagerPackageController.EnablePlan(
                mapOf("test.fixture.owner" to owner), emptyMap(), 0, true)
            val broad = TvManagerPackageController.EnablePlan(
                mapOf("test.fixture.owner" to owner, "test.fixture.external" to external),
                mapOf("fixture unavailable" to 1), 0, false)
            val confirmations = java.util.concurrent.atomic.AtomicInteger()
            val details = java.util.concurrent.atomic.AtomicInteger()
            val confirmed = AtomicReference<TvManagerPackageController.EnablePlan?>()
            val dark = scale == 125
            fun show(ownedOnly: Boolean, plan: TvManagerPackageController.EnablePlan): android.app.AlertDialog {
                val result = AtomicReference<android.app.AlertDialog>()
                instrumentation.runOnMainSync {
                    result.set(TvRecoveryDialog.show(activity, dark, false, ownedOnly, plan,
                        onConfirm = { chosen -> confirmed.set(chosen); confirmations.incrementAndGet() },
                        onDetails = { details.incrementAndGet() }, onDismiss = {}))
                }
                return result.get()
            }
            fun focused(dialog: android.app.AlertDialog, which: Int): Boolean {
                val result = java.util.concurrent.atomic.AtomicBoolean()
                instrumentation.runOnMainSync {
                    result.set(dialog.window?.decorView?.hasWindowFocus() == true &&
                        dialog.getButton(which)?.hasFocus() == true)
                }
                return result.get()
            }
            fun dismiss(dialog: android.app.AlertDialog) {
                instrumentation.runOnMainSync { if (dialog.isShowing) dialog.dismiss() }
            }
            for (plan in listOf(scoped, broad)) {
                val before = confirmations.get()
                val cancel = show(plan.ownedOnly, plan)
                try {
                    waitUntilTrue("Cancel initially focused at scale $scale") {
                        focused(cancel, android.app.AlertDialog.BUTTON_NEGATIVE)
                    }
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntilTrue("Default OK dismisses without changing packages") { !cancel.isShowing }
                    assertEquals(before, confirmations.get())
                    assertEquals(0, details.get())
                } finally { dismiss(cancel) }

                val accept = show(plan.ownedOnly, plan)
                try {
                    waitUntilTrue("Cancel is initially focused again") {
                        focused(accept, android.app.AlertDialog.BUTTON_NEGATIVE)
                    }
                    press(KeyEvent.KEYCODE_DPAD_RIGHT)
                    waitUntilTrue("Deliberate Right focuses the recovery action") {
                        focused(accept, android.app.AlertDialog.BUTTON_POSITIVE)
                    }
                    press(KeyEvent.KEYCODE_DPAD_LEFT)
                    waitUntilTrue("Left returns to Cancel without changes") {
                        focused(accept, android.app.AlertDialog.BUTTON_NEGATIVE)
                    }
                    assertEquals(before, confirmations.get())
                    press(KeyEvent.KEYCODE_DPAD_RIGHT)
                    waitUntilTrue("Right returns to the recovery action") {
                        focused(accept, android.app.AlertDialog.BUTTON_POSITIVE)
                    }
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntilTrue("One deliberate confirmation closes the preview") { !accept.isShowing }
                    assertEquals(before + 1, confirmations.get())
                    assertEquals(plan, confirmed.get())
                    assertEquals(0, details.get())
                } finally { dismiss(accept) }
            }
            // The helper must never offer an action on missing/empty/mismatched
            // scope; these synthetic previews never reach the real controller.
            for (invalid in listOf(broad, scoped.copy(ready = emptyMap()),
                scoped.copy(ready = mapOf("test.fixture.external" to external)))) {
                val closed = show(true, invalid)
                try {
                    instrumentation.runOnMainSync {
                        assertEquals(View.GONE, closed.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).visibility)
                        val close = closed.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                        assertEquals("Закрыть", close.text.toString())
                        close.requestFocus()
                    }
                    waitUntilTrue("Close is reachable by remote") {
                        focused(closed, android.app.AlertDialog.BUTTON_POSITIVE)
                    }
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntilTrue("Invalid or empty preview closes") { !closed.isShowing }
                    assertEquals(2, confirmations.get())
                    assertEquals(0, details.get())
                } finally { dismiss(closed) }
            }
        }
    }

    @Test
    fun ordinaryTvManagerHidesDiagnosticsButKeepsSafetyAndRecovery() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                instrumentation.runOnMainSync {
                    launcher.tvManagerTechnicalUiOverrideForTest = false
                    launcher.showTvManagerSettings()
                }
                val recovery = waitForView(decor, "tv-recovery-open")
                assertNull(findViewOnMain(decor) { it.tag == "tv-restore-rftv" || it.tag == "tv-enable-all" })
                assertNull(findViewOnMain(decor) { it.tag == "tv-manager-journal" })
                val reads = java.util.concurrent.atomic.AtomicInteger()
                launcher.beforeRecoveryPreviewForTest = { reads.incrementAndGet() }
                focus(recovery)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val scoped = waitForView(decor, "tv-restore-rftv") as TextView
                val broad = waitForView(decor, "tv-enable-all") as TextView
                waitUntilTrue("Recommended recovery gets focus at $scale%") { focusedView(decor) === scoped }
                assertTrue(scoped.text.contains("рекомендуется"))
                assertTrue(broad.text.contains("до RFTV"))
                assertEquals("Opening choices is not a recovery operation", 0, reads.get())
                recordBounds("Рекомендуемое восстановление $scale%", listOf(scoped))
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                waitUntilTrue("Broader recovery is deliberate and reachable") { focusedView(decor) === broad }
                recordBounds("Расширенное восстановление $scale%", listOf(broad))
                launcher.beforeRecoveryPreviewForTest = null
                instrumentation.runOnMainSync { launcher.openManualInventoryFromSettings() }
                waitForView(decor, "manual-color-guide")
                val inventory = waitForView(decor, "manual-packages")
                waitForView(decor, "manual-package-count")
                assertNull(findViewOnMain(decor) { it.tag == "manual-report" })
                val red = waitForView(decor, "manual-filter:Красные")
                focus(red)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "package-row:RED:" + launcher.packageName)
                val row = waitForView(decor, "package-row:RED:" + launcher.packageName)
                instrumentation.runOnMainSync {
                    val control = findView(row) { it is android.widget.Switch } as android.widget.Switch
                    assertFalse(control.isEnabled || control.isClickable || control.isFocusable)
                    val node = control.createAccessibilityNodeInfo()
                    try {
                        assertTrue(node.isCheckable)
                        assertTrue(node.isChecked)
                        assertFalse(node.isEnabled)
                        val spoken = node.contentDescription.toString()
                        assertTrue(spoken.contains("Красный"))
                        assertTrue(spoken.contains("Защита системы"))
                        assertTrue(spoken.contains("Изменение недоступно"))
                        assertFalse(spoken.contains("Действие:"))
                    } finally { node.recycle() }
                }
                val info = waitForView(decor, "manual-info:" + launcher.packageName)
                instrumentation.runOnMainSync {
                    assertTrue(info.contentDescription.toString().contains("Защита системы"))
                    assertTrue(info.contentDescription.toString().contains("Красный"))
                    val node = info.createAccessibilityNodeInfo()
                    try {
                        assertEquals(android.widget.Button::class.java.name, node.className.toString())
                        assertTrue(node.isEnabled && node.isClickable && node.isFocusable)
                    } finally { node.recycle() }
                }
                focus(info)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "package-purpose")
                val availability = waitForView(decor, "package-availability")
                instrumentation.runOnMainSync {
                    assertNotNull(findView(availability) { it is TextView && it.text == "Защита системы" })
                    assertNotNull(findView(availability) { it is TextView && it.text.contains("Изменение запрещено") })
                    assertNotNull("Ordinary details show the actual package-specific protection reason", findView(availability) {
                        it is TextView && it.text.contains("сам RFTV Launcher")
                    })
                }
                assertNull(findViewOnMain(decor) { it.tag == "package-evidence" || it.tag == "package-diagnostics-toggle" })
                assertNull(findViewOnMain(decor) { it is android.widget.Switch })
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, "manual-package-count")
                assertNull(findViewOnMain(decor) { it.tag == "manual-report" })
            }
        }
    }

    @Test
    fun basicInstalledAppInventoryPreservesEveryLaunchableLabelAndIntent() {
        val context = instrumentation.targetContext
        val pm = context.packageManager
        fun catalog(flags: Int): Pair<Map<String, Pair<String, String>>, Int> {
            val installed = pm.getInstalledApplications(flags).filter { it.packageName != context.packageName }
            val entries = installed.mapNotNull { app ->
                val intent = pm.getLeanbackLaunchIntentForPackage(app.packageName)
                    ?: pm.getLaunchIntentForPackage(app.packageName) ?: return@mapNotNull null
                app.packageName to (pm.getApplicationLabel(app).toString() to intent.toUri(0))
            }.toMap()
            return entries to installed.count { it.metaData != null }
        }
        val (original, originalBundles) = catalog(android.content.pm.PackageManager.GET_META_DATA)
        val (basic, basicBundles) = catalog(0)
        assertTrue("Reference TV emulator must contain launchable apps", original.isNotEmpty())
        assertEquals("Basic read preserves the exact launchable packages, labels and intents", original, basic)
        assertTrue(basicBundles <= originalBundles)
        android.util.Log.i("RFTV_CATALOGUE_METADATA", "Launchable ${basic.size}, metadata bundles ${originalBundles} -> ${basicBundles}")
    }

    @Test
    fun firstRunCanSelectCityOrSkipWithRemoteAtEveryScale() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, firstRunPending = true) { activity ->
                val decor = activity.window.decorView
                val city = waitForView(decor, "first-run-city")
                val home = waitForView(decor, "first-run-home")
                val finish = waitForView(decor, "first-run-finish")
                assertTrue(home.isFocusable && finish.isFocusable)
                focus(city)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val device = UiDevice.getInstance(instrumentation)
                assertTrue(device.wait(Until.hasObject(By.text("Выбрать город")), 5000))
                press(KeyEvent.KEYCODE_BACK)
                if (!device.wait(Until.gone(By.text("Выбрать город")), 1200)) press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("City dialog must close back to setup") { activity.hasWindowFocus() }
                focus(finish)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "rftv-control-center-trigger")
                assertEquals(FirstRunSetupPolicy.DONE, activity.getSharedPreferences(
                    "rftv_preferences", android.content.Context.MODE_PRIVATE)
                    .getString(FirstRunSetupPolicy.KEY, null))
                assertNull(findViewOnMain(decor) { it.tag == "first-run-city" })
            }
        }
    }

    @Test
    fun firstRunHomeRoleRequestUsesSystemConsentAndBack() {
        withMainActivity(firstRunPending = true) { activity ->
            val decor = activity.window.decorView
            val intent = HomeRoleRequestPolicy.requestIntent(activity)
            if (android.os.Build.VERSION.SDK_INT < 29) {
                assertNull(intent)
                return@withMainActivity
            }
            val roles = activity.getSystemService(android.app.role.RoleManager::class.java)
            val role = android.app.role.RoleManager.ROLE_HOME
            if (roles == null || !roles.isRoleAvailable(role) || roles.isRoleHeld(role)) {
                assertNull(intent)
                android.util.Log.i("RFTV_HOME_ROLE", "Role unavailable or already held; settings fallback retained")
                return@withMainActivity
            }
            assertNotNull("Available unheld HOME role must create the system request", intent)
            val systemIntent = roles.createRequestRoleIntent(role)
            assertEquals(systemIntent.action, intent!!.action)
            assertEquals(systemIntent.`package`, intent.`package`)
            focus(waitForView(decor, "first-run-home"))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("System consent screen must take focus") { !activity.hasWindowFocus() }
            val device = UiDevice.getInstance(instrumentation)
            val permissionController = requireNotNull(systemIntent.`package`)
            assertTrue("Real system permission controller must be visible",
                device.wait(Until.hasObject(By.pkg(permissionController)), 8000))
            android.util.Log.i("RFTV_HOME_ROLE", "System consent screen reached without granting role")
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back returns to RFTV setup") { activity.hasWindowFocus() }
            assertFalse("Back must not grant the HOME role", roles.isRoleHeld(role))
            waitForView(decor, "first-run-finish")
        }
    }

    @Test
    fun firstRunWithEmptyCacheAndUnavailableWeatherStillReachesHome() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val previous = cache.all.toMap()
        val failures = java.util.concurrent.atomic.AtomicInteger()
        check(cache.edit().remove("snapshot").commit())
        check(RftvWeatherRepository.setLocation(context, RftvWeatherRepository.Location(
            "Екатеринбург", 56.8389, 60.6057, "Asia/Yekaterinburg")))
        RftvWeatherRepository.providerFailureForTest = {
            failures.incrementAndGet()
            throw java.io.IOException("Weather provider unavailable in test")
        }
        try {
            for (useHome in listOf(false, true)) {
                val before = failures.get()
                withMainActivity(firstRunPending = true, seedFavorites = false) { activity ->
                    val decor = activity.window.decorView
                    val adbAttempt = MainActivity::class.java.getDeclaredField("adbAttempt").apply {
                        isAccessible = true
                    }
                    assertEquals(0, adbAttempt.getInt(activity))
                    if (useHome) {
                        // Deliver the HOME relaunch that Android would send to the selected launcher.
                        instrumentation.runOnMainSync {
                            instrumentation.callActivityOnNewIntent(activity, Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_HOME))
                        }
                    } else {
                        focus(waitForView(decor, "first-run-city"))
                        press(KeyEvent.KEYCODE_DPAD_CENTER)
                        val device = UiDevice.getInstance(instrumentation)
                        assertTrue(device.wait(Until.hasObject(By.text("Выбрать город")), 5000))
                        press(KeyEvent.KEYCODE_BACK)
                        if (!device.wait(Until.gone(By.text("Выбрать город")), 1200)) press(KeyEvent.KEYCODE_BACK)
                        waitUntilTrue("Back returns to setup") { activity.hasWindowFocus() }
                        focus(waitForView(decor, "first-run-finish"))
                        press(KeyEvent.KEYCODE_DPAD_CENTER)
                    }
                    waitForView(decor, "rftv-control-center-trigger")
                    waitUntilTrue("Home shows weather unavailable after all providers fail") {
                        failures.get() >= before + 3 && findViewOnMain(decor) {
                            it is android.widget.TextView && it.text.contains("Погода временно недоступна")
                        } != null
                    }
                    assertEquals(FirstRunSetupPolicy.DONE, activity.getSharedPreferences("rftv_preferences", 0)
                        .getString(FirstRunSetupPolicy.KEY, null))
                    assertEquals(0, adbAttempt.getInt(activity))
                    assertNull(cache.getString("snapshot", null))
                    assertFalse(activity.isFinishing || activity.isDestroyed)
                }
            }
        } finally {
            RftvWeatherRepository.providerFailureForTest = null
            val restore = cache.edit().clear()
            previous.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun freshInstallCanSkipCityWithoutWeatherRequestsAndChooseItLater() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val previous = cache.all.toMap()
        val calls = java.util.concurrent.atomic.AtomicInteger()
        try {
            for (scale in listOf(50, 75, 100, 125)) {
                check(cache.edit().clear().commit())
                RftvWeatherRepository.providerFailureForTest = {
                    calls.incrementAndGet()
                    throw java.io.IOException("No provider request is expected without a city")
                }
                withMainActivity(firstRunPending = true, seedFavorites = false, launcherScale = scale) { activity ->
                    val decor = activity.window.decorView
                    val summary = waitForView(decor, "first-run-city-status") as TextView
                    assertEquals("Город пока не выбран.", summary.text.toString())
                    focus(waitForView(decor, "first-run-finish"))
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    val pill = waitForView(decor, "rftv-home-weather-pill")
                    val status = waitForView(pill, "rftv-home-weather-status") as TextView
                    waitUntilTrue("No-city Home invites city selection") { status.text == "Выбрать город" }
                    assertFalse(RftvWeatherRepository.selectedLocation(context).isConfigured)
                    assertNull(RftvWeatherRepository.cached(context))
                    assertEquals(0, calls.get())
                    focus(pill)
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    val city = waitForView(decor, "system-weather-city")
                    waitUntilTrue("Weather opens the city picker route") { focusedView(decor) === city }
                    assertNull(findViewOnMain(decor) { it.tag == "system-weather-refresh" })
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    val device = UiDevice.getInstance(instrumentation)
                    assertTrue(device.wait(Until.hasObject(By.text("Выбрать город")), WAIT_TIMEOUT_MS))
                    press(KeyEvent.KEYCODE_BACK)
                    if (!device.wait(Until.gone(By.text("Выбрать город")), 1200)) press(KeyEvent.KEYCODE_BACK)
                    waitUntilTrue("Return to city settings") { activity.hasWindowFocus() }
                    assertEquals(0, calls.get())
                    assertNull(cache.getString("snapshot", null))
                }
            }
        } finally {
            RftvWeatherRepository.providerFailureForTest = null
            val restore = cache.edit().clear()
            previous.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun legacyTvSmokeManualCleanupWithoutAdbAndBack() {
        org.junit.Assume.assumeTrue("Minimal Dock fixture for the legacy and modern TV runtime pilots",
            android.os.Build.VERSION.SDK_INT in 24..26 || android.os.Build.VERSION.SDK_INT >= 34)
        withMainActivity(seedFavorites = false) { activity ->
            val decor = activity.window.decorView
            val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            focus(trigger)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val settings = waitUntil("Control Center exposes launcher settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            }
            focus(settings)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val manager = waitUntil("Settings exposes TV Manager") {
                findViewOnMain(decor) { view ->
                    view is android.widget.LinearLayout && view.isFocusable && findView(view) {
                        it is android.widget.TextView && it.text == "ТВ-менеджер"
                    } != null
                }
            }
            focus(manager)
            val entry = waitForView(decor, SettingsNavigationSpec.RETURN_TV_DISABLED)
            focus(entry)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val inventory = waitForView(decor, "manual-packages")
            waitForView(decor, "manual-package-count")
            instrumentation.runOnMainSync {
                assertNotNull(findView(inventory) { it.tag == "package-row:RED:${activity.packageName}" })
                assertNotNull(decor.findViewWithTag<View>("tv-adb-connect"))
                assertNull(findView(inventory) { it is android.widget.Switch && it.isEnabled })
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back restores the TV Manager entry") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_DISABLED }?.hasFocus() == true
            }
            assertFalse(activity.isFinishing || activity.isDestroyed)
        }
    }

    @Test
    fun slowWeatherDoesNotBlockReadOnlyUpdateCheck() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val previous = cache.all.toMap()
        check(RftvWeatherRepository.setLocation(context, RftvWeatherRepository.Location(
            "Екатеринбург", 56.8389, 60.6057, "Asia/Yekaterinburg")))
        val weatherStarted = java.util.concurrent.CountDownLatch(1)
        val weatherRelease = java.util.concurrent.CountDownLatch(1)
        val otaStarted = java.util.concurrent.CountDownLatch(1)
        check(cache.edit().remove("snapshot").commit())
        RftvWeatherRepository.providerFailureForTest = {
            weatherStarted.countDown()
            check(weatherRelease.await(20, java.util.concurrent.TimeUnit.SECONDS))
            throw java.io.IOException("Offline weather fixture")
        }
        try {
            withMainActivity(seedFavorites = false) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                try {
                    assertTrue("Weather worker must be blocked before About opens",
                        weatherStarted.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    launcher.beforeOtaReleaseLookupForTest = {
                        otaStarted.countDown()
                        throw java.io.IOException("Offline update fixture")
                    }
                    focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                    focus(waitUntil("Open launcher settings") {
                        findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                    })
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    repeat(SettingsNavigationSpec.sections.indexOf(SettingsNavigationSpec.Section.ABOUT)) {
                        press(KeyEvent.KEYCODE_DPAD_DOWN)
                    }
                    val status = waitForView(decor, "ota-status") as android.widget.TextView
                    assertTrue("Read-only OTA lookup must run while weather remains blocked",
                        otaStarted.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    assertEquals(1L, weatherRelease.count)
                    waitUntilTrue("Failed lookup has a truthful result and disables installer") {
                        status.text.startsWith("Не удалось проверить обновления") &&
                            findViewOnMain(decor) { it.tag == "ota-install" && !it.isEnabled } != null
                    }
                } finally {
                    launcher.beforeOtaReleaseLookupForTest = null
                    weatherRelease.countDown()
                }
            }
        } finally {
            weatherRelease.countDown()
            RftvWeatherRepository.providerFailureForTest = null
            val restore = cache.edit().clear()
            previous.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun leavingAboutDuringUpdateLookupKeepsOtherSectionAndRebindsStatus() {
        val started = java.util.concurrent.CountDownLatch(1)
        val unblock = java.util.concurrent.CountDownLatch(1)
        withMainActivity(minimumFavorites = 1, launcherScale = 100) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            try {
                launcher.beforeOtaReleaseLookupForTest = {
                    started.countDown()
                    check(unblock.await(15, java.util.concurrent.TimeUnit.SECONDS))
                    throw java.io.IOException("Offline update fixture")
                }
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Open launcher settings") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                repeat(SettingsNavigationSpec.sections.indexOf(SettingsNavigationSpec.Section.ABOUT)) {
                    press(KeyEvent.KEYCODE_DPAD_DOWN)
                }
                val status = waitForView(decor, "ota-status") as TextView
                assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
                val before = AtomicReference<String>()
                instrumentation.runOnMainSync { before.set(status.text.toString()) }
                focus(waitForView(decor, "settings-nav-APPEARANCE"))
                waitUntilTrue("Appearance replaces the About screen") {
                    findViewOnMain(decor) { it.tag == "ota-status" } == null &&
                        findViewOnMain(decor) { it.tag == "launcher-scale-100" } != null
                }
                unblock.countDown()
                // Explicitly reopen About through DPAD. Failed lookup may already
                // have finished, or rebind while still pending; neither may
                // mutate the detached prior screen or enable stale installation.
                repeat(SettingsNavigationSpec.sections.indexOf(SettingsNavigationSpec.Section.ABOUT)) {
                    press(KeyEvent.KEYCODE_DPAD_DOWN)
                }
                val current = waitForView(decor, "ota-status") as TextView
                assertNotSame(status, current)
                waitUntilTrue("Rebound status reports the actual offline failure") {
                    current.text.startsWith("Не удалось проверить обновления") &&
                        findViewOnMain(decor) { it.tag == "ota-install" && !it.isEnabled } != null
                }
                instrumentation.runOnMainSync {
                    assertEquals("Detached status must not receive the new result", before.get(), status.text.toString())
                }
            } finally {
                unblock.countDown()
                launcher.beforeOtaReleaseLookupForTest = null
            }
        }
    }

    @Test
    fun interruptedOtaDownloadClearsPartialApkAndAllowsFreshRetryAfterRebinding() {
        val context = instrumentation.targetContext
        val fixtureName = "ota-retry-" + java.util.UUID.randomUUID().toString()
        val directory = java.io.File(context.cacheDir, fixtureName)
        check(directory.mkdir())
        val apk = java.io.File(directory, "rftv-update.apk")
        val partial = java.io.File(directory, "rftv-update.apk.part")
        val prefs = context.getSharedPreferences(fixtureName, 0)
        check(prefs.edit().putString("fixture_city", "Челябинск").putString("fixture_dock", "kept").commit())
        val releaseReads = java.util.concurrent.atomic.AtomicInteger()
        val assetReads = java.util.concurrent.atomic.AtomicInteger()
        val firstIncomplete = java.util.concurrent.CountDownLatch(1)
        val unblock = java.util.concurrent.CountDownLatch(1)
        val tag = "v999.0.0"
        val address = OtaReleaseLookup.assetUrl(tag, "app-release.apk")
        val payload = org.json.JSONObject()
            .put("draft", false).put("prerelease", false).put("tag_name", tag)
            .put("assets", org.json.JSONArray().put(org.json.JSONObject()
                .put("name", "app-release.apk").put("browser_download_url", address)
                .put("digest", "sha256:" + "0".repeat(64)).put("size", 131072L)))
            .toString().toByteArray(Charsets.UTF_8)
        val repository = OtaArtifactRepository { url ->
            val api = url.toString() == OtaReleaseLookup.API
            check(api || url.toString() == address) { "Unexpected OTA request" }
            val attempt = if (api) releaseReads.incrementAndGet() else assetReads.incrementAndGet()
            object : java.net.HttpURLConnection(url) {
                override fun connect() {}
                override fun disconnect() {}
                override fun usingProxy() = false
                override fun getResponseCode() = 200
                override fun getInputStream(): java.io.InputStream {
                    if (api) return payload.inputStream()
                    return object : java.io.InputStream() {
                        private var sent = false
                        override fun read(): Int {
                            val one = ByteArray(1)
                            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 255
                        }
                        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                            if (!sent) {
                                sent = true
                                val count = minOf(length, 32768)
                                bytes.fill(1, offset, offset + count)
                                return count
                            }
                            if (attempt == 1) {
                                firstIncomplete.countDown()
                                check(unblock.await(15, java.util.concurrent.TimeUnit.SECONDS))
                            }
                            throw java.io.IOException("Interrupted download fixture")
                        }
                    }
                }
            }
        }
        try {
            withMainActivity(seedFavorites = false) { activity ->
                var openedCoordinator: OtaUpdateCoordinator? = null
                lateinit var coordinator: OtaUpdateCoordinator
                lateinit var status: TextView
                lateinit var action: TextView
                lateinit var progress: android.widget.ProgressBar
                lateinit var currentStatus: TextView
                lateinit var currentAction: TextView
                lateinit var currentProgress: android.widget.ProgressBar
                val detachedText = AtomicReference<String>()
                try {
                    instrumentation.runOnMainSync {
                        status = TextView(activity)
                        action = TextView(activity)
                        progress = android.widget.ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal)
                        coordinator = OtaUpdateCoordinator(activity, prefs,
                            android.os.Handler(android.os.Looper.getMainLooper()),
                            isAlive = { true }, isAboutVisible = { true }, isSettingsVisible = { false },
                            refreshSettings = {}, otaArtifactRepository = repository, otaApk = apk)
                        openedCoordinator = coordinator
                        coordinator.bind(status, action, progress)
                        coordinator.checkForUpdates(status, action)
                    }
                    waitUntilTrue("Verified release lookup enables download") {
                        val enabled = java.util.concurrent.atomic.AtomicBoolean()
                        instrumentation.runOnMainSync { enabled.set(action.isEnabled) }
                        enabled.get()
                    }
                    instrumentation.runOnMainSync {
                        coordinator.downloadLatestAndInstall(status, progress)
                        assertFalse("No overlapping download while fetching release", action.isEnabled)
                    }
                    assertTrue("Fixture must interrupt after writing bytes",
                        firstIncomplete.await(10, java.util.concurrent.TimeUnit.SECONDS))
                    assertTrue(partial.isFile && partial.length() > 0L)
                    assertFalse(apk.exists())
                    instrumentation.runOnMainSync {
                        detachedText.set(status.text.toString())
                        coordinator.clearBindings()
                        currentStatus = TextView(activity)
                        currentAction = TextView(activity)
                        currentProgress = android.widget.ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal)
                        coordinator.bind(currentStatus, currentAction, currentProgress)
                        coordinator.checkForUpdates(currentStatus, currentAction)
                        assertFalse(currentAction.isEnabled)
                    }
                    unblock.countDown()
                    waitUntilTrue("Interrupted transfer clears partial and offers retry on rebound screen") {
                        val recovered = java.util.concurrent.atomic.AtomicBoolean()
                        instrumentation.runOnMainSync {
                            recovered.set(currentStatus.text.startsWith("Загрузка не завершена") &&
                                currentAction.isEnabled && currentAction.text == "Повторить загрузку" &&
                                currentProgress.progress == 0)
                        }
                        recovered.get() && !apk.exists() && !partial.exists()
                    }
                    assertEquals(2, releaseReads.get())
                    instrumentation.runOnMainSync {
                        assertEquals(detachedText.get(), status.text.toString())
                        coordinator.downloadLatestAndInstall(currentStatus, currentProgress)
                        assertFalse(currentAction.isEnabled)
                    }
                    waitUntilTrue("Retry performs fresh lookup and also cleans the interrupted file") {
                        val recovered = java.util.concurrent.atomic.AtomicBoolean()
                        instrumentation.runOnMainSync {
                            recovered.set(currentAction.isEnabled &&
                                currentStatus.text.startsWith("Загрузка не завершена"))
                        }
                        releaseReads.get() == 3 && assetReads.get() == 2 && recovered.get() &&
                            !apk.exists() && !partial.exists()
                    }
                    assertEquals("Челябинск", prefs.getString("fixture_city", null))
                    assertEquals("kept", prefs.getString("fixture_dock", null))
                    assertFalse(prefs.getBoolean("ota_install_pending_permission", false))
                } finally {
                    unblock.countDown()
                    openedCoordinator?.let { active -> instrumentation.runOnMainSync { active.close() } }
                }
            }
        } finally {
            unblock.countDown()
            prefs.edit().clear().commit()
            partial.delete()
            apk.delete()
            directory.delete()
        }
    }

    @Test
    fun citySelectionIsVisibleBeforeSlowOfflineRefreshCompletes() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val before = cache.all.toMap()
        val started = java.util.concurrent.CountDownLatch(1)
        val offlineProviders = java.util.concurrent.CountDownLatch(3)
        val release = java.util.concurrent.CountDownLatch(1)
        try {
            check(cache.edit().clear().commit())
            RftvWeatherRepository.providerFailureForTest = {
                started.countDown()
                release.await(15, java.util.concurrent.TimeUnit.SECONDS)
                offlineProviders.countDown()
                throw java.io.IOException("Offline fixture")
            }
            withMainActivity(firstRunPending = true) { activity ->
                val city = RftvWeatherRepository.Location("Томск", 56.5, 84.95, "Asia/Tomsk")
                instrumentation.runOnMainSync { (activity as MainActivity).saveWeatherLocationAndRefresh(city) }
                try {
                    assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    val label = waitForView(activity.window.decorView, "first-run-city-status") as android.widget.TextView
                    waitUntilTrue("Saved city is shown while weather request is blocked") { label.text.contains("Томск") }
                } finally {
                    release.countDown()
                    assertTrue(offlineProviders.await(5, java.util.concurrent.TimeUnit.SECONDS))
                }
            }
        } finally {
            release.countDown()
            RftvWeatherRepository.providerFailureForTest = null
            val restore = cache.edit().clear()
            before.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun newCityIsSavedWhilePreviousCityForecastIsBlocked() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val before = cache.all.toMap()
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val old = RftvWeatherRepository.Location("Екатеринбург", 56.84, 60.61, "Asia/Yekaterinburg")
        val current = RftvWeatherRepository.Location("Томск", 56.5, 84.95, "Asia/Tomsk")
        try {
            check(cache.edit().clear().commit())
            check(RftvWeatherRepository.setLocation(context, old))
            RftvWeatherRepository.providerFailureForTest = {
                started.countDown()
                check(release.await(20, java.util.concurrent.TimeUnit.SECONDS))
                throw java.io.IOException("Old city offline fixture")
            }
            withMainActivity(seedFavorites = false) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                try {
                    assertTrue("Previous city's forecast is blocked", started.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    instrumentation.runOnMainSync { launcher.saveWeatherLocationAndRefresh(current) }
                    val city = waitForView(decor, "rftv-home-weather-city") as android.widget.TextView
                    waitUntilTrue("New preference and visible city saved before releasing old network call") {
                        RftvWeatherRepository.selectedLocation(context) == current && city.text.toString() == current.name
                    }
                    assertEquals(1L, release.count)
                    release.countDown()
                    val worker = MainActivity::class.java.getDeclaredField("networkExecutor").apply { isAccessible = true }
                        .get(activity) as java.util.concurrent.ExecutorService
                    worker.submit {}.get(15, java.util.concurrent.TimeUnit.SECONDS)
                    instrumentation.waitForIdleSync()
                    assertEquals(current, RftvWeatherRepository.selectedLocation(context))
                    assertEquals(current.name, city.text.toString())
                    assertNull(RftvWeatherRepository.cached(context))
                } finally { release.countDown() }
            }
        } finally {
            release.countDown()
            RftvWeatherRepository.providerFailureForTest = null
            val restore = cache.edit().clear()
            before.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun abandonedWeatherCitySearchCannotOpenLateResultsOnHome() {
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val completed = java.util.concurrent.CountDownLatch(1)
        val searches = java.util.concurrent.atomic.AtomicInteger()
        RftvWeatherRepository.providerFailureForTest = { throw java.io.IOException("Offline fixture") }
        RftvWeatherRepository.searchLocationsForTest = { query ->
            searches.incrementAndGet()
            if (query == "Tomsk") {
                started.countDown()
                try { check(release.await(15, java.util.concurrent.TimeUnit.SECONDS)) }
                finally { completed.countDown() }
                listOf(RftvWeatherRepository.Location("Томск", 56.5, 84.95, "Asia/Tomsk"))
            } else listOf(RftvWeatherRepository.Location("Казань", 55.8, 49.1, "Europe/Moscow"))
        }
        try {
            withMainActivity(seedFavorites = false) { activity ->
                val decor = activity.window.decorView
                val device = UiDevice.getInstance(instrumentation)
                fun openCitySearch(query: String) {
                    focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                    focus(waitUntil("Open launcher settings") {
                        findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                    })
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    press(KeyEvent.KEYCODE_DPAD_DOWN)
                    val city = waitForView(decor, "system-weather-city")
                    focus(city)
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    assertTrue(device.wait(Until.hasObject(By.text("Выбрать город")), 5000))
                    val input = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5000)
                    assertNotNull(input)
                    input!!.text = query
                    // The native TV dialog button can be rendered in uppercase;
                    // use its platform ID rather than exact visual capitalization.
                    val positive = By.res("android", "button1")
                    var find = device.wait(Until.findObject(positive), 1500)
                    if (find == null) {
                        // The TV IME can cover the bottom button while entering text.
                        press(KeyEvent.KEYCODE_BACK)
                        assertTrue("Dismiss only the keyboard, not the city dialog",
                            device.wait(Until.hasObject(By.text("Выбрать город")), 5000))
                        find = device.wait(Until.findObject(positive), 5000)
                    }
                    assertNotNull("Native search confirmation button", find)
                    find!!.click()
                }
                try {
                    openCitySearch("Tomsk")
                    assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    waitUntilTrue("Search dialog closes while lookup is pending") { activity.hasWindowFocus() }
                    press(KeyEvent.KEYCODE_BACK)
                    waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                    release.countDown()
                    assertTrue(completed.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    // Wait behind the actual serialized city lookup, then drain its posted callback.
                    val worker = MainActivity::class.java.getDeclaredField("weatherLocationExecutor").apply { isAccessible = true }
                        .get(activity) as java.util.concurrent.ExecutorService
                    worker.submit {}.get(10, java.util.concurrent.TimeUnit.SECONDS)
                    instrumentation.waitForIdleSync()
                    assertFalse(device.hasObject(By.text("Выбери населённый пункт")))
                    assertTrue(activity.hasWindowFocus())
                    openCitySearch("Kazan")
                    assertTrue(device.wait(Until.hasObject(By.text("Казань")), 5000))
                    assertEquals(2, searches.get())
                    press(KeyEvent.KEYCODE_BACK)
                } finally { release.countDown() }
            }
        } finally {
            release.countDown()
            RftvWeatherRepository.searchLocationsForTest = null
            RftvWeatherRepository.providerFailureForTest = null
        }
    }

    @Test
    fun offlineRequestCannotReturnAnotherCityAfterLocationChanges() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val before = cache.all.toMap()
        val old = RftvWeatherRepository.Location("Томск", 56.5, 84.95, "Asia/Tomsk")
        val current = RftvWeatherRepository.Location("Казань", 55.8, 49.1, "Europe/Moscow")
        try {
            check(RftvWeatherRepository.setLocation(context, old))
            val snapshot = org.json.JSONObject()
                .put("place", old.name).put("temperature", -5).put("code", 0)
                .put("fetchedAt", 0L).put("locationKey", old.key).put("days", org.json.JSONArray())
            check(cache.edit().putString("snapshot", snapshot.toString()).commit())
            RftvWeatherRepository.providerFailureForTest = { throw java.io.IOException("Offline fixture") }
            assertEquals(old.key, RftvWeatherRepository.load(context, force = true).locationKey)
            RftvWeatherRepository.providerFailureForTest = {
                check(RftvWeatherRepository.setLocation(context, current))
                throw java.io.IOException("Offline after selecting another city")
            }
            val result = runCatching { RftvWeatherRepository.load(context, force = true) }
            assertTrue(result.isFailure)
            assertEquals(current, RftvWeatherRepository.selectedLocation(context))
            assertNull(RftvWeatherRepository.cached(context))
            assertEquals(snapshot.toString(), cache.getString("snapshot", null))
        } finally {
            RftvWeatherRepository.providerFailureForTest = null
            val restore = cache.edit().clear()
            before.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun explicitNativeDialogThemesKeepMessageAndButtonsReadableInBothThemes() {
        withMainActivity(themeMode = 0) { activity ->
            instrumentation.runOnMainSync {
                for (dark in listOf(false, true)) {
                    val dialog = RftvDialogThemePolicy.builder(activity, dark)
                        .setTitle("Проверка")
                        .setMessage("Проверка читаемости")
                        .setPositiveButton("Закрыть", null)
                        .show()
                    try {
                        val value = android.util.TypedValue()
                        assertTrue(dialog.context.theme.resolveAttribute(android.R.attr.colorBackgroundFloating, value, true))
                        val background = if (value.resourceId != 0) dialog.context.getColor(value.resourceId) else value.data
                        val backgroundLuminance = android.graphics.Color.luminance(background)
                        if (dark) assertTrue("Dark native panel should stay dark", backgroundLuminance < 0.25f)
                        else {
                            assertEquals(dialog.context.getColor(R.color.rftv_dialog_light_surface), background)
                            assertTrue("Light native panel must be porcelain", backgroundLuminance > 0.75f)
                        }
                        val message = dialog.findViewById<android.widget.TextView>(android.R.id.message)
                        assertNotNull(message)
                        fun checkText(text: Int) {
                            fun component(shift: Int): Int {
                                val alpha = (text ushr 24) and 0xFF
                                return ((((text ushr shift) and 0xFF) * alpha +
                                    ((background ushr shift) and 0xFF) * (255 - alpha) + 127) / 255)
                            }
                            val effective = android.graphics.Color.rgb(component(16), component(8), component(0))
                            val l = android.graphics.Color.luminance(effective)
                            val ratio = (maxOf(l, backgroundLuminance) + 0.05f) /
                                (minOf(l, backgroundLuminance) + 0.05f)
                            assertTrue("Native dialog contrast ($dark): $ratio", ratio >= 4.5f)
                        }
                        checkText(message!!.currentTextColor)
                        checkText(dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).currentTextColor)
                    } finally {
                        dialog.dismiss()
                    }
                }
            }
        }
    }

    @Test
    fun catalogLongPressActionsOwnRemoteFocusAndBackRestoresTile() {
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale) { activity ->
            val decor = activity.window.decorView
            val (allApps, _) = waitForDockFavorite(decor)
            val preferences = activity.getSharedPreferences("rftv_preferences", 0)
            val favorites = preferences.getString("favorite_packages_order", null)
            val hidden = preferences.getStringSet("hidden_packages", emptySet())?.toSet()
            focus(allApps)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val tile = waitUntil("Catalog focuses an application") {
                focusedView(decor)?.takeIf { it.parent is android.widget.GridLayout }
            }
            pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, "rftv-catalog-actions-modal")
            fun action() = (focusedView(decor) as? android.widget.TextView)?.text?.toString()
            waitUntilTrue("Long press opens a focused single-window actions overlay at $scale%") {
                activity.hasWindowFocus() && focusedView(decor)?.let { isDescendantOf(it, overlay) } == true &&
                    action() in setOf("Убрать с главного экрана", "Добавить на главный экран")
            }
            for (label in listOf("Скрыть приложение", "Настройки приложения", "Отмена")) {
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                waitUntilTrue("Remote can focus $label at $scale%") { action() == label }
                val button = requireNotNull(focusedView(decor))
                instrumentation.runOnMainSync {
                    val bounds = android.graphics.Rect()
                    assertTrue(button.getGlobalVisibleRect(bounds))
                    assertEquals("Action must fit vertically at $scale%", button.height, bounds.height())
                }
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("First Back restores the exact app tile at $scale%") {
                findViewOnMain(decor) { it.tag == "rftv-catalog-actions-modal" } == null &&
                    activity.hasWindowFocus() && focusedView(decor) === tile
            }
            assertEquals(favorites, preferences.getString("favorite_packages_order", null))
            assertEquals(hidden, preferences.getStringSet("hidden_packages", emptySet())?.toSet())
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Second Back returns to All apps Dock tile") {
                focusedView(decor)?.tag == CatalogReturnPolicy.ALL_APPS_DOCK_TAG
            }
        }
    }

    @Test
    fun applicationTableLongPressActionsRestoreExactRow() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            instrumentation.runOnMainSync { launcher.showInstalledAppsTable() }
            val row = waitUntil("App table has a focused long-clickable application row") {
                focusedView(decor)?.takeIf { it.isLongClickable && it.tag is String }
            }
            pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, "rftv-catalog-actions-modal")
            waitUntilTrue("Table menu owns focus in current window") {
                activity.hasWindowFocus() && focusedView(decor)?.let { isDescendantOf(it, overlay) } == true
            }
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("Table menu navigates with remote") {
                (focusedView(decor) as? android.widget.TextView)?.text == "Скрыть приложение"
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back returns to exact table row") {
                launcher.activeDockActionsOverlay == null && focusedView(decor) === row
            }
        }
    }

    @Test
    fun visibleDockTileLoadsRealIconAfterMetadataInventory() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            val (_, favorite) = waitForDockFavorite(decor)
            val packageId = favorite.tag as String
            val icon = waitUntil("Favorite has an image view") {
                findViewOnMain(favorite) { it is android.widget.ImageView }
            } as android.widget.ImageView
            waitUntilTrue("Visible Dock icon must be requested") {
                icon.tag?.toString()?.startsWith("rftv-app-icon:$packageId@") == true
            }
            val pixels = icon.tag.toString().substringAfterLast('@').removeSuffix("px").toInt()
            val expected = android.graphics.Bitmap.createBitmap(pixels, pixels, android.graphics.Bitmap.Config.ARGB_8888)
            try {
                activity.packageManager.getApplicationIcon(packageId).apply {
                    setBounds(0, 0, pixels, pixels)
                    draw(android.graphics.Canvas(expected))
                }
                waitUntilTrue("Visible Dock icon must replace its placeholder with the actual application bitmap") {
                    (icon.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.sameAs(expected) == true
                }
                assertTrue(favorite.isFocusable && favorite.isClickable)
            } finally { expected.recycle() }
        }
    }

    @Test
    fun emptyDockOffersAddAndRemovableInputAcrossScales() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, seedFavorites = false, emptyDock = true) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
                val device = UiDevice.getInstance(instrumentation)
                val loaded = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync { launcher.loadInstalledApps { loaded.countDown() } }
                assertTrue(loaded.await(15, java.util.concurrent.TimeUnit.SECONDS))
                val add = waitForView(decor, "rftv-dock-add")
                val input = waitForView(decor, "rftv-dock-input")
                val allApps = waitForView(decor, ALL_APPS_TAG)
                assertEquals("", prefs.getString("favorite_packages_order", null))
                assertSame(add.parent, allApps.parent)
                assertSame(add.parent, input.parent)
                launcher.inputSourceReader = {
                    listOf(TvInputSourceCandidate("hdmi1", "HDMI 1", "подключён",
                        "content://android.media.tv/passthrough/hdmi1", "vnd.android.cursor.item/channel",
                        "tv.inputs", true, android.media.tv.TvInputInfo.TYPE_HDMI, true, null))
                }
                focus(input)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(device.wait(Until.hasObject(By.text("HDMI 1")), WAIT_TIMEOUT_MS))
                press(KeyEvent.KEYCODE_BACK)
                focus(input)
                pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
                val modal = waitForView(decor, "rftv-dock-actions-modal")
                val remove = waitUntil("Input shortcut can be removed") {
                    findViewOnMain(modal) { it is TextView && it.text == "Убрать с главного экрана" }
                }
                focus(remove)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Input shortcut removed and persisted") {
                    !prefs.getBoolean("dock_input_shortcut_enabled", true) &&
                        findViewOnMain(decor) { it.tag == "rftv-dock-input" } == null
                }
                val newAdd = waitForView(decor, "rftv-dock-add")
                val newAllApps = waitForView(decor, ALL_APPS_TAG)
                instrumentation.runOnMainSync {
                    val row = newAdd.parent as ViewGroup
                    assertEquals(2, row.childCount)
                    assertSame(row, newAllApps.parent)
                    // The compact two-tile capsule remains centered and neither tile clips.
                    val scroll = row.parent as android.widget.HorizontalScrollView
                    assertTrue(row.width >= newAllApps.right)
                    assertTrue(scroll.isFillViewport)
                }
                focus(newAdd)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val restore = waitForView(decor, "rftv-dock-input")
                focus(restore)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, ALL_APPS_TAG)
                val restored = waitForView(decor, "rftv-dock-input")
                assertTrue(prefs.getBoolean("dock_input_shortcut_enabled", false))
                assertEquals("", prefs.getString("favorite_packages_order", null))
                assertSame(restored.parent, waitForView(decor, ALL_APPS_TAG).parent)
                focus(waitForView(decor, "rftv-dock-add"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val app = waitUntil("An ordinary app can be added directly") {
                    findViewOnMain(decor) { view ->
                        view.parent is android.widget.GridLayout && (view.tag as? String)?.let { id ->
                            activity.packageManager.getLeanbackLaunchIntentForPackage(id) != null ||
                                activity.packageManager.getLaunchIntentForPackage(id) != null
                        } == true
                    }
                }
                val appId = app.tag as String
                focus(app)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, ALL_APPS_TAG)
                waitUntilTrue("One favorite, input and All Apps remain") {
                    prefs.getString("favorite_packages_order", null) == appId &&
                        findViewOnMain(decor) { it.tag == "rftv-dock-add" } == null
                }
                assertNotNull(findViewOnMain(decor) { it.tag == appId })
            }
        }
    }

    @Test
    fun inputShortcutMovesAcrossAppsAndCanBeRestoredFromNonemptyDock() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, minimumFavorites = 2, defaultInputShortcut = true) { activity ->
                val decor = activity.window.decorView
                val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
                val launcher = activity as MainActivity
                val loaded = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync { launcher.loadInstalledApps { loaded.countDown() } }
                assertTrue(loaded.await(15, java.util.concurrent.TimeUnit.SECONDS))
                waitForDockFavorite(decor)
                val inputTag = "rftv-dock-input"
                val positionKey = "dock_input_shortcut_position"
                val favorites = prefs.getString("favorite_packages_order", "").orEmpty().split('|').filter { it.isNotBlank() }
                assertTrue(favorites.size >= 2)

                fun order(): List<String> {
                    val result = AtomicReference<List<String>>(emptyList())
                    instrumentation.runOnMainSync {
                        val row = decor.findViewWithTag<View>(ALL_APPS_TAG)?.parent as? ViewGroup
                            ?: return@runOnMainSync
                        result.set((0 until row.childCount).mapNotNull { row.getChildAt(it).tag as? String })
                    }
                    return result.get()
                }
                fun action(tag: String, label: String) {
                    focus(waitForView(decor, tag))
                    pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
                    val modal = waitForView(decor, "rftv-dock-actions-modal")
                    val button = waitUntil("Dock action $label") {
                        findViewOnMain(modal) { it is TextView && it.text == label }
                    }
                    focus(button)
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                }
                fun expectOrder(expected: List<String>) {
                    waitUntilTrue("Dock order at $scale%: $expected") { order() == expected + ALL_APPS_TAG }
                }
                val end = favorites + inputTag
                val moved = favorites.dropLast(1) + inputTag + favorites.last()
                expectOrder(end)

                action(inputTag, "Переместить")
                press(KeyEvent.KEYCODE_DPAD_LEFT)
                expectOrder(moved)
                assertEquals(Int.MAX_VALUE, prefs.getInt(positionKey, Int.MAX_VALUE))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Input position saved") { prefs.getInt(positionKey, -1) == favorites.lastIndex }
                expectOrder(moved)
                assertEquals(favorites.joinToString("|"), prefs.getString("favorite_packages_order", null))
                // Deliver the HOME relaunch as Android does when RFTV is default.
                // The test emulator itself does not make RFTV the system launcher.
                instrumentation.runOnMainSync {
                    instrumentation.callActivityOnNewIntent(activity,
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                }
                waitUntilTrue("RFTV still owns the window after relaunch") { activity.hasWindowFocus() }
                expectOrder(moved)

                // Ordinary apps can cross the source tile. Cancel must restore both orders.
                action(favorites.last(), "Переместить")
                press(KeyEvent.KEYCODE_DPAD_LEFT)
                expectOrder(end)
                press(KeyEvent.KEYCODE_BACK)
                expectOrder(moved)
                assertEquals(favorites.lastIndex, prefs.getInt(positionKey, -1))

                action(inputTag, "Убрать с главного экрана")
                expectOrder(favorites)
                assertFalse(prefs.getBoolean("dock_input_shortcut_enabled", true))
                assertNull(findViewOnMain(decor) { it.tag == "rftv-dock-add" })
                focus(waitForView(decor, ALL_APPS_TAG))
                pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
                val restored = waitForView(decor, inputTag)
                focus(restored)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, ALL_APPS_TAG)
                expectOrder(moved)
                assertTrue(prefs.getBoolean("dock_input_shortcut_enabled", false))
                assertEquals(favorites.joinToString("|"), prefs.getString("favorite_packages_order", null))
            }
        }
    }

    @Test
    fun longDockLabelEllipsizesAndStaysInsideScreenAcrossScales() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, minimumFavorites = 2) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                val (allApps, first) = waitForDockFavorite(decor)
                val tooltip = waitForView(decor, "rftv-dock-tooltip") as TextView
                val longLabel = "Очень длинное название приложения для просмотра телевидения и фильмов ".repeat(5)
                for (anchor in listOf(first, allApps)) {
                    focus(anchor)
                    // Same update path as the real focused tile; use a synthetic long
                    // localized app label rather than install an extra APK.
                    instrumentation.runOnMainSync {
                        launcher.updateDockTooltip("Предыдущий ярлык", true, anchor)
                        launcher.updateDockTooltip(longLabel, true, anchor)
                    }
                    val diagnostic = AtomicReference("")
                    try {
                        waitUntilTrue("Long tooltip is measured and ellipsized at $scale%") {
                            val ok = java.util.concurrent.atomic.AtomicBoolean(false)
                            instrumentation.runOnMainSync {
                                val layout = tooltip.layout
                                val bounds = android.graphics.Rect()
                                val rootBounds = android.graphics.Rect()
                                val tipVisible = tooltip.getGlobalVisibleRect(bounds)
                                val rootVisible = decor.getGlobalVisibleRect(rootBounds)
                                diagnostic.set("scale=$scale anchor=${anchor.tag} focus=${anchor.isFocused} " +
                                    "attached=${anchor.isAttachedToWindow} matchingText=${tooltip.text.toString() == longLabel} " +
                                    "visibility=${tooltip.visibility} shown=${tooltip.isShown} width=${tooltip.width} height=${tooltip.height} " +
                                    "lines=${layout?.lineCount} ellipsis=${layout?.takeIf { it.lineCount > 0 }?.getEllipsisCount(0)} " +
                                    "tipVisible=$tipVisible bounds=$bounds rootVisible=$rootVisible root=$rootBounds " +
                                    "translation=${tooltip.translationX} alpha=${tooltip.alpha}")
                                ok.set(tooltip.text.toString() == longLabel &&
                                    tooltip.visibility == View.VISIBLE && tooltip.isShown &&
                                    layout != null && layout.lineCount == 1 && layout.getEllipsisCount(0) > 0 &&
                                    tipVisible && rootVisible &&
                                    // Global visible bounds round fractional-pixel translations outward.
                                    // A one-pixel difference is not clipping; the whole rect must still fit.
                                    kotlin.math.abs(bounds.width() - tooltip.width) <= 1 &&
                                    kotlin.math.abs(bounds.height() - tooltip.height) <= 1 &&
                                    rootBounds.contains(bounds))
                            }
                            ok.get()
                        }
                    } catch (error: AssertionError) {
                        throw AssertionError("Long tooltip diagnostic: ${diagnostic.get()}", error)
                    }
                }
                // Real focus navigation must replace the synthetic label, not reopen the old post.
                press(KeyEvent.KEYCODE_DPAD_LEFT)
                waitUntilTrue("DPAD restores the current app label at $scale%") {
                    val tile = focusedView(decor)
                    tile != null && tile !== allApps &&
                        tooltip.text.toString() == tile.contentDescription?.toString()
                }
            }
        }
    }

    @Test
    fun ordinaryFavoriteMoveRemoveAndAddPersistWithoutBreakingDockAcrossScales() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, defaultInputShortcut = true) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                val prefs = activity.getSharedPreferences("rftv_preferences", 0)
                val loaded = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync { launcher.loadInstalledApps { loaded.countDown() } }
                assertTrue(loaded.await(15, java.util.concurrent.TimeUnit.SECONDS))
                waitForDockFavorite(decor)
                val inputTag = "rftv-dock-input"
                fun favorites() = prefs.getString("favorite_packages_order", "").orEmpty()
                    .split('|').filter { it.isNotBlank() }
                val initial = favorites()
                assertTrue("Exercise a populated Dock instead of an empty fixture", initial.size >= 7)
                val first = initial.first()
                fun order(): List<String> {
                    val result = AtomicReference<List<String>>(emptyList())
                    instrumentation.runOnMainSync {
                        val row = decor.findViewWithTag<View>(ALL_APPS_TAG)?.parent as? ViewGroup
                            ?: return@runOnMainSync
                        result.set((0 until row.childCount).mapNotNull { row.getChildAt(it).tag as? String })
                    }
                    return result.get()
                }
                fun expectOrder(expected: List<String>) {
                    waitUntilTrue("Dock order at $scale%: $expected") {
                        order() == expected + inputTag + ALL_APPS_TAG
                    }
                }
                fun action(tag: String, label: String) {
                    focus(waitForView(decor, tag))
                    pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
                    val modal = waitForView(decor, "rftv-dock-actions-modal")
                    val button = waitUntil("Dock action $label") {
                        findViewOnMain(modal) { it is TextView && it.text == label }
                    }
                    focus(button)
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                }
                expectOrder(initial)
                val moved = listOf(initial[1], first) + initial.drop(2)
                action(first, "Переместить")
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                expectOrder(moved)
                assertEquals("Moving is previewed, not saved before OK", initial, favorites())
                press(KeyEvent.KEYCODE_BACK)
                expectOrder(initial)
                assertEquals(initial, favorites())
                action(first, "Переместить")
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                expectOrder(moved)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("OK persists ordinary favorite order") { favorites() == moved }
                expectOrder(moved)
                instrumentation.runOnMainSync {
                    instrumentation.callActivityOnNewIntent(activity,
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                }
                waitUntilTrue("RFTV still owns the window after relaunch") { activity.hasWindowFocus() }
                expectOrder(moved)
                val removed = moved.filterNot { it == first }
                action(first, "Убрать с главного экрана")
                expectOrder(removed)
                assertEquals(removed, favorites())
                assertNull(findViewOnMain(decor) { it.tag == first })
                focus(waitForView(decor, ALL_APPS_TAG))
                pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
                val add = waitUntil("Removed app appears in Add shortcuts") {
                    findViewOnMain(decor) { it.parent is android.widget.GridLayout && it.tag == first }
                }
                focus(add)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val restored = removed + first
                expectOrder(restored)
                assertEquals(restored, favorites())
                assertTrue(prefs.getBoolean("dock_input_shortcut_enabled", true))
                focus(waitForView(decor, ALL_APPS_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntil("Catalog remains reachable after changing ordinary favorites") {
                    focusedView(decor)?.takeIf { it.parent is android.widget.GridLayout }
                }
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back returns to All apps at $scale%") { focusedView(decor)?.tag == ALL_APPS_TAG }
            }
        }
    }

    @Test
    fun uninstalledLastFavoriteAndUnavailableInputsLeaveHomeUsable() {
        withMainActivity(seedFavorites = false, missingDockFavorite = true) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val loaded = java.util.concurrent.CountDownLatch(1)
            instrumentation.runOnMainSync { launcher.loadInstalledApps { loaded.countDown() } }
            assertTrue(loaded.await(15, java.util.concurrent.TimeUnit.SECONDS))
            assertEquals("", prefs.getString("favorite_packages_order", null))
            assertNotNull(waitForView(decor, "rftv-dock-add"))
            val input = waitForView(decor, "rftv-dock-input")
            val discovery = java.util.concurrent.CountDownLatch(1)
            launcher.inputSourceReader = {
                discovery.countDown()
                throw java.io.IOException("No TV input service fixture")
            }
            focus(input)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertTrue(discovery.await(5, java.util.concurrent.TimeUnit.SECONDS))
            val device = UiDevice.getInstance(instrumentation)
            assertTrue("Input discovery failure must offer native-source help",
                device.wait(Until.hasObject(By.text("Штатные источники телевизора")), WAIT_TIMEOUT_MS))
            assertTrue(device.hasObject(By.text(Pattern.compile(".*INPUT / SOURCE / TV.*", Pattern.DOTALL))))
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Closing native-source help must restore Home focus") { activity.hasWindowFocus() }
            val allApps = waitForView(decor, ALL_APPS_TAG)
            focus(allApps)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("Catalog remains reachable after missing favorite and input failure") {
                (focusedView(decor)?.parent as? android.widget.GridLayout)
            }
            press(KeyEvent.KEYCODE_BACK)
            assertNotNull(waitForView(decor, "rftv-dock-add"))
        }
    }

    @Test
    fun dockMovesInBothDirectionsAndCatalogBackRestoresAllAppsFocus() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            val (allApps, firstDockFavorite) = waitForDockFavorite(decor)
            val expectedInitialDockFocus = firstDockFavorite
            assertNotNull("The Dock must contain its first favorite tile", expectedInitialDockFocus)
            val actualInitialDockFocus = try {
                waitUntil("MainActivity must initially focus the first favorite Dock tile") {
                    focusedView(decor)?.takeIf { it === expectedInitialDockFocus }
                }
            } catch (failure: AssertionError) {
                val actual = focusedView(decor)
                throw AssertionError(
                    "Initial Dock focus mismatch: expected=${describeView(expectedInitialDockFocus)}, " +
                        "actual=${describeView(actual)}",
                    failure
                )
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

            // Reach the last available row by actual remote input, including rows
            // outside the viewport. Direct requestFocus on an offscreen tile can
            // race Android ScrollView's layout and does not model a remote user.
            focus(catalogFocus)
            var gridIndex = appGrid.indexOfChild(catalogFocus)
            while (gridIndex + appGrid.columnCount < appGrid.childCount) {
                gridIndex += appGrid.columnCount
                val expected = appGrid.getChildAt(gridIndex)
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                waitUntilTrue("DOWN must reach catalog tile $gridIndex") { focusedView(decor) === expected }
            }
            while (gridIndex % appGrid.columnCount < appGrid.columnCount - 1 && gridIndex + 1 < appGrid.childCount) {
                gridIndex++
                val expected = appGrid.getChildAt(gridIndex)
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                waitUntilTrue("RIGHT must reach catalog tile $gridIndex") { focusedView(decor) === expected }
            }
            val bottomBoundaryTile = appGrid.getChildAt(gridIndex)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            assertSame("DOWN at the catalog grid boundary must not escape to another surface", bottomBoundaryTile, focusedView(decor))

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
            // Wait for the asynchronous app inventory before moving focus programmatically;
            // otherwise the initial catalog callback may legitimately focus the first Dock tile.
            waitForDockFavorite(decor)
            val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)

            repeat(2) { iteration ->
                focus(trigger)
                press(if (iteration == 0) KeyEvent.KEYCODE_DPAD_CENTER else KeyEvent.KEYCODE_ENTER)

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
    fun ramTileRunsCleanupOnceOffMainThreadAndUpdatesWithoutRebuilding() {
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val calls = java.util.concurrent.atomic.AtomicInteger()
            val workerWasMain = java.util.concurrent.atomic.AtomicBoolean(true)
            val release = java.util.concurrent.CountDownLatch(1)
            val memory = java.util.concurrent.atomic.AtomicLong(200L)
            instrumentation.runOnMainSync {
                launcher.ramShouldReconnect = { false }
                launcher.ramMemoryReader = { RamCleanupPolicy.Memory(1000L, memory.get()) }
                launcher.ramCleanupOperation = {
                    calls.incrementAndGet()
                    workerWasMain.set(android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
                    release.await(5, java.util.concurrent.TimeUnit.SECONDS)
                    memory.set(400L)
                    RamCleanupPolicy.Outcome.COMPLETED
                }
            }
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val ram = waitForView(overlay, "control-center-ram")
            fun assertIdleLabel() = instrumentation.runOnMainSync {
                val subtitle = ram.findViewWithTag<android.widget.TextView>("subtitle")
                assertEquals("Очистить", subtitle.text.toString())
                assertTrue(ram.contentDescription.contains("Очистить память"))
                assertEquals(0, subtitle.layout.getEllipsisCount(0))
            }
            assertIdleLabel()
            try {
                focus(ram)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("RAM must show busy state and invoke cleanup") {
                    calls.get() == 1 && ram.contentDescription.toString().contains("Очистка")
                }
                press(KeyEvent.KEYCODE_ENTER)
                assertEquals(1, calls.get())
            } finally { release.countDown() }
            waitUntilTrue("RAM must update the metric after cleanup without changing focus") {
                ram.contentDescription.toString().contains("RAM · 60%") && ram.hasFocus()
            }
            assertIdleLabel()
            assertEquals(1, calls.get())
            assertFalse(workerWasMain.get())
            assertSame(overlay, waitForView(decor, CONTROL_CENTER_TAG))
            assertSame(ram, focusedView(decor))
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back closes control center") { findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG } == null }
        }
    }

    @Test
    fun slowRamMeasurementDoesNotBlockControlCenterOrUpdateAnAbandonedOverlay() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val finished = java.util.concurrent.CountDownLatch(1)
            val reads = java.util.concurrent.atomic.AtomicInteger()
            val wasMain = java.util.concurrent.atomic.AtomicBoolean(false)
            launcher.ramMemoryReader = {
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) wasMain.set(true)
                if (reads.incrementAndGet() == 1) {
                    entered.countDown()
                    check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
                    finished.countDown()
                    RamCleanupPolicy.Memory(1000L, 200L)
                } else RamCleanupPolicy.Memory(1000L, 300L)
            }
            try {
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                val ram = waitForView(overlay, "control-center-ram")
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertFalse("Display measurement must run off the UI thread", wasMain.get())
                instrumentation.runOnMainSync {
                    assertEquals("RAM · —", ram.findViewWithTag<android.widget.TextView>("metric").text.toString())
                }
                val first = focusedView(decor)
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                assertNotSame(first, focusedView(decor))
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back remains responsive while memory service is blocked") {
                    findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG } == null
                }
                release.countDown()
                assertTrue(finished.await(5, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                instrumentation.runOnMainSync {
                    assertEquals("Abandoned RAM view stays unchanged", "RAM · —",
                        ram.findViewWithTag<android.widget.TextView>("metric").text.toString())
                }
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val fresh = waitForView(decor, CONTROL_CENTER_TAG)
                assertNotSame(overlay, fresh)
                val freshRam = waitForView(fresh, "control-center-ram")
                waitUntilTrue("Only the fresh measurement reaches the new overlay") {
                    freshRam.contentDescription.toString().contains("RAM · 70%")
                }
                assertEquals(2, reads.get())
                assertFalse(wasMain.get())
            } finally { release.countDown() }
        }
    }

    @Test
    fun unreadableRamMeasurementDoesNotBreakControlCenterOrLeaveCleanupBusy() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            instrumentation.runOnMainSync {
                launcher.ramShouldReconnect = { false }
                launcher.ramMemoryReader = { throw IllegalStateException("Memory service unavailable") }
                launcher.ramCleanupOperation = {
                    entered.countDown()
                    check(release.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    RamCleanupPolicy.Outcome.COMPLETED
                }
            }
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val ram = waitForView(overlay, "control-center-ram") as ViewGroup
            fun checkUnavailable() = instrumentation.runOnMainSync {
                assertEquals("RAM · —", ram.findViewWithTag<android.widget.TextView>("metric").text.toString())
                assertTrue(ram.contentDescription.toString().contains("Данные о памяти недоступны"))
                val labels = ram.getChildAt(1) as ViewGroup
                assertEquals(View.INVISIBLE, labels.getChildAt(2).visibility)
            }
            checkUnavailable()
            focus(ram)
            try {
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertTrue(ram.contentDescription.toString().contains("Очистка"))
            } finally { release.countDown() }
            waitUntilTrue("Cleanup must return to idle even when both memory reads fail") {
                ram.contentDescription.toString().contains("Очистить память")
            }
            checkUnavailable()
            assertSame(overlay, waitForView(decor, CONTROL_CENTER_TAG))
            assertSame(ram, focusedView(decor))
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back closes control center") { findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG } == null }
        }
    }

    @Test
    fun homeWeatherKeepsCityAndConditionsReadableAtEveryScale() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val previous = cache.all.toMap()
        val place = "Петропавловск-Камчатский"
        try {
            check(RftvWeatherRepository.setLocation(context, RftvWeatherRepository.Location(
                place, 53.0, 158.65, "Asia/Kamchatka")))
            for ((code, expected) in listOf(1 to "-5° · Почти ясно", 2 to "-5° · Перем. облачность")) {
                val snapshot = org.json.JSONObject()
                    .put("place", "$place, Камчатский край")
                    .put("temperature", -5)
                    .put("code", code)
                    .put("fetchedAt", System.currentTimeMillis())
                    .put("locationKey", RftvWeatherRepository.selectedLocation(context).key)
                    .put("days", org.json.JSONArray()).toString()
                check(cache.edit().putString("snapshot", snapshot).commit())
                for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale, seedFavorites = false) { activity ->
                    val decor = activity.window.decorView
                    val pill = waitForView(decor, "rftv-home-weather-pill")
                    val city = waitForView(pill, "rftv-home-weather-city") as android.widget.TextView
                    val status = waitForView(pill, "rftv-home-weather-status") as android.widget.TextView
                    val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                    instrumentation.runOnMainSync {
                        assertEquals(place, city.text.toString())
                        assertEquals(expected, status.text.toString())
                        assertTrue(pill.contentDescription.contains(place))
                        assertTrue(pill.contentDescription.contains(RftvWeatherRepository.weatherDescription(code)))
                        for (line in listOf(city, status)) {
                            val visible = android.graphics.Rect()
                            assertTrue(line.getGlobalVisibleRect(visible))
                            assertEquals("Full text height at $scale%", line.height, visible.height())
                            assertEquals("Full text width at $scale%", line.width, visible.width())
                            assertEquals(1, line.lineCount)
                            assertEquals("No ellipsis at $scale%: ${line.text}", 0, line.layout.getEllipsisCount(0))
                        }
                        val cityBounds = android.graphics.Rect()
                        val statusBounds = android.graphics.Rect()
                        val pillBounds = android.graphics.Rect()
                        val triggerBounds = android.graphics.Rect()
                        city.getGlobalVisibleRect(cityBounds)
                        status.getGlobalVisibleRect(statusBounds)
                        pill.getGlobalVisibleRect(pillBounds)
                        trigger.getGlobalVisibleRect(triggerBounds)
                        assertTrue(cityBounds.bottom <= statusBounds.top)
                        assertTrue(pillBounds.right <= triggerBounds.left)
                    }
                }
            }
        } finally {
            val restore = cache.edit().clear()
            previous.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun operationJournalLoadsOffMainThreadAndDoesNotReplaceNewPanel() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val returned = java.util.concurrent.CountDownLatch(1)
            val onMain = java.util.concurrent.atomic.AtomicBoolean(true)
            launcher.beforeOperationJournalReadForTest = {
                onMain.set(android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
                entered.countDown()
                try { check(release.await(15, java.util.concurrent.TimeUnit.SECONDS)) }
                finally { returned.countDown() }
            }
            try {
                instrumentation.runOnMainSync { launcher.showTvManagerSettings() }
                focus(waitForView(decor, "tv-manager-journal"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "tv-journal-loading")
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertFalse("Journal reads must not block the remote input thread", onMain.get())
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, "tv-manager-journal")
                release.countDown()
                assertTrue(returned.await(5, java.util.concurrent.TimeUnit.SECONDS))
                launcher.beforeOperationJournalReadForTest = { error("Injected unreadable journal") }
                focus(waitForView(decor, "tv-manager-journal"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "tv-journal-error")
                assertNull(findViewOnMain(decor) { it.tag == "tv-journal-history" })
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, "tv-manager-journal")
                launcher.beforeOperationJournalReadForTest = null
                focus(waitForView(decor, "tv-manager-journal"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "tv-journal-history")
                assertNull(findViewOnMain(decor) { it.tag == "tv-journal-error" })
            } finally {
                release.countDown()
                launcher.beforeOperationJournalReadForTest = null
            }
        }
    }

    @Test
    fun managerRecoveryChoicesExplainScopeAndKeepRemoteFocusAtEveryScale() {
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale, seedFavorites = false) { activity ->
            val decor = activity.window.decorView
            instrumentation.runOnMainSync { (activity as MainActivity).showTvManagerSettings() }
            val scoped = waitForView(decor, "tv-restore-rftv") as android.widget.TextView
            val broad = waitForView(decor, "tv-enable-all") as android.widget.TextView
            val journal = waitForView(decor, "tv-manager-journal")
            instrumentation.runOnMainSync {
                assertTrue(scoped.text.contains("Только изменения, сделанные через RFTV."))
                assertTrue(broad.text.contains("если проверка разрешит."))
                assertTrue(scoped.contentDescription.toString().contains("Только изменения"))
                assertTrue(broad.contentDescription.toString().contains("отключённые ранее"))
            }
            focus(scoped)
            recordBounds("Восстановление RFTV $scale%", listOf(scoped))
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("Down enters broad recovery") { focusedView(decor) === broad }
            recordBounds("Включение ранее отключённых $scale%", listOf(broad))
            instrumentation.runOnMainSync {
                for (button in listOf(scoped, broad)) {
                    assertTrue(button.lineCount >= 2)
                    for (line in 0 until button.lineCount) assertEquals(0, button.layout.getEllipsisCount(line))
                }
            }
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("Down reaches the journal") { focusedView(decor) === journal }
            press(KeyEvent.KEYCODE_BACK)
            waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
        }
    }

    @Test
    fun recoveryPreviewIgnoresRepeatedRemoteRequestsAndBackDiscardsStaleResults() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = launcher.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val finished = java.util.concurrent.CountDownLatch(1)
            val reads = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeRecoveryPreviewForTest = {
                reads.incrementAndGet()
                entered.countDown()
                check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
            }
            launcher.afterRecoveryPreviewForTest = { finished.countDown() }
            val device = UiDevice.getInstance(instrumentation)
            try {
                instrumentation.runOnMainSync { launcher.showTvManagerSettings() }
                val scoped = waitForView(decor, "tv-restore-rftv")
                val broad = waitForView(decor, "tv-enable-all")
                val progress = waitForView(decor, "tv-recovery-progress")
                focus(scoped)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue("Actual read-only recovery preview starts", entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                waitUntilTrue("Visible recovery progress while the worker is blocked") { progress.isShown }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                focus(broad)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertEquals(1, reads.get())
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                release.countDown()
                assertTrue("Abandoned preview exits", finished.await(5, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                assertFalse(device.hasObject(By.text(Pattern.compile("(?s)Можно включить:.*"))))
                assertEquals("No queued duplicate or stale recovery read", 1, reads.get())

                launcher.beforeRecoveryPreviewForTest = { reads.incrementAndGet() }
                launcher.afterRecoveryPreviewForTest = null
                instrumentation.runOnMainSync { launcher.showTvManagerSettings() }
                focus(waitForView(decor, "tv-restore-rftv"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(device.wait(Until.hasObject(By.text(Pattern.compile(
                    "(?s)Можно включить: 0.*Другие отключённые пакеты не изменятся.*"))), 8000))
                press(KeyEvent.KEYCODE_BACK)
                val newProgress = waitForView(decor, "tv-recovery-progress")
                waitUntilTrue("Closing the preview releases its gate") { !newProgress.isShown }
                focus(waitForView(decor, "tv-enable-all"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(device.wait(Until.hasObject(By.text(Pattern.compile(
                    "(?s)Можно включить: 0.*Заблокировано:.*"))), 8000))
                assertEquals("Both new read-only previews remain usable", 3, reads.get())
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("No recovery operation was accepted") { !newProgress.isShown }
            } finally {
                release.countDown()
                launcher.beforeRecoveryPreviewForTest = null
                launcher.afterRecoveryPreviewForTest = null
            }
        }
    }

    @Test
    fun leavingTvDataStopsObsoletePackageReads() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val finished = java.util.concurrent.CountDownLatch(1)
            val attempts = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeTvDeviceInfoPackageReadForTest = {
                attempts.incrementAndGet()
                entered.countDown()
                check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
            }
            launcher.afterTvDeviceInfoScanForTest = { finished.countDown() }
            try {
                instrumentation.runOnMainSync { launcher.showTvDeviceInfo() }
                waitForView(decor, "tv-device-info-loading")
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                release.countDown()
                assertTrue(finished.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals("Leaving TV data must stop further package-state reads", 1, attempts.get())
                assertNull(findViewOnMain(decor) { it.tag == "tv-device-info-loading" })
                launcher.beforeTvDeviceInfoPackageReadForTest = null
                launcher.afterTvDeviceInfoScanForTest = null
                instrumentation.runOnMainSync { launcher.showTvDeviceInfo() }
                waitUntil("A fresh scan still displays the installed package count") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Установленных пакетов:") }
                }
            } finally {
                release.countDown()
                launcher.beforeTvDeviceInfoPackageReadForTest = null
                launcher.afterTvDeviceInfoScanForTest = null
            }
        }
    }

    @Test
    fun deviceIdentityAndPackageCountsAreVisibleBeforeTechnicalDetailsAtEveryScale() {
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale, seedFavorites = false) { activity ->
            val decor = activity.window.decorView
            instrumentation.runOnMainSync { (activity as MainActivity).showTvDeviceInfo() }
            fun field(prefix: String): android.widget.TextView =
                waitUntil("TV data has $prefix at $scale%") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith(prefix) }
                } as android.widget.TextView
            val model = field("Модель:")
            val firmware = field("Прошивка:")
            // Standard Android TV firmware identifiers must not depend on StarOS.
            val standardBuild = listOf(android.os.Build.DISPLAY, android.os.Build.VERSION.INCREMENTAL, android.os.Build.ID)
                .map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.equals("unknown", true) }
            if (standardBuild != null && !firmware.text.startsWith("Прошивка: StarOS ")) {
                assertEquals("Прошивка: $standardBuild", firmware.text.toString())
            }
            val androidVersion = field("Android ")
            val installed = field("Установленных пакетов:")
            val disabled = field("Отключённых пакетов:")
            val cpu = field("Процессор:")
            instrumentation.runOnMainSync {
                val row = installed.parent as View
                val body = row.parent as ViewGroup
                assertTrue(body.indexOfChild(row) < body.indexOfChild(cpu.parent as View))
                for (text in listOf(model, firmware, androidVersion, installed, disabled)) {
                    assertTrue(text.lineCount > 0)
                    for (line in 0 until text.lineCount) assertEquals(0, text.layout.getEllipsisCount(line))
                }
            }
            recordBounds("Основные данные ТВ $scale%", listOf(model, firmware, androidVersion, installed, disabled))
            press(KeyEvent.KEYCODE_BACK)
            waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
        }
    }

    @Test
    fun unchangedInventoryRefreshRetainsTheActualFocusedDockTile() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = launcher.window.decorView
            val (catalog, favorite) = waitForDockFavorite(decor)
            focus(favorite)
            val unchanged = java.util.concurrent.CountDownLatch(1)
            instrumentation.runOnMainSync { launcher.loadInstalledApps { unchanged.countDown() } }
            assertTrue("Actual unchanged inventory completes", unchanged.await(15, java.util.concurrent.TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            val (sameCatalog, sameFavorite) = waitForDockFavorite(decor)
            assertSame("Unchanged catalogue must not recreate the Dock entry", catalog, sameCatalog)
            assertSame("Unchanged favorites keep the exact live tile", favorite, sameFavorite)
            assertSame(favorite, focusedView(decor))

            val packageId = favorite.tag.toString()
            waitUntil("Initial live Dock artwork decoded") {
                findViewOnMain(favorite) { it is android.widget.ImageView && it.drawable is android.graphics.drawable.BitmapDrawable }
            }
            val decoded = java.util.concurrent.CountDownLatch(1)
            val artworkRefresh = java.util.concurrent.CountDownLatch(1)
            launcher.beforeAppIconDecodeForTest = { id, _ -> if (id == packageId) decoded.countDown() }
            try {
                instrumentation.runOnMainSync {
                    launcher.invalidateAppArtwork(packageId)
                    launcher.loadInstalledApps { artworkRefresh.countDown() }
                }
                assertTrue(artworkRefresh.await(15, java.util.concurrent.TimeUnit.SECONDS))
                assertTrue("Dirty visible Dock artwork decodes again", decoded.await(10, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                val (liveCatalog, liveFavorite) = waitForDockFavorite(decor)
                assertSame("Artwork-only broadcast must preserve All Apps view", catalog, liveCatalog)
                assertSame("Artwork-only broadcast must preserve the actual favorite", favorite, liveFavorite)
                assertSame(favorite, focusedView(decor))
            } finally { launcher.beforeAppIconDecodeForTest = null }

            val forced = java.util.concurrent.CountDownLatch(1)
            instrumentation.runOnMainSync { launcher.loadInstalledApps(forceDockRebuild = true) { forced.countDown() } }
            assertTrue("Explicit Details-style refresh completes", forced.await(15, java.util.concurrent.TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            val (_, updatedFavorite) = waitForDockFavorite(decor)
            assertNotSame("Explicit refresh still replaces the Dock art views", favorite, updatedFavorite)
            assertEquals(favorite.tag, updatedFavorite.tag)
            waitUntilTrue("Explicit rebind returns to the same favorite") { focusedView(decor) === updatedFavorite }
        }
    }

    @Test
    fun catalogRefreshRetainsLiveGridForUnchangedBindingsAndArtworkOnlyUpdates() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = launcher.window.decorView
            val (allApps, _) = waitForDockFavorite(decor)
            focus(allApps)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val tile = waitUntil("Catalog has an actual focused tile") {
                focusedView(decor)?.takeIf { it.parent is android.widget.GridLayout }
            }
            val grid = tile.parent as android.widget.GridLayout
            val packageId = tile.tag.toString()
            waitUntil("Initial live catalogue artwork decoded") {
                findViewOnMain(tile) { it is android.widget.ImageView &&
                    it.drawable is android.graphics.drawable.BitmapDrawable }
            }
            val unchanged = java.util.concurrent.CountDownLatch(1)
            instrumentation.runOnMainSync { launcher.loadInstalledApps { unchanged.countDown() } }
            assertTrue("Actual unchanged inventory completes", unchanged.await(15, java.util.concurrent.TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            assertSame("Do not detach a live grid if labels/order did not change", grid, tile.parent)
            assertSame(tile, focusedView(decor))

            val decoded = java.util.concurrent.CountDownLatch(1)
            val refreshed = java.util.concurrent.CountDownLatch(1)
            launcher.beforeAppIconDecodeForTest = { id, _ -> if (id == packageId) decoded.countDown() }
            try {
                instrumentation.runOnMainSync {
                    launcher.invalidateAppArtwork(packageId)
                    launcher.loadInstalledApps { refreshed.countDown() }
                }
                assertTrue("Actual artwork-only inventory refresh completes", refreshed.await(15, java.util.concurrent.TimeUnit.SECONDS))
                assertTrue("Visible invalidated artwork is decoded again", decoded.await(10, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                assertSame("Artwork-only update preserves exact focused tile", tile, focusedView(decor))
                assertSame("Artwork-only update preserves live grid", grid, tile.parent)
                val down = grid.getChildAt(grid.indexOfChild(tile) + grid.columnCount)
                assertNotNull("Catalog has another row", down)
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                waitUntilTrue("Remote Down still reaches the corresponding live tile") { focusedView(decor) === down }
            } finally {
                launcher.beforeAppIconDecodeForTest = null
            }
        }
    }

    @Test
    fun backgroundInventoryRefreshPreservesTopActionAndControlCenterFocus() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = launcher.window.decorView
            waitForDockFavorite(decor)
            val gear = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            focus(gear)
            val loaded = java.util.concurrent.CountDownLatch(1)
            instrumentation.runOnMainSync { launcher.loadInstalledApps(forceDockRebuild = true) { loaded.countDown() } }
            assertTrue("Actual inventory refresh completes", loaded.await(15, java.util.concurrent.TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            assertSame("Background inventory must retain the selected top action", gear, focusedView(decor))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val settings = waitUntil("Control Center exposes settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            }
            focus(settings)
            val refreshed = java.util.concurrent.CountDownLatch(1)
            instrumentation.runOnMainSync { launcher.loadInstalledApps(forceDockRebuild = true) { refreshed.countDown() } }
            assertTrue("Actual inventory refresh completes with Control Center open", refreshed.await(15, java.util.concurrent.TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            assertSame("Inventory must not redirect Control Center focus to Dock", settings, focusedView(decor))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("Settings exposes TV Manager") {
                findViewOnMain(decor) { view -> view is android.widget.TextView && view.text == "ТВ-менеджер" }
            }
        }
    }

    @Test
    fun manualPackageControlsAndTrafficFiltersFitAtEveryScale() {
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale, seedFavorites = false) { activity ->
            val decor = activity.window.decorView
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val settings = waitUntil("Control Center exposes settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            }
            focus(settings)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val manager = waitUntil("Settings exposes TV Manager") {
                findViewOnMain(decor) { view ->
                    view is android.widget.LinearLayout && view.isFocusable && findView(view) {
                        it is android.widget.TextView && it.text == "ТВ-менеджер"
                    } != null
                }
            }
            focus(manager)
            focus(waitForView(decor, SettingsNavigationSpec.RETURN_TV_DISABLED))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitForView(decor, "manual-package-count")
            val filters = waitForView(decor, "manual-package-filters") as ViewGroup
            val inventory = waitForView(decor, "manual-packages")
            val packageRow = waitUntil("Manual inventory renders actual package rows at $scale%") {
                findViewOnMain(inventory) { (it.tag as? String)?.startsWith("package-row:") == true && it.width > 0 }
            } as ViewGroup
            instrumentation.runOnMainSync {
                fun bounds(view: View): android.graphics.Rect {
                    val xy = IntArray(2)
                    view.getLocationOnScreen(xy)
                    return android.graphics.Rect(xy[0], xy[1], xy[0] + view.width, xy[1] + view.height)
                }
                val panel = bounds(filters)
                var previousRight = panel.left
                assertEquals(5, filters.childCount)
                for (i in 0 until filters.childCount) {
                    val child = filters.getChildAt(i) as android.widget.TextView
                    val box = bounds(child)
                    assertTrue("$scale% filter ${child.text} is within row $panel: $box", box.left >= panel.left && box.right <= panel.right)
                    assertTrue("$scale% adjacent filters overlap", box.left >= previousRight)
                    previousRight = box.right
                    assertTrue("$scale% filter text is laid out", child.layout != null && child.lineCount > 0)
                    assertTrue("$scale% filter text is vertically clipped: ${child.text}",
                        child.layout.height + child.compoundPaddingTop + child.compoundPaddingBottom <= child.height + 1)
                    for (line in 0 until child.lineCount) assertEquals("$scale% filter ${child.text}", 0, child.layout.getEllipsisCount(line))
                }
                val toggle = findView(packageRow) { it is android.widget.Switch } as android.widget.Switch
                val info = findView(packageRow) { (it.tag as? String)?.startsWith("manual-info:") == true } as android.widget.TextView
                val rowBounds = bounds(packageRow)
                var parentView: android.view.ViewParent? = packageRow.parent
                while (parentView != null && parentView !is android.widget.ScrollView) parentView = parentView.parent
                assertTrue("Full-screen manual list exposes its scroll indicator", parentView is android.widget.ScrollView)
                val viewport = parentView as android.widget.ScrollView
                assertTrue(viewport.isVerticalScrollBarEnabled)
                assertFalse(viewport.isScrollbarFadingEnabled)
                val switchBounds = bounds(toggle)
                val infoBounds = bounds(info)
                assertTrue("$scale% switch is within package row", switchBounds.left >= rowBounds.left && switchBounds.right <= rowBounds.right)
                assertTrue("$scale% info is within package row", infoBounds.left >= rowBounds.left && infoBounds.right <= rowBounds.right)
                assertTrue("$scale% switch and info overlap", switchBounds.right <= infoBounds.left)
                assertEquals("i", info.text.toString())
                assertFalse("Package row itself must not take remote focus", packageRow.isFocusable)
                assertFalse("No ADB, switch must stay locked", toggle.isEnabled)
                android.util.Log.i("RFTV_TV_BOUNDS", "Manual manager $scale% filters=$panel switch=$switchBounds info=$infoBounds screen=${decor.width}x${decor.height}")
            }
            focus(waitForView(decor, "manual-filter:Красные"))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Red filter selected at $scale%") {
                findViewOnMain(decor) { it.tag == "manual-filter:Красные" }?.isSelected == true
            }
            press(KeyEvent.KEYCODE_BACK)
            waitForView(decor, SettingsNavigationSpec.RETURN_TV_DISABLED)
        }
    }

    @Test
    fun adbSettingsFallsBackToGeneralTvSettingsWhenOemHasNoDirectEntry() {
        org.junit.Assume.assumeTrue("Legacy denial fixture", android.os.Build.VERSION.SDK_INT < 30)
        withMainActivity { activity ->
            // The legacy connection is injected only to avoid any real ADB
            // authorization on the emulator. General Settings is launched for real.
            val launcher = activity as MainActivity
            val decor = launcher.window.decorView
            waitForDockFavorite(decor)
            val attempts = java.util.concurrent.atomic.AtomicInteger()
            val routes = java.util.concurrent.CopyOnWriteArrayList<String>()
            val generic = android.provider.Settings.ACTION_SETTINGS
            val development = android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            val settingsPackage = requireNotNull(Intent(generic).resolveActivity(activity.packageManager)).packageName
            launcher.legacyAdbConnect = {
                attempts.incrementAndGet()
                throw SecurityException("OEM test denies ADB")
            }
            launcher.adbSettingsLauncher = { action ->
                routes.add(action)
                if (action == development) throw android.content.ActivityNotFoundException("No direct development menu")
                launcher.startActivity(Intent(action))
            }
            val remote = UiDevice.getInstance(instrumentation)
            try {
                instrumentation.runOnMainSync { launcher.showTvManagerSettings() }
                val connect = waitForView(decor, "tv-adb-connect") as android.widget.TextView
                val status = waitForView(decor, "tv-adb-status") as android.widget.TextView
                focus(connect)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("ADB denial offers system settings") { connect.text == "Настройки ТВ" }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("General system settings actually takes foreground") {
                    !activity.hasWindowFocus() && remote.currentPackageName == settingsPackage
                }
                assertEquals(listOf(development, generic), routes.toList())
                assertTrue(status.text.contains("После возврата проверим доступ"))
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Returning from general Settings attempts ADB again, without granting access") {
                    activity.hasWindowFocus() && attempts.get() == 2 && connect.text == "Настройки ТВ"
                }
                launcher.adbSettingsLauncher = { action ->
                    routes.add(action)
                    throw android.content.ActivityNotFoundException("Neither settings route exists")
                }
                focus(connect)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("If both routes are absent, remain read-only with explicit retry") {
                    connect.text == "Получить доступ" && status.text.contains("доступен только просмотр")
                }
                assertEquals(listOf(development, generic, development, generic), routes.toList())
                assertEquals(2, attempts.get())
            } finally {
                launcher.adbSettingsLauncher = { action -> launcher.startActivity(Intent(action)) }
            }
        }
    }

    @Test
    fun adbRetryAfterTransientFailureDoesNotReopenSystemSettings() {
        org.junit.Assume.assumeTrue("Legacy denial fixture", android.os.Build.VERSION.SDK_INT < 30)
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale) { activity ->
            val launcher = activity as MainActivity
            val decor = launcher.window.decorView
            waitForDockFavorite(decor)
            val attempts = java.util.concurrent.atomic.AtomicInteger()
            val settingsCalls = java.util.concurrent.atomic.AtomicInteger()
            val started = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            launcher.legacyAdbConnect = {
                if (attempts.incrementAndGet() == 2) {
                    started.countDown()
                    check(release.await(12, java.util.concurrent.TimeUnit.SECONDS))
                }
                throw SecurityException("Transient ADB denial fixture")
            }
            launcher.adbSettingsLauncher = { settingsCalls.incrementAndGet() }
            try {
                instrumentation.runOnMainSync { launcher.showTvManagerSettings() }
                val connect = waitForView(decor, "tv-adb-connect") as TextView
                val retry = waitForView(decor, "tv-adb-retry")
                assertEquals(View.GONE, retry.visibility)
                focus(connect)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Failed connection exposes a direct retry") {
                    connect.text == "Настройки ТВ" && retry.visibility == View.VISIBLE
                }
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                assertSame(retry, focusedView(decor))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
                waitUntilTrue("In-flight retry cannot be pressed again; focus returns to primary") {
                    retry.visibility == View.GONE && connect.hasFocus()
                }
                assertEquals(0, settingsCalls.get())
                release.countDown()
                waitUntilTrue("Second failure remains safely read-only with explicit retry") {
                    attempts.get() == 2 && connect.text == "Настройки ТВ" && retry.visibility == View.VISIBLE
                }
                assertEquals(0, settingsCalls.get())
                assertEquals("Настройки ТВ", connect.text.toString())
            } finally { release.countDown() }
        }
    }

    @Test
    fun adbPairingIsOptionalAndNeverOpensAutomaticallyAfterFailure() {
        org.junit.Assume.assumeTrue("Legacy denial fixture with simulated optional pairing capability",
            android.os.Build.VERSION.SDK_INT < 30)
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = launcher.window.decorView
            val device = UiDevice.getInstance(instrumentation)
            launcher.legacyAdbConnect = { throw SecurityException("No local ADB in fixture") }
            launcher.adbPairingSuggested = { true }
            try {
                instrumentation.runOnMainSync { launcher.showTvManagerSettings() }
                val connect = waitForView(decor, "tv-adb-connect") as TextView
                val pairing = waitForView(decor, "tv-adb-pair")
                assertEquals(View.GONE, pairing.visibility)
                focus(connect)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Failed connection leaves Settings primary and optional pairing visible") {
                    connect.text == "Настройки ТВ" && pairing.visibility == View.VISIBLE && launcher.hasWindowFocus()
                }
                assertFalse(device.hasObject(By.text("Сопряжение ADB по Wi‑Fi")))
                focus(pairing)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(device.wait(Until.hasObject(By.text("Сопряжение ADB по Wi‑Fi")), WAIT_TIMEOUT_MS))
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Cancel pairing restores TV Manager") { launcher.hasWindowFocus() }
            } finally { launcher.adbPairingSuggested = { false } }
        }
    }

    @Test
    fun freshPreferencesPersistEveryBundledWallpaperInBothCarousels() {
        withMainActivity(freshPreferencesFixture = true, seedFavorites = false) { activity ->
            val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val all = (0 until 10).map(Int::toString).toSet()
            assertEquals(all, prefs.getStringSet("wallpaper_light_carousel_items", null))
            assertEquals(all, prefs.getStringSet("wallpaper_dark_carousel_items", null))
            assertTrue(prefs.getBoolean("wallpaper_light_carousel", false))
            assertTrue(prefs.getBoolean("wallpaper_dark_carousel", false))
        }
    }

    @Test
    fun manualInventoryRefreshesOnReturnFromSystemSettingsWithoutStaleActions() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val settings = waitUntil("Control Center exposes settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            }
            focus(settings)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val manager = waitUntil("Settings exposes TV Manager") {
                findViewOnMain(decor) { view ->
                    view is android.widget.LinearLayout && view.isFocusable && findView(view) {
                        it is android.widget.TextView && it.text == "ТВ-менеджер"
                    } != null
                }
            }
            focus(manager)
            focus(waitForView(decor, SettingsNavigationSpec.RETURN_TV_DISABLED))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitForView(decor, "manual-package-count")
            val red = waitForView(decor, "manual-filter:Красные")
            focus(red)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Red filter is selected") { red.isSelected }
            val oldList = waitForView(decor, "manual-packages")
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val calls = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeManualInventoryScan = {
                calls.incrementAndGet()
                entered.countDown()
                check(release.await(20, java.util.concurrent.TimeUnit.SECONDS))
            }
            val settingsIntent = Intent(android.provider.Settings.ACTION_SETTINGS)
            val systemSettingsPackage = requireNotNull(settingsIntent.resolveActivity(activity.packageManager)).packageName
            val remote = UiDevice.getInstance(instrumentation)
            try {
                instrumentation.runOnMainSync { activity.startActivity(settingsIntent) }
                // Losing the launcher's focus alone can happen before the system
                // Settings window has actually received input. Send Back only
                // when the resolved external window is the real foreground.
                waitUntilTrue("Resolved System Settings window receives focus") {
                    !activity.hasWindowFocus() && remote.currentPackageName == systemSettingsPackage
                }
                press(KeyEvent.KEYCODE_BACK)
                try {
                    waitUntilTrue("RFTV returns to foreground") {
                        activity.hasWindowFocus() && remote.currentPackageName == activity.packageName
                    }
                } catch (failure: AssertionError) {
                    throw AssertionError("${failure.message}; foreground=${remote.currentPackageName}", failure)
                }
                assertTrue("A new authoritative scan starts on resume", entered.await(10, java.util.concurrent.TimeUnit.SECONDS))
                val refreshed = waitForView(decor, "manual-packages")
                assertNotSame(oldList, refreshed)
                waitForView(decor, "manual-refreshing")
                instrumentation.runOnMainSync {
                    val filter = decor.findViewWithTag<View>("manual-filter:Красные")
                    assertTrue(filter.isSelected && filter.hasFocus())
                    assertNull(findView(refreshed) { it is android.widget.Switch && it.isEnabled })
                    assertFalse(decor.findViewWithTag<View>("manual-report").isEnabled)
                }
                release.countDown()
                waitUntilTrue("Authoritative inventory replaces retained display") {
                    findViewOnMain(decor) { it.tag == "manual-refreshing" } == null
                }
                assertEquals(1, calls.get())
            } finally {
                release.countDown()
                launcher.beforeManualInventoryScan = null
            }
        }
    }

    @Test
    fun leavingAutomaticCleanupDoesNotReadObsoleteCandidates() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val stopped = java.util.concurrent.CountDownLatch(1)
            val candidateReads = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeAutomaticIntegrityReadForTest = {
                entered.countDown()
                check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
            }
            launcher.beforeAutomaticCandidatesReadForTest = { candidateReads.incrementAndGet() }
            launcher.afterAutomaticScanForTest = { stopped.countDown() }
            try {
                instrumentation.runOnMainSync { launcher.showTvAutomaticCleanup() }
                waitForView(decor, "automatic-cleanup-loading")
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                release.countDown()
                assertTrue(stopped.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals("No obsolete candidate scan after Back", 0, candidateReads.get())
                assertNull(findViewOnMain(decor) { it.tag == "automatic-cleanup-loading" })
                launcher.beforeAutomaticIntegrityReadForTest = null
                launcher.afterAutomaticScanForTest = null
                instrumentation.runOnMainSync { launcher.showTvAutomaticCleanup() }
                waitForView(decor, "automatic-cleanup-results")
                waitUntil("Fresh automatic preview") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text == "Открыть ручную очистку" }
                }
                assertEquals(1, candidateReads.get())
            } finally {
                release.countDown()
                launcher.beforeAutomaticIntegrityReadForTest = null
                launcher.beforeAutomaticCandidatesReadForTest = null
                launcher.afterAutomaticScanForTest = null
            }
        }
    }

    @Test
    fun automaticPreviewFailureOffersRetryWithoutAnyMutationAction() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            launcher.beforeAutomaticCandidatesReadForTest = { throw IllegalStateException() }
            try {
                instrumentation.runOnMainSync { launcher.showTvAutomaticCleanup() }
                val retry = waitUntil("A read failure must offer retry") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text == "Повторить проверку" }
                }
                assertNotNull(findViewOnMain(decor) {
                    it is android.widget.TextView && it.text == "Проверка недоступна. Только просмотр."
                })
                assertNull(findViewOnMain(decor) {
                    it is android.widget.TextView && it.text == "Отключить безопасные пакеты"
                })
                launcher.beforeAutomaticCandidatesReadForTest = null
                focus(retry)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntil("Retry must open a new automatic preview") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text == "Открыть ручную очистку" }
                }
            } finally { launcher.beforeAutomaticCandidatesReadForTest = null }
        }
    }

    @Test
    fun leavingPackageDetailsStopsObsoletePermissionQueries() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val finished = java.util.concurrent.CountDownLatch(1)
            val attempts = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforePackageDetailsPermissionReadForTest = {
                attempts.incrementAndGet()
                entered.countDown()
                check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
            }
            launcher.afterPackageDetailsScanForTest = { finished.countDown() }
            val trace = DecisionTrace.unavailable(activity.packageName, null, TraceCode.NO_PREVIEW)
            try {
                instrumentation.runOnMainSync { launcher.showTvPackageDetails(activity.applicationInfo, trace) }
                waitForView(decor, "package-details-loading")
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                release.countDown()
                assertTrue(finished.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals("No obsolete permission reads after Back", 1, attempts.get())
                assertNull(findViewOnMain(decor) { it.tag == "package-details-loading" })
                launcher.beforePackageDetailsPermissionReadForTest = null
                launcher.afterPackageDetailsScanForTest = null
                instrumentation.runOnMainSync { launcher.showTvPackageDetails(activity.applicationInfo, trace) }
                waitForView(decor, "package-purpose")
                waitForView(decor, "package-availability")
            } finally {
                release.countDown()
                launcher.beforePackageDetailsPermissionReadForTest = null
                launcher.afterPackageDetailsScanForTest = null
            }
        }
    }

    @Test
    fun packageDetailsOverviewAndDiagnosticsFitAtEveryScale() {
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale, seedFavorites = false) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            instrumentation.runOnMainSync {
                launcher.showTvPackageDetails(activity.applicationInfo,
                    DecisionTrace.unavailable(activity.packageName, null, TraceCode.NO_PREVIEW))
            }
            val toggle = waitForView(decor, "package-diagnostics-toggle")
            val evidence = waitForView(decor, "package-evidence")
            val availability = waitForView(decor, "package-availability")
            instrumentation.runOnMainSync {
                val lockDetail = (availability as ViewGroup).getChildAt(2) as android.widget.TextView
                assertEquals("Это сам RFTV Launcher. Отключение запрещено.", lockDetail.text.toString())
                val message = (evidence as ViewGroup).getChildAt(2) as android.widget.TextView
                assertTrue(message.lineCount > 0)
                for (line in 0 until message.lineCount) assertEquals(0, message.layout.getEllipsisCount(line))
                assertNull("Collapsed diagnostics must not eagerly allocate the detail cards",
                    decor.findViewWithTag<View>("package-scan-codes"))
                assertEquals(0, (decor.findViewWithTag<View>("package-diagnostics") as ViewGroup).childCount)
            }
            focus(toggle)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Diagnostic code is shown at $scale%") {
                findViewOnMain(decor) {
                    it is android.widget.TextView && it.isShown && it.text.contains("NO_PREVIEW")
                } != null
            }
            val firstCard = waitForView(decor, "package-scan-codes")
            focus(toggle)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertFalse(firstCard.isShown)
            focus(toggle)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertSame("Reopening details must reuse the constructed cards", firstCard,
                waitForView(decor, "package-scan-codes"))
            assertTrue(firstCard.isShown)
            press(KeyEvent.KEYCODE_BACK)
            waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
        }
    }

    @Test
    fun automaticThemeChangeRetainsDockAndControlCenterFocus() {
        withMainActivity(themeMode = 2) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val (_, favorite) = waitForDockFavorite(decor)
            val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG) as RftvControlIconView
            val weather = waitForView(decor, "rftv-home-weather-pill")
            val weatherText = findViewOnMain(weather) { it is android.widget.TextView } as android.widget.TextView
            val weatherIcon = waitForView(decor, "rftv-home-weather-icon") as RftvWeatherIconView
            focus(favorite)

            instrumentation.runOnMainSync {
                fun assertMatchingPhotoWidgetSurfaces(dark: Boolean) {
                    val expected = RftvDesignSystem.homeWeatherPillColors(dark).restingFill
                    for (widget in listOf(weather, trigger)) {
                        val surface = widget.background as android.graphics.drawable.LayerDrawable
                        val gradient = surface.getDrawable(0) as android.graphics.drawable.GradientDrawable
                        assertTrue("Real home widget must retain its calibrated photo opacity",
                            gradient.colors?.all { it == expected } == true)
                    }
                }
                launcher.homeThemeHourProvider = { 12 }
                launcher.refreshHomeThemeForClock()
                assertEquals(RftvDesignSystem.homeWeatherPillColors(false).restingText, weatherText.currentTextColor)
                assertEquals(weatherText.currentTextColor, weatherIcon.glyphTint)
                assertEquals(weatherText.currentTextColor, trigger.glyphTint)
                assertMatchingPhotoWidgetSurfaces(false)
                assertSame(favorite, decor.findFocus())
                launcher.homeThemeHourProvider = { 21 }
                launcher.refreshHomeThemeForClock()
                assertEquals(RftvDesignSystem.homeWeatherPillColors(true).restingText, weatherText.currentTextColor)
                assertEquals(weatherText.currentTextColor, weatherIcon.glyphTint)
                assertEquals(weatherText.currentTextColor, trigger.glyphTint)
                assertMatchingPhotoWidgetSurfaces(true)
                assertSame(favorite, decor.findFocus())
                val unchangedSurface = weather.background
                launcher.refreshHomeThemeForClock()
                assertSame("Unchanged clock tick must not recreate themed surface", unchangedSurface, weather.background)
            }

            focus(trigger)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val originalOverlay = waitForView(decor, CONTROL_CENTER_TAG)
            val bluetooth = waitForView(originalOverlay, "control-center-bluetooth")
            focus(bluetooth)
            instrumentation.runOnMainSync {
                launcher.homeThemeHourProvider = { 12 }
                launcher.refreshHomeThemeForClock()
            }
            waitUntilTrue("Auto theme must rebuild Control Center and restore focus to the same action") {
                val currentOverlay = findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG }
                val focused = focusedView(decor)
                currentOverlay != null && currentOverlay !== originalOverlay && focused != null &&
                    focused.tag == "control-center-bluetooth" && isDescendantOf(focused, currentOverlay)
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back must restore focus to the original gear after automatic theme change") {
                trigger.hasFocus() && findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG } == null
            }
        }
    }

    @Test
    fun fiveSettingsSectionsExposeDirectEverydayActionsAtAllScales() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, minimumFavorites = 1, screensaverModeOverride = ScreensaverDisplayPolicy.MODE_SYSTEM) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                instrumentation.runOnMainSync { launcher.tvManagerTechnicalUiOverrideForTest = false }
                waitForDockFavorite(decor)
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Open launcher settings") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                for (section in SettingsNavigationSpec.sections) {
                    val nav = waitForView(decor, "settings-nav-${section.name}") as ViewGroup
                    focus(nav)
                    instrumentation.runOnMainSync {
                        val label = nav.getChildAt(1) as TextView
                        assertEquals(section.title, label.text.toString())
                        for (line in 0 until label.lineCount) assertEquals(0, label.layout.getEllipsisCount(line))
                    }
                    when (section) {
                        SettingsNavigationSpec.Section.SCREENSAVER_WEATHER -> {
                            waitForView(decor, "system-weather-city")
                            assertNull(findViewOnMain(decor) { it.tag == "screensaver-timeout-5" || it.tag == "screensaver-brightness-50" })
                        }
                        SettingsNavigationSpec.Section.APPLICATIONS -> {
                            press(KeyEvent.KEYCODE_DPAD_RIGHT)
                            waitUntilTrue("Add shortcuts is first") { focusedView(decor)?.tag == "rftv-settings-add-dock-shortcuts" }
                            press(KeyEvent.KEYCODE_DPAD_LEFT)
                        }
                        SettingsNavigationSpec.Section.TV_MANAGER -> {
                            press(KeyEvent.KEYCODE_DPAD_RIGHT)
                            val destinations = listOf(SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS,
                                SettingsNavigationSpec.RETURN_TV_CLEANUP, SettingsNavigationSpec.RETURN_TV_DISABLED,
                                SettingsNavigationSpec.RETURN_TV_RECOVERY, SettingsNavigationSpec.RETURN_TV_DEVICE_INFO)
                            for ((index, tag) in destinations.withIndex()) {
                                if (index > 0) press(KeyEvent.KEYCODE_DPAD_DOWN)
                                waitUntilTrue("Manager action $tag at $scale%") { focusedView(decor)?.tag == tag }
                            }
                            press(KeyEvent.KEYCODE_DPAD_UP)
                            press(KeyEvent.KEYCODE_DPAD_CENTER)
                            waitForView(decor, "tv-restore-rftv")
                            waitForView(decor, "tv-enable-all")
                            assertNull(findViewOnMain(decor) { it.tag == "tv-recovery-open" || it.tag == "tv-manager-journal" })
                            press(KeyEvent.KEYCODE_BACK)
                            waitUntilTrue("Back returns to Restore apps") { focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_RECOVERY }
                            focus(waitForView(decor, SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS))
                            press(KeyEvent.KEYCODE_DPAD_CENTER)
                            waitForView(decor, "tv-adb-connect")
                            assertNull(findViewOnMain(decor) { it.tag == "tv-restore-rftv" || it.tag == "tv-enable-all" })
                            press(KeyEvent.KEYCODE_BACK)
                            waitUntilTrue("Back returns to Access") { focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS }
                            press(KeyEvent.KEYCODE_DPAD_LEFT)
                        }
                        SettingsNavigationSpec.Section.ABOUT -> {
                            press(KeyEvent.KEYCODE_DPAD_RIGHT)
                            waitUntilTrue("Home choice is first") { focusedView(decor)?.tag == "system-home-picker" }
                            waitForView(decor, "system-home-compatibility")
                            waitForView(decor, "system-home-return-stock")
                            assertNull(findViewOnMain(decor) { it.tag == "system-home-key-compatibility" })
                            focus(waitForView(decor, SettingsNavigationSpec.RETURN_LAUNCHER_HELP))
                            press(KeyEvent.KEYCODE_DPAD_CENTER)
                            waitUntil("Launcher guide opens at $scale%") {
                                findViewOnMain(decor) { it is TextView && it.text == LauncherHelpText.LAUNCHER_TITLE }
                            }
                            assertNotNull(findViewOnMain(decor) { it is TextView && it.text == LauncherHelpText.launcherSteps.first().text })
                            press(KeyEvent.KEYCODE_BACK)
                            waitUntilTrue("Back from Launcher guide restores focus at $scale%") {
                                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_LAUNCHER_HELP
                            }
                            waitForView(decor, "ota-status")
                            assertNotNull(findViewOnMain(decor) { it is TextView && it.text.startsWith("Версия ") })
                            assertNull(findViewOnMain(decor) { it is TextView && it.text.contains("Android TV · package") })
                            val privacy = waitForView(decor, "rftv-privacy-support")
                            focus(privacy)
                            press(KeyEvent.KEYCODE_DPAD_CENTER)
                            val device = UiDevice.getInstance(instrumentation)
                            assertTrue("Privacy opens locally at $scale%", device.wait(
                                Until.hasObject(By.text("Приватность")), 5000))
                            assertTrue(device.hasObject(By.textContains("Геолокация запрашивается только")))
                            // Native AlertDialog themes can render action text in uppercase.
                            // Check the actual positive button and its label, not a case-specific string.
                            val report = device.wait(Until.findObject(By.res("android", "button1")), 5000)
                            assertNotNull("Privacy report action exists at $scale%", report)
                            assertTrue("Privacy report action is enabled at $scale%", report!!.isEnabled)
                            assertTrue("Unexpected privacy report action: ${report.text}",
                                report.text.equals("Сообщить", ignoreCase = true))
                            press(KeyEvent.KEYCODE_BACK)
                            waitUntilTrue("Closing privacy returns to the same settings control") {
                                focusedView(decor)?.tag == "rftv-privacy-support"
                            }
                            focus(waitForView(decor, "system-home-picker"))
                            press(KeyEvent.KEYCODE_DPAD_LEFT)
                        }
                        else -> Unit
                    }
                }
                assertNull(findViewOnMain(decor) { it.tag == "settings-nav-SYSTEM" })
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            }
        }
    }

    @Test
    fun remoteRestoresLostHomeFocusWithoutLaunchingAnApp() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            instrumentation.runOnMainSync {
                assertTrue(root.requestFocus())
                assertSame(root, activity.currentFocus)
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("First OK restores visible focus, without activating a shortcut") {
                val focused = focusedView(decor)
                focused != null && focused !== root && focused.tag is String
            }
            assertNotNull(findViewOnMain(decor) { it.tag == CONTROL_CENTER_TRIGGER_TAG })
            val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            focus(trigger)
            instrumentation.runOnMainSync {
                activity.onWindowFocusChanged(true)
            }
            instrumentation.waitForIdleSync()
            assertSame(trigger, focusedView(decor))
        }
    }

    @Test
    fun darkHomeAndSettingsKeepClockAndNavigationVisible() {
        withMainActivity(themeMode = 1) { activity ->
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val clock = waitForView(decor, "rftv-home-clock") as android.widget.TextView
            instrumentation.runOnMainSync {
                val rect = android.graphics.Rect()
                assertTrue(clock.getGlobalVisibleRect(rect))
                assertTrue(rect.centerX() < decor.width / 2 && rect.centerY() < decor.height / 2)
                assertEquals(1, clock.lineCount)
                assertTrue(clock.layout.getLineWidth(0) <= clock.width + 1)
            }
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            focus(waitUntil("Open launcher settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            })
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            for ((index, title) in listOf("Внешний вид", "Заставка и погода", "Приложения и ярлыки", "ТВ-менеджер", "Лаунчер и обновления").withIndex()) {
                if (index != 0) press(KeyEvent.KEYCODE_DPAD_DOWN)
                waitUntil("Sidebar must focus $title") {
                    findViewOnMain(decor) { view ->
                        view.isFocused && findView(view) { it is android.widget.TextView && it.text == title } != null
                    }
                }
                if (title == "Лаунчер и обновления") waitUntil("About must show the installed version") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Версия ") }
                }
            }
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            waitUntilTrue("System must focus the native HOME chooser first, without opening it") {
                focusedView(decor)?.tag == "system-home-picker"
            }
            assertTrue("Weather controls must no longer appear in System",
                findViewOnMain(decor) { it.tag == "system-weather-city" } == null)
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_BACK)
            waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
        }
    }

    @Test
    fun appearanceScaleChoicesChangeActualSizeAndKeepRoundedWallpaperFrames() {
        withMainActivity(themeMode = 1, launcherScale = 90, minimumFavorites = 1) { activity ->
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            focus(waitUntil("Open launcher settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            })
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(100, RftvDesignSystem.launcherScalePercent())
            val defaultScale = waitForView(decor, "launcher-scale-100") as android.widget.TextView
            assertTrue(defaultScale.text.toString().startsWith("✓"))
            assertTrue(findViewOnMain(decor) { it.tag == "launcher-scale-90" } == null)
            var smallTextSize = 0f
            var standardSidebarWidth = 0
            for (scale in listOf(50, 75, 100, 125)) {
                focus(waitForView(decor, "launcher-scale-$scale"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Scale $scale must be applied and focus restored") {
                    focusedView(decor)?.tag == "launcher-scale-$scale" &&
                        RftvDesignSystem.launcherScalePercent() == scale
                }
                val chip = waitForView(decor, "launcher-scale-$scale") as android.widget.TextView
                instrumentation.runOnMainSync {
                    assertTrue(chip.text.toString().startsWith("✓"))
                    if (scale == 50) smallTextSize = chip.textSize
                    else if (scale == 125) assertTrue("Actual text geometry must scale by 125/50", chip.textSize > smallTextSize * 2.4f)
                    val sidebar = findView(decor) { it.tag == "rftv-settings-sidebar" }!!
                    if (scale == 100) standardSidebarWidth = sidebar.width
                    if (scale == 125) {
                        assertTrue("Large sidebar must not consume extra detail width", sidebar.width <= standardSidebarWidth + 2)
                        val autoTheme = findView(decor) { it.tag == "theme-mode-2" } as android.widget.TextView
                        assertEquals("Automatic theme label must fit on one line", 1, autoTheme.lineCount)
                    }
                    for (minutes in WallpaperCarouselPolicy.INTERVAL_OPTIONS_MINUTES) {
                        val option = findView(decor) { it.tag == "wallpaper-interval-$minutes" } as android.widget.TextView
                        assertTrue("Interval $minutes at $scale% must have a laid-out label", option.lineCount > 0)
                        assertTrue("Interval $minutes at $scale% text must fit vertically",
                            option.layout.height <= option.height - option.totalPaddingTop - option.totalPaddingBottom + 1)
                        for (line in 0 until option.lineCount) {
                            assertEquals("Interval $minutes at $scale% must not be ellipsized", 0,
                                option.layout.getEllipsisCount(line))
                            assertTrue("Interval $minutes at $scale% must fit horizontally",
                                option.layout.getLineWidth(line) <= option.width - option.totalPaddingLeft - option.totalPaddingRight + 1)
                        }
                    }
                    val interval = findView(decor) { it.tag == "wallpaper-interval-1" }!!
                    val photo = findView(decor) { it.tag == "wallpaper-preview-light-0" } as ViewGroup
                    val darkPhoto = findView(decor) { it.tag == "wallpaper-preview-dark-0" } as ViewGroup
                    val intervalLocation = IntArray(2)
                    val photoLocation = IntArray(2)
                    interval.getLocationOnScreen(intervalLocation)
                    photo.getLocationOnScreen(photoLocation)
                    assertTrue("Carousel interval must be above the first thumbnail", intervalLocation[1] < photoLocation[1])
                    for (frame in listOf(photo, darkPhoto)) {
                        assertTrue("Photo and membership marker must be clipped to the rounded frame", frame.clipToOutline)
                        val outline = android.graphics.Outline()
                        frame.outlineProvider.getOutline(frame, outline)
                        assertTrue(outline.canClip() && !outline.isEmpty)
                        assertEquals(android.widget.ImageView.ScaleType.CENTER_CROP,
                            (frame.getChildAt(0) as android.widget.ImageView).scaleType)
                    }
                }
                val tvNav = waitForView(decor, "settings-nav-TV_MANAGER")
                focus(tvNav)
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                val tvTile = waitForView(decor, SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS)
                waitUntilTrue("TV Manager tile must receive focus at scale $scale") { focusedView(decor) == tvTile }
                instrumentation.runOnMainSync {
                    val visible = android.graphics.Rect()
                    assertEquals(1f, tvNav.scaleX, 0.001f)
                    assertEquals(1f, tvTile.scaleX, 0.001f)
                    assertTrue(tvTile.getGlobalVisibleRect(visible))
                    assertTrue("Wide focused tile must not be clipped", visible.width() >= tvTile.width - 2)
                }
                focus(waitForView(decor, "settings-nav-APPEARANCE"))
                waitForView(decor, "launcher-scale-$scale")
            }
            press(KeyEvent.KEYCODE_BACK)
            val home = waitForView(decor, "rftv-home-clock") as android.widget.TextView
            val weather = waitForView(decor, "rftv-home-weather-pill")
            val gear = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            instrumentation.runOnMainSync {
                val clockRect = android.graphics.Rect()
                val weatherRect = android.graphics.Rect()
                val gearRect = android.graphics.Rect()
                assertTrue(home.getGlobalVisibleRect(clockRect))
                assertTrue(weather.getGlobalVisibleRect(weatherRect))
                assertTrue(gear.getGlobalVisibleRect(gearRect))
                assertTrue("Home clock and weather must not overlap at 125%", clockRect.right <= weatherRect.left)
                assertTrue("Weather and gear must not overlap at 125%", weatherRect.right <= gearRect.left)
                assertTrue(gearRect.right <= decor.width)
                assertEquals(1, home.lineCount)
                assertTrue("Clock digits must fit at 125%", home.layout.getLineWidth(0) <= home.width + 1)
            }
        }
    }

    @Test
    fun leavingAppTableStopsObsoleteMetadataReads() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val finished = java.util.concurrent.CountDownLatch(1)
            val attempts = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeAppTableMetadataReadForTest = {
                attempts.incrementAndGet()
                entered.countDown()
                check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
            }
            launcher.afterAppTableMetadataScanForTest = { finished.countDown() }
            try {
                instrumentation.runOnMainSync { launcher.showInstalledAppsTable() }
                waitForView(decor, "app-table-loading")
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                release.countDown()
                assertTrue(finished.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals("No further package metadata reads after leaving the table", 1, attempts.get())
                assertNull(findViewOnMain(decor) { it.tag == "app-table-loading" })
                launcher.beforeAppTableMetadataReadForTest = null
                launcher.afterAppTableMetadataScanForTest = null
                instrumentation.runOnMainSync { launcher.showInstalledAppsTable() }
                waitUntil("A fresh table still shows actual installation date and APK size") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Установлено:") }
                }
            } finally {
                release.countDown()
                launcher.beforeAppTableMetadataReadForTest = null
                launcher.afterAppTableMetadataScanForTest = null
            }
        }
    }

    @Test
    fun ordinaryCatalogFilterPreservesSavedDockAndFullAppTableOnRefresh() {
        withMainActivity(minimumFavorites = 3, hiddenAppCount = 1,
            defaultInputShortcut = true, inputPositionSeed = 2) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val preferences = activity.getSharedPreferences("rftv_preferences", 0)
            val favorites = preferences.getString("favorite_packages_order", "").orEmpty()
            val service = favorites.split('|').first { it.isNotBlank() }
            val hidden = preferences.getStringSet("hidden_packages", emptySet())?.toSet().orEmpty()
            val inputPosition = preferences.getInt("dock_input_shortcut_position", Int.MAX_VALUE)
            assertTrue(inputPosition > 0 && inputPosition < Int.MAX_VALUE)
            assertTrue(hidden.isNotEmpty())
            val actualInventory = InstalledAppInventory(activity.packageManager, activity.packageName)
                .loadLaunchableApps()
            assertTrue(actualInventory.any { it.packageName == service })
            assertTrue(actualInventory.any { it.packageName != service &&
                it.packageName !in hidden && it.ordinaryCatalogVisible })
            val filtered = actualInventory.map {
                if (it.packageName == service) it.copy(ordinaryCatalogVisible = false) else it
            }
            fun refresh() {
                val complete = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync { launcher.loadInstalledApps { complete.countDown() } }
                assertTrue(complete.await(15, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
            }
            try {
                launcher.appInventoryReadOverrideForTest = { filtered }
                refresh()
                val (allApps, _) = waitForDockFavorite(decor)
                assertNotNull(findViewOnMain(decor) { it.tag == service })
                assertEquals(favorites, preferences.getString("favorite_packages_order", null))
                assertEquals(hidden, preferences.getStringSet("hidden_packages", emptySet()))
                assertEquals(inputPosition, preferences.getInt("dock_input_shortcut_position", -1))
                focus(allApps)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntil("Ordinary catalog focuses a normal application") {
                    focusedView(decor)?.takeIf { it.parent is android.widget.GridLayout }
                }
                assertNull(findViewOnMain(decor) { it.tag == service && it.parent is android.widget.GridLayout })
                refresh()
                assertNull(findViewOnMain(decor) { it.tag == service && it.parent is android.widget.GridLayout })
                instrumentation.runOnMainSync { launcher.showInstalledAppsTable(service) }
                waitUntil("Full table still contains the excluded service-like app") {
                    findViewOnMain(decor) { it.tag == service && it.isLongClickable }
                }
                assertEquals(favorites, preferences.getString("favorite_packages_order", null))
                assertEquals(hidden, preferences.getStringSet("hidden_packages", emptySet()))
                assertEquals(inputPosition, preferences.getInt("dock_input_shortcut_position", -1))
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                launcher.appInventoryReadOverrideForTest = { filtered.filterNot { it.packageName == service } }
                refresh()
                assertFalse(preferences.getString("favorite_packages_order", "").orEmpty().split('|').contains(service))
                assertEquals(inputPosition - 1, preferences.getInt("dock_input_shortcut_position", -1))
                assertEquals(hidden, preferences.getStringSet("hidden_packages", emptySet()))
            } finally {
                launcher.appInventoryReadOverrideForTest = null
            }
        }
    }

    @Test
    fun largeCatalogAlphabetJumpUsesRemoteAndKeepsExistingOrder() {
        withMainActivity(minimumFavorites = 3, hiddenAppCount = 1,
            defaultInputShortcut = true, inputPositionSeed = 2) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val prefs = activity.getSharedPreferences("rftv_preferences", 0)
            val favorites = prefs.getString("favorite_packages_order", "").orEmpty()
            val hidden = prefs.getStringSet("hidden_packages", emptySet())?.toSet().orEmpty()
            val inputPosition = prefs.getInt("dock_input_shortcut_position", Int.MAX_VALUE)
            val actual = InstalledAppInventory(activity.packageManager, activity.packageName).loadLaunchableApps()
            val synthetic = (0 until 80).map { index ->
                InstalledAppInventory.App("Тест ${index.toString().padStart(2, '0')}",
                    "com.rftv.fixture.jump$index", android.content.Intent())
            }
            try {
                launcher.appInventoryReadOverrideForTest = { actual + synthetic }
                val complete = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync { launcher.loadInstalledApps { complete.countDown() } }
                assertTrue(complete.await(15, java.util.concurrent.TimeUnit.SECONDS))
                val (allApps, _) = waitForDockFavorite(decor)
                focus(allApps)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val first = waitUntil("Large catalogue focuses an app") {
                    focusedView(decor)?.takeIf { it.parent is android.widget.GridLayout }
                }
                val grid = first.parent as android.widget.GridLayout
                val ids = AtomicReference<List<String>>()
                instrumentation.runOnMainSync {
                    ids.set((0 until grid.childCount).map { grid.getChildAt(it).tag as String })
                }
                val starts = AppCatalogPolicy.jumpStarts(ids.get().size)
                assertTrue(starts.size >= 5)
                // Begin at the top row, then exercise actual remote navigation.
                focus(grid.getChildAt(0))
                press(KeyEvent.KEYCODE_DPAD_UP)
                val button = waitUntil("Up reaches alphabet jump") {
                    focusedView(decor)?.takeIf { it.tag == "rftv-catalog-jump" }
                }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "rftv-catalog-jump-modal")
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back returns to the jump button") { focusedView(decor) === button }
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                waitUntilTrue("Down returns to the original grid tile") { focusedView(decor) === grid.getChildAt(0) }
                press(KeyEvent.KEYCODE_DPAD_UP)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "rftv-catalog-jump-modal")
                repeat(starts.lastIndex) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
                waitUntilTrue("Last jump range is focused") {
                    focusedView(decor)?.tag == "rftv-catalog-jump-range-${starts.last()}"
                }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Jump focuses the first app in the selected range") {
                    focusedView(decor)?.tag == ids.get()[starts.last()]
                }
                instrumentation.runOnMainSync {
                    assertEquals(ids.get(), (0 until grid.childCount).map { grid.getChildAt(it).tag as String })
                    assertTrue(decor.findFocus()?.isShown == true)
                }
                assertEquals(favorites, prefs.getString("favorite_packages_order", null))
                assertEquals(hidden, prefs.getStringSet("hidden_packages", emptySet()))
                assertEquals(inputPosition, prefs.getInt("dock_input_shortcut_position", -1))
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            } finally {
                launcher.appInventoryReadOverrideForTest = null
            }
        }
    }

    @Test
    fun unchangedInventoryKeepsLiveAppTableAndSkipsMetadataReads() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            instrumentation.runOnMainSync { launcher.showInstalledAppsTable() }
            val gear = waitUntil("Actual app table system settings button") {
                findViewOnMain(decor) { it.contentDescription?.toString()?.startsWith("Системные настройки приложения ") == true }
            }
            val packageId = gear.tag.toString()
            focus(gear)
            val attempts = java.util.concurrent.atomic.AtomicInteger()
            val unchanged = java.util.concurrent.CountDownLatch(1)
            launcher.beforeAppTableMetadataReadForTest = { attempts.incrementAndGet() }
            try {
                instrumentation.runOnMainSync { launcher.loadInstalledApps { unchanged.countDown() } }
                assertTrue(unchanged.await(15, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                assertSame("Unchanged inventory keeps live table settings focus", gear, focusedView(decor))
                assertTrue(gear.isAttachedToWindow)
                assertEquals("No redundant APK metadata reads for unchanged table", 0, attempts.get())

                val dirty = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync {
                    launcher.invalidateAppArtwork(packageId)
                    launcher.loadInstalledApps { dirty.countDown() }
                }
                assertTrue(dirty.await(15, java.util.concurrent.TimeUnit.SECONDS))
                waitUntilTrue("Package update still reads fresh metadata and replaces old table") {
                    attempts.get() > 0 && !gear.isAttachedToWindow &&
                        findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Установлено:") } != null
                }
            } finally { launcher.beforeAppTableMetadataReadForTest = null }
        }
    }

    @Test
    fun hiddenAppsGridFitsAndOkRestoresRatherThanLaunching() {
        for (scale in listOf(50, 75, 100, 125)) withMainActivity(launcherScale = scale, hiddenAppCount = 6) { activity ->
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val prefs = activity.getSharedPreferences("rftv_preferences", 0)
            val before = prefs.getStringSet("hidden_packages", emptySet())!!.toSet()
            assertEquals(6, before.size)
            val favorites = prefs.getString("favorite_packages_order", null)
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            focus(waitUntil("Open launcher settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            })
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            focus(waitForView(decor, "settings-nav-APPLICATIONS"))
            focus(waitForView(decor, SettingsNavigationSpec.RETURN_HIDDEN_APPS))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val grid = waitUntil("Hidden app grid at $scale%") {
                (focusedView(decor)?.parent as? android.widget.GridLayout)
                    ?.takeIf { it.childCount == 6 && it.width > 0 && it.getChildAt(0).width > 0 }
            } as android.widget.GridLayout
            instrumentation.runOnMainSync {
                for (i in 0 until grid.childCount) {
                    val tile = grid.getChildAt(i) as ViewGroup
                    assertTrue("Hidden tile must fit at $scale%", tile.left >= grid.paddingLeft &&
                        tile.right <= grid.width - grid.paddingRight)
                    assertTrue((tile.getChildAt(1) as android.widget.TextView).text.isNotBlank())
                }
            }
            val tile = requireNotNull(focusedView(decor))
            val restored = tile.tag as String
            if (scale == 100) {
                val launcher = activity as MainActivity
                waitUntil("Hidden tile has actual decoded artwork") {
                    findViewOnMain(tile) { it is android.widget.ImageView && it.drawable is android.graphics.drawable.BitmapDrawable }
                }
                val refreshed = java.util.concurrent.CountDownLatch(1)
                val decoded = java.util.concurrent.CountDownLatch(1)
                launcher.beforeAppIconDecodeForTest = { id, _ -> if (id == restored) decoded.countDown() }
                try {
                    instrumentation.runOnMainSync {
                        launcher.invalidateAppArtwork(restored)
                        launcher.loadInstalledApps { refreshed.countDown() }
                    }
                    assertTrue(refreshed.await(15, java.util.concurrent.TimeUnit.SECONDS))
                    assertTrue(decoded.await(10, java.util.concurrent.TimeUnit.SECONDS))
                    instrumentation.waitForIdleSync()
                    assertSame("Artwork-only hidden refresh preserves current restoration target", tile, focusedView(decor))
                    assertSame(grid, tile.parent)
                } finally { launcher.beforeAppIconDecodeForTest = null }
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("OK restores the selected package to the catalog") {
                prefs.getStringSet("hidden_packages", emptySet())?.toSet() == before - restored
            }
            waitUntilTrue("A new hidden grid remains in the same window") {
                activity.hasWindowFocus() && findViewOnMain(decor) { it.tag == restored && it.parent is android.widget.GridLayout } == null
            }
            assertEquals(favorites, prefs.getString("favorite_packages_order", null))
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back returns to hidden-app settings entry") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_HIDDEN_APPS
            }
        }
    }

    @Test
    fun catalogBackReusesCompleteWallpaperWithoutAnotherDecodeAcrossScales() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(themeMode = 0, launcherScale = scale, minimumFavorites = 1) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                waitForDockFavorite(decor)
                val original = waitUntil("A complete Home wallpaper must load at $scale%") {
                    findViewOnMain(decor) { view ->
                        view is android.widget.ImageView && launcher.homeWallpaperFullSelectionKey != null &&
                            view.contentDescription?.contains(" — ") == true &&
                            (view.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.isRecycled == false &&
                            view.width > 0 && view.height > 0
                    }
                } as android.widget.ImageView
                val bitmap = AtomicReference<android.graphics.Bitmap>()
                instrumentation.runOnMainSync {
                    bitmap.set((original.drawable as android.graphics.drawable.BitmapDrawable).bitmap)
                }
                val requests = java.util.concurrent.atomic.AtomicInteger()
                launcher.beforeHomeWallpaperRequestForTest = { requests.incrementAndGet() }
                try {
                    repeat(2) {
                        val allApps = waitForView(decor, ALL_APPS_TAG)
                        focus(allApps)
                        press(KeyEvent.KEYCODE_DPAD_CENTER)
                        waitUntilTrue("Catalog opens at $scale%") {
                            focusedView(decor)?.parent is android.widget.GridLayout
                        }
                        press(KeyEvent.KEYCODE_BACK)
                        waitUntilTrue("Back returns to All apps with the same full wallpaper at $scale%") {
                            findViewOnMain(decor) { view ->
                                view is android.widget.ImageView &&
                                    (view.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap === bitmap.get()
                            } != null && focusedView(decor)?.tag == ALL_APPS_TAG
                        }
                        assertEquals("Unchanged catalog return must not request another wallpaper decode", 0, requests.get())
                        assertFalse("The reused bitmap must still be valid", bitmap.get().isRecycled)
                    }
                } finally {
                    launcher.beforeHomeWallpaperRequestForTest = null
                }
            }
        }
    }

    /**
     * Multi-minute mixed session on the disposable TV emulator. Real carousel
     * scheduling, external Settings, screensaver and display sleep are exercised;
     * weather provider failures are injected rather than changing host networking.
     */
    @Test
    fun sustainedMixedRemoteSessionKeepsHomeResponsiveAndMemoryBounded() {
        val context = instrumentation.targetContext
        val cache = context.getSharedPreferences("rftv_weather_cache", 0)
        val savedCache = cache.all.toMap()
        val remote = UiDevice.getInstance(instrumentation)
        val location = RftvWeatherRepository.Location("Челябинск", 55.1599, 61.4026, "Asia/Yekaterinburg")
        val failures = java.util.concurrent.atomic.AtomicInteger()
        val readings = mutableListOf<Int>()
        try {
            check(RftvWeatherRepository.setLocation(context, location))
            val fixture = org.json.JSONObject()
                .put("place", location.name).put("temperature", -5).put("code", 0)
                .put("fetchedAt", 0L).put("locationKey", location.key)
                .put("days", org.json.JSONArray())
            check(cache.edit().putString("snapshot", fixture.toString()).commit())
            RftvWeatherRepository.providerFailureForTest = {
                failures.incrementAndGet()
                throw java.io.IOException("Sustained offline fixture")
            }
            withMainActivity(themeMode = 0, launcherScale = 100, lightWallpaperMembers = setOf(0, 3),
                minimumFavorites = 1, screensaverModeOverride = ScreensaverDisplayPolicy.MODE_LAUNCHER,
                wallpaperIntervalMinutes = 1) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                val prefs = activity.getSharedPreferences("rftv_preferences", 0)
                val started = SystemClock.elapsedRealtime()
                waitForDockFavorite(decor)
                val savedFavorites = prefs.getString("favorite_packages_order", "")
                fun home() {
                    waitUntilTrue("Home regains window focus and its Dock is usable") {
                        activity.hasWindowFocus() &&
                            findViewOnMain(decor) { it.tag == ALL_APPS_TAG && it.isShown } != null
                    }
                    assertFalse(activity.isFinishing || activity.isDestroyed)
                }
                fun catalogCycle() {
                    home()
                    focus(waitForView(decor, ALL_APPS_TAG))
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntilTrue("Catalog opens during sustained session") {
                        focusedView(decor)?.parent is android.widget.GridLayout
                    }
                    press(KeyEvent.KEYCODE_BACK)
                    waitUntilTrue("Catalog Back restores All apps") { focusedView(decor)?.tag == ALL_APPS_TAG }
                    home()
                }
                fun center(): View {
                    focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    return waitForView(decor, CONTROL_CENTER_TAG)
                }
                fun closeCenter() {
                    if (findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG } != null) {
                        press(KeyEvent.KEYCODE_BACK)
                        waitUntilTrue("Control Center closes") {
                            findViewOnMain(decor) { it.tag == CONTROL_CENTER_TAG } == null
                        }
                    }
                    home()
                }
                fun settingsCycle() {
                    val intent = Intent(android.provider.Settings.ACTION_SETTINGS)
                    val target = requireNotNull(intent.resolveActivity(activity.packageManager)).packageName
                    instrumentation.runOnMainSync { activity.startActivity(intent) }
                    waitUntilTrue("External Settings really becomes foreground") {
                        !activity.hasWindowFocus() && remote.currentPackageName == target
                    }
                    press(KeyEvent.KEYCODE_BACK)
                    waitUntilTrue("Return from external Settings") {
                        activity.hasWindowFocus() && remote.currentPackageName == activity.packageName
                    }
                    home()
                }
                fun saverCycle() {
                    val monitor = instrumentation.addMonitor(ScreensaverActivity::class.java.name, null, false)
                    var saver: ScreensaverActivity? = null
                    try {
                        val overlay = center()
                        focus(waitUntil("Screensaver tile") {
                            findViewOnMain(overlay) { it.contentDescription == "Заставка" }
                        })
                        press(KeyEvent.KEYCODE_DPAD_CENTER)
                        saver = instrumentation.waitForMonitorWithTimeout(monitor, WAIT_TIMEOUT_MS) as? ScreensaverActivity
                        val launched = requireNotNull(saver)
                        waitUntilTrue("Screensaver window receives focus") { launched.hasWindowFocus() }
                        press(KeyEvent.KEYCODE_DPAD_LEFT)
                        waitUntilTrue("Screensaver is dismissed") { launched.isFinishing || launched.isDestroyed }
                        waitUntilTrue("Launcher window receives focus") { activity.hasWindowFocus() }
                        assertEquals(1, monitor.hits)
                    } finally {
                        instrumentation.runOnMainSync { saver?.finish() }
                        instrumentation.removeMonitor(monitor)
                    }
                    closeCenter()
                }
                fun fullWallpaper(index: Int): Boolean {
                    val key = WallpaperImageUrls.selectionKey(false, index)
                    return findViewOnMain(decor) { view ->
                        view is android.widget.ImageView && launcher.homeWallpaperFullSelectionKey == key &&
                            view.contentDescription?.contains(" — ") == true &&
                            (view.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.isRecycled == false
                    } != null
                }
                fun rotation() {
                    home()
                    val before = prefs.getInt("wallpaper_light", 0)
                    val deadline = SystemClock.elapsedRealtime() + 85_000L
                    while (SystemClock.elapsedRealtime() < deadline) {
                        val index = prefs.getInt("wallpaper_light", 0)
                        if (index != before && index in setOf(0, 3) && fullWallpaper(index)) return
                        instrumentation.waitForIdleSync()
                        SystemClock.sleep(250)
                    }
                    throw AssertionError("Scheduled carousel did not deliver a different full wallpaper: before=$before current=" +
                        prefs.getInt("wallpaper_light", 0))
                }
                fun pss(label: String): Int {
                    home()
                    // Compare settled Home views, not transient allocations from open panels.
                    Runtime.getRuntime().gc()
                    SystemClock.sleep(700)
                    instrumentation.waitForIdleSync()
                    val info = android.os.Debug.MemoryInfo()
                    android.os.Debug.getMemoryInfo(info)
                    val value = info.totalPss
                    assertTrue("PSS sample must be available", value > 0)
                    android.util.Log.i("RFTV_SESSION", "$label PSS_KiB=$value")
                    return value
                }
                // Warm both selected images and ordinary navigation before establishing a baseline.
                catalogCycle()
                saverCycle()
                settingsCycle()
                rotation()
                rotation()
                val baseline = List(3) { pss("warm-$it") }.sorted()[1]
                repeat(6) { round ->
                    catalogCycle()
                    center()
                    closeCenter()
                    if (round % 2 == 0) saverCycle() else settingsCycle()
                    if (round == 2) {
                        try {
                            remote.sleep()
                            waitUntilTrue("Emulator display sleeps") { !remote.isScreenOn }
                            SystemClock.sleep(1000)
                        } finally {
                            remote.wakeUp()
                        }
                        waitUntilTrue("Emulator display wakes") { remote.isScreenOn }
                        home()
                        catalogCycle()
                    }
                    val result = RftvWeatherRepository.loadResult(context, force = true)
                    assertFalse("Offline refresh cannot be presented as fresh", result.refreshed)
                    assertEquals(location.key, result.snapshot.locationKey)
                    assertEquals(savedFavorites, prefs.getString("favorite_packages_order", ""))
                    readings += pss("round-$round")
                }
                rotation()
                val end = List(3) { pss("end-$it") }.sorted()[1]
                val allowedGrowth = maxOf(48 * 1024, minOf(64 * 1024, baseline / 4))
                val elapsed = SystemClock.elapsedRealtime() - started
                val summary = "elapsed_ms=$elapsed baseline_KiB=$baseline rounds_KiB=$readings end_KiB=$end allowed_growth_KiB=$allowedGrowth offline_attempts=${failures.get()}"
                android.util.Log.i("RFTV_SESSION", summary)
                println("RFTV_SESSION $summary")
                assertTrue("Sustained session must actually run several minutes: $summary", elapsed >= 180_000L)
                assertTrue("Sustained Home PSS growth exceeds budget: $summary", end - baseline <= allowedGrowth)
                assertTrue("Offline paths were exercised", failures.get() >= 6)
                assertEquals(savedFavorites, prefs.getString("favorite_packages_order", ""))
                assertEquals(setOf("0", "3"), prefs.getStringSet("wallpaper_light_carousel_items", null))
                catalogCycle()
            }
        } finally {
            RftvWeatherRepository.providerFailureForTest = null
            val restore = cache.edit().clear()
            savedCache.forEach { (key, value) -> restore.putString(key, value as String) }
            check(restore.commit())
        }
    }

    @Test
    fun catalogBackDoesNotReuseWallpaperAcrossAutomaticThemeBoundary() {
        withMainActivity(themeMode = 2, minimumFavorites = 1) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val prefs = launcher.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val light = WallpaperImageUrls.selectionKey(false, prefs.getInt("wallpaper_light", 0).coerceIn(0, 9))
            val dark = WallpaperImageUrls.selectionKey(true, prefs.getInt("wallpaper_dark", 0).coerceIn(0, 9))
            instrumentation.runOnMainSync {
                launcher.homeThemeHourProvider = { 12 }
                launcher.refreshHomeThemeForClock()
            }
            val oldImage = waitUntil("Complete light wallpaper loads") {
                findViewOnMain(decor) { view ->
                    view is android.widget.ImageView && launcher.homeWallpaperFullSelectionKey == light &&
                        view.contentDescription?.contains(" — ") == true &&
                        view.drawable is android.graphics.drawable.BitmapDrawable
                }
            } as android.widget.ImageView
            val original = AtomicReference<android.graphics.Bitmap>()
            instrumentation.runOnMainSync {
                original.set((oldImage.drawable as android.graphics.drawable.BitmapDrawable).bitmap)
            }
            val requests = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeHomeWallpaperRequestForTest = { requests.incrementAndGet() }
            try {
                focus(waitForView(decor, ALL_APPS_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Catalog opens before theme changes") { focusedView(decor)?.parent is android.widget.GridLayout }
                instrumentation.runOnMainSync { launcher.homeThemeHourProvider = { 21 } }
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back loads the dark wallpaper and restores focus") {
                    findViewOnMain(decor) { view ->
                        view is android.widget.ImageView && launcher.homeWallpaperFullSelectionKey == dark &&
                            view.contentDescription?.contains(" — ") == true &&
                            (view.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let {
                                it !== original.get() && !it.isRecycled
                            } == true
                    } != null && focusedView(decor)?.tag == ALL_APPS_TAG
                }
                assertEquals("Different theme needs one fresh full decode", 1, requests.get())
            } finally {
                launcher.beforeHomeWallpaperRequestForTest = null
            }
        }
    }

    @Test
    fun catalogGridFitsPanelAtEveryScale() {
        val failures = mutableListOf<String>()
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, minimumFavorites = 1) { activity ->
                val decor = activity.window.decorView
                val (allApps, _) = waitForDockFavorite(decor)
                focus(allApps)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val grid = waitUntil("Catalog grid must be laid out at scale $scale") {
                    (focusedView(decor)?.parent as? android.widget.GridLayout)
                        ?.takeIf { it.width > 0 && it.childCount > 0 && it.getChildAt(0).width > 0 }
                } as android.widget.GridLayout
                val hint = waitForView(decor, "rftv-catalog-hint") as TextView
                instrumentation.runOnMainSync {
                    assertFalse("The help text must not intercept remote focus", hint.isFocusable)
                    assertTrue(hint.text.contains("Удерживай OK") && hint.text.contains("Назад"))
                    assertTrue("The hint fits the catalog width", hint.width <= grid.width)
                    val rightEdge = grid.width - grid.paddingRight
                    for (index in 0 until grid.childCount) {
                        val tile = grid.getChildAt(index) as android.widget.LinearLayout
                        val frame = tile.getChildAt(0)
                        if (tile.left < grid.paddingLeft || tile.right > rightEdge ||
                            frame.left < tile.paddingLeft || frame.right > tile.width - tile.paddingRight) {
                            failures.add("scale=$scale tile=$index grid=${grid.width} horizontal=${tile.left}..${tile.right} icon=${frame.left}..${frame.right} tileWidth=${tile.width}")
                        }
                    }
                    android.util.Log.i("RFTV_TV_BOUNDS", "catalog scale=$scale grid=${grid.width} cols=${grid.columnCount} tiles=${grid.childCount}")
                }
                press(KeyEvent.KEYCODE_BACK)
            }
        }
        assertTrue("Catalog tiles and icon frames must fit horizontally: ${failures.joinToString("; ")}", failures.isEmpty())
    }

    @Test
    fun iconQueueResumesWhenAnAncestorBecomesVisibleWithoutScrolling() {
        withMainActivity(launcherScale = 100) { activity ->
            val launcher = activity as MainActivity
            val window = AtomicReference<android.app.Dialog>()
            val parent = AtomicReference<android.widget.FrameLayout>()
            val row = AtomicReference<android.widget.LinearLayout>()
            val image = AtomicReference<android.widget.ImageView>()
            try {
                instrumentation.runOnMainSync {
                    val fixture = android.app.Dialog(launcher)
                    val outer = android.widget.FrameLayout(launcher).apply { visibility = View.INVISIBLE }
                    val inner = android.widget.LinearLayout(launcher)
                    val preview = android.widget.ImageView(launcher)
                    inner.addView(preview, android.widget.LinearLayout.LayoutParams(100, 100))
                    outer.addView(inner, android.widget.FrameLayout.LayoutParams(100, 100))
                    fixture.setContentView(outer, ViewGroup.LayoutParams(180, 160))
                    launcher.loadVisibleCatalogIcons(inner, listOf(launcher.packageName to preview), 42)
                    fixture.show()
                    window.set(fixture)
                    parent.set(outer)
                    row.set(inner)
                    image.set(preview)
                }
                waitUntilTrue("Invisible ancestor still lays out unchanged child bounds") {
                    row.get().width == 100 && row.get().height == 100
                }
                instrumentation.runOnMainSync {
                    assertFalse(image.get().isShown)
                    assertNull(image.get().tag)
                    assertNull(image.get().drawable)
                    parent.get().visibility = View.VISIBLE
                }
                try {
                    waitUntilTrue("An icon must be requested after its unchanged ancestor is shown") {
                        image.get().tag?.toString()?.startsWith("rftv-app-icon:") == true &&
                            image.get().drawable is android.graphics.drawable.BitmapDrawable
                    }
                } catch (failure: AssertionError) {
                    val state = AtomicReference<String>()
                    instrumentation.runOnMainSync {
                        val preview = image.get()
                        val bounds = android.graphics.Rect()
                        state.set("parentVisibility=${parent.get().visibility}, rowShown=${row.get().isShown}, " +
                            "imageShown=${preview.isShown}, attached=${preview.isAttachedToWindow}, " +
                            "visible=${preview.getGlobalVisibleRect(bounds)}, bounds=$bounds, tag=${preview.tag}, drawable=${preview.drawable}")
                    }
                    throw AssertionError("Visibility transition did not load artwork: ${state.get()}", failure)
                }
                assertEquals(100, row.get().width)
            } finally { instrumentation.runOnMainSync { window.get()?.dismiss() } }
        }
    }

    @Test
    fun catalogIconQueueDefersOffscreenImagesUntilScrollMakesThemVisible() {
        withMainActivity(launcherScale = 100) { activity ->
            val launcher = activity as MainActivity
            val window = AtomicReference<android.app.Dialog>()
            val scroll = AtomicReference<android.widget.ScrollView>()
            val views = AtomicReference<List<android.widget.ImageView>>()
            try {
                instrumentation.runOnMainSync {
                    val fixture = android.app.Dialog(launcher)
                    val viewport = android.widget.ScrollView(launcher)
                    val column = android.widget.LinearLayout(launcher).apply {
                        orientation = android.widget.LinearLayout.VERTICAL
                    }
                    val images = List(8) { android.widget.ImageView(launcher) }
                    val cell = RftvDesignSystem.px(launcher, 64)
                    images.forEach { column.addView(it, android.widget.LinearLayout.LayoutParams(cell, cell)) }
                    viewport.addView(column)
                    fixture.setContentView(viewport, ViewGroup.LayoutParams(
                        RftvDesignSystem.px(launcher, 160), RftvDesignSystem.px(launcher, 130)))
                    launcher.loadVisibleCatalogIcons(column, images.map { launcher.packageName to it }, 42)
                    fixture.show()
                    window.set(fixture)
                    scroll.set(viewport)
                    views.set(images)
                }
                waitUntilTrue("First visible catalog icon must load") {
                    val loaded = java.util.concurrent.atomic.AtomicBoolean()
                    instrumentation.runOnMainSync { loaded.set(views.get().first().drawable is android.graphics.drawable.BitmapDrawable) }
                    loaded.get()
                }
                instrumentation.runOnMainSync {
                    val last = views.get().last()
                    assertFalse(last.getGlobalVisibleRect(android.graphics.Rect()))
                    assertNull("Offscreen icon must not even be requested", last.tag)
                    assertNull(last.drawable)
                    scroll.get().scrollTo(0, scroll.get().getChildAt(0).height)
                }
                waitUntilTrue("Scrolled catalog icon must be requested and loaded") {
                    val loaded = java.util.concurrent.atomic.AtomicBoolean()
                    instrumentation.runOnMainSync {
                        val last = views.get().last()
                        loaded.set(last.tag?.toString()?.startsWith("rftv-app-icon:") == true &&
                            last.drawable is android.graphics.drawable.BitmapDrawable)
                    }
                    loaded.get()
                }
            } finally { instrumentation.runOnMainSync { window.get()?.dismiss() } }
        }
    }

    @Test
    fun packageIconCacheUsesActualRasterSizeAcrossScales() {
        withMainActivity(themeMode = 1, launcherScale = 100) { activity ->
            val launcher = activity as MainActivity
            val window = AtomicReference<android.app.Dialog>()
            val image = AtomicReference<android.widget.ImageView>()
            val oldScale = RftvDesignSystem.launcherScalePercent()
            try {
                instrumentation.runOnMainSync {
                    val fixture = android.app.Dialog(launcher)
                    val icon = android.widget.ImageView(launcher)
                    fixture.setContentView(icon)
                    fixture.show()
                    window.set(fixture)
                    image.set(icon)
                }
                waitUntilTrue("Icon fixture attached") { image.get().isAttachedToWindow }
                fun request(scale: Int): android.graphics.Bitmap {
                    val expected = AtomicReference<Int>()
                    instrumentation.runOnMainSync {
                        RftvDesignSystem.setLauncherScalePercent(scale)
                        expected.set(RftvDesignSystem.px(launcher, 42).coerceAtLeast(1))
                        image.get().setImageDrawable(null)
                        launcher.loadCatalogIcon(launcher.packageName, image.get(), sizeDp = 42)
                    }
                    val loaded = AtomicReference<android.graphics.Bitmap>()
                    waitUntilTrue("Icon bitmap must match physical raster size at $scale%") {
                        instrumentation.runOnMainSync {
                            val bitmap = (image.get().drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                            if (bitmap != null && bitmap.width == expected.get() && bitmap.height == expected.get())
                                loaded.set(bitmap)
                        }
                        loaded.get() != null
                    }
                    return loaded.get()
                }
                val compact = request(50)
                val large = request(125)
                assertTrue(large.width > compact.width)
                assertNotSame(compact, large)
                assertEquals("Returning to compact must use its own raster size", compact.width, request(50).width)
            } finally {
                instrumentation.runOnMainSync {
                    window.get()?.dismiss()
                    RftvDesignSystem.setLauncherScalePercent(oldScale)
                }
            }
        }
    }

    @Test
    fun coalescedIconDecodeDeliversToEveryStillMatchingAttachedTile() {
        withMainActivity(launcherScale = 100) { activity ->
            val launcher = activity as MainActivity
            val window = AtomicReference<android.app.Dialog>()
            val views = AtomicReference<List<android.widget.ImageView>>()
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val calls = java.util.concurrent.atomic.AtomicInteger()
            try {
                instrumentation.runOnMainSync {
                    val fixture = android.app.Dialog(launcher)
                    val row = android.widget.LinearLayout(launcher)
                    val images = List(3) { android.widget.ImageView(launcher) }
                    images.forEach { row.addView(it, android.widget.LinearLayout.LayoutParams(80, 80)) }
                    fixture.setContentView(row)
                    fixture.show()
                    window.set(fixture)
                    views.set(images)
                    launcher.beforeAppIconDecodeForTest = { id, _ ->
                        if (id == launcher.packageName) {
                            calls.incrementAndGet()
                            entered.countDown()
                            check(release.await(10, java.util.concurrent.TimeUnit.SECONDS))
                        }
                    }
                }
                waitUntilTrue("All icon fixture tiles attached") { views.get().all { it.isAttachedToWindow } }
                instrumentation.runOnMainSync {
                    launcher.loadCatalogIcon(launcher.packageName, views.get()[0], sizeDp = 42)
                }
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.runOnMainSync {
                    val images = views.get()
                    assertTrue(images.all { it.isAttachedToWindow && it.drawable == null })
                    launcher.loadCatalogIcon(launcher.packageName, images[1], sizeDp = 42)
                    launcher.loadCatalogIcon(launcher.packageName, images[2], sizeDp = 42)
                    images[2].tag = "rebound-to-a-different-icon"
                }
                release.countDown()
                waitUntilTrue("Both same-size visible targets must receive the coalesced icon") {
                    val loaded = java.util.concurrent.atomic.AtomicBoolean()
                    instrumentation.runOnMainSync {
                        val images = views.get()
                        val first = (images[0].drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        val second = (images[1].drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        loaded.set(first != null && first === second && !first.isRecycled)
                    }
                    loaded.get()
                }
                assertEquals(1, calls.get())
                instrumentation.runOnMainSync { assertNull(views.get()[2].drawable) }
            } finally {
                release.countDown()
                instrumentation.runOnMainSync {
                    launcher.beforeAppIconDecodeForTest = null
                    window.get()?.dismiss()
                }
            }
        }
    }

    @Test
    fun wallpaperPickerDefersOffscreenThumbnailRequestsUntilRemoteScroll() {
        withMainActivity(themeMode = 0, launcherScale = 100) { activity ->
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_ENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            focus(waitUntil("Open launcher settings") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            })
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val first = waitForView(decor, "wallpaper-select-light-0")
            val last = waitForView(decor, "wallpaper-select-light-9")
            val firstImage = (waitForView(decor, "wallpaper-preview-light-0") as ViewGroup).getChildAt(0) as android.widget.ImageView
            val lastImage = (waitForView(decor, "wallpaper-preview-light-9") as ViewGroup).getChildAt(0) as android.widget.ImageView
            focus(first)
            waitUntilTrue("Visible wallpaper thumbnail must be requested") {
                firstImage.tag != null
            }
            instrumentation.runOnMainSync {
                assertNull("Offscreen wallpaper must not enqueue a decode", lastImage.tag)
                assertNull(lastImage.drawable)
            }
            repeat(9) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
            waitUntilTrue("Remote scroll must reach the last wallpaper") { focusedView(decor) === last }
            waitUntilTrue("The newly visible wallpaper must be requested") { lastImage.tag != null }
        }
    }

    @Test
    fun leavingAppearanceCancelsUnneededWallpaperThumbnailWork() {
        withMainActivity(themeMode = 0) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val interrupted = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val attempts = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeWallpaperThumbnailReadForTest = {
                attempts.incrementAndGet()
                entered.countDown()
                try {
                    check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
                } catch (cancelled: InterruptedException) {
                    interrupted.countDown()
                    throw cancelled
                }
            }
            try {
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_ENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Open launcher settings") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                focus(waitForView(decor, "wallpaper-select-light-0"))
                assertTrue(entered.await(10, java.util.concurrent.TimeUnit.SECONDS))
                focus(waitForView(decor, "settings-nav-TV_MANAGER"))
                waitForView(decor, SettingsNavigationSpec.RETURN_TV_DEVICE_INFO)
                assertTrue("The in-flight thumbnail must be interrupted on leaving Appearance",
                    interrupted.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals("Queued obsolete thumbnail work must not start", 1, attempts.get())
                assertNull(findViewOnMain(decor) { it.tag == "wallpaper-preview-light-0" })
            } finally {
                release.countDown()
                launcher.beforeWallpaperThumbnailReadForTest = null
            }
        }
    }

    @Test
    fun settingsAddShortcutShowsRealIconsAndReturnsToApplicationsAcrossScales() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, seedFavorites = false, emptyDock = true) { activity ->
                val launcher = activity as MainActivity
                val decor = activity.window.decorView
                val prefs = activity.getSharedPreferences("rftv_preferences", 0)
                val loaded = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync { launcher.loadInstalledApps { loaded.countDown() } }
                assertTrue(loaded.await(15, java.util.concurrent.TimeUnit.SECONDS))
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Open launcher settings") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val nav = waitForView(decor, "settings-nav-APPLICATIONS")
                focus(nav)
                val entryTag = "rftv-settings-add-dock-shortcuts"
                focus(waitForView(decor, entryTag))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "rftv-add-shortcuts-grid")
                val pickerHint = waitForView(decor, "rftv-add-shortcuts-hint") as TextView
                instrumentation.runOnMainSync {
                    assertFalse(pickerHint.isFocusable)
                    assertTrue(pickerHint.text.contains("OK — добавить") && pickerHint.text.contains("Назад — настройки"))
                }
                pressLong(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Held Back returns only to the exact Applications entry") { focusedView(decor)?.tag == entryTag }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val grid = waitForView(decor, "rftv-add-shortcuts-grid") as android.widget.GridLayout
                val heading = waitForView(decor, "rftv-add-shortcuts-heading")
                val viewport = grid.parent.parent as android.widget.ScrollView
                val lastRow = (grid.childCount - 1) / grid.columnCount
                val tile = grid.getChildAt(lastRow * grid.columnCount)
                waitUntilTrue("First grid tile initially focused") { focusedView(decor) === grid.getChildAt(0) }
                for (row in 1..lastRow) {
                    press(KeyEvent.KEYCODE_DPAD_DOWN)
                    waitUntilTrue("DPAD reaches row $row at $scale%") { focusedView(decor) === grid.getChildAt(row * grid.columnCount) }
                }
                val id = tile.tag as String
                waitUntilTrue("Visible Add shortcut loads a real app icon") {
                    findViewOnMain(tile) { it is android.widget.ImageView && it.drawable != null } != null
                }
                instrumentation.runOnMainSync {
                    val bounds = android.graphics.Rect()
                    val rootBounds = android.graphics.Rect()
                    val headingBounds = android.graphics.Rect()
                    val viewportBounds = android.graphics.Rect()
                    assertTrue(tile.getGlobalVisibleRect(bounds))
                    assertTrue(decor.getGlobalVisibleRect(rootBounds))
                    assertTrue(heading.getGlobalVisibleRect(headingBounds))
                    assertTrue(viewport.getGlobalVisibleRect(viewportBounds))
                    assertTrue(rootBounds.contains(bounds))
                    assertTrue("Grid must be clipped to its viewport", viewport.clipChildren && viewport.clipToPadding)
                    assertTrue("Selected tile must not overlap fixed heading", bounds.top >= headingBounds.bottom)
                    val icon = findView(tile) { it is android.widget.ImageView }!!
                    val label = findView(tile) { it is TextView }!!
                    for (child in listOf(icon, label)) {
                        val visible = android.graphics.Rect()
                        assertTrue("Selected icon and label remain visible", child.getGlobalVisibleRect(visible))
                        assertTrue("Selected child is not vertically clipped", visible.height() >= child.height - 1)
                        assertTrue(viewportBounds.contains(visible))
                    }
                    val first = android.graphics.Rect()
                    if (grid.getChildAt(0).getGlobalVisibleRect(first)) {
                        assertTrue("Scrolled upper row must never paint over the heading", first.top >= viewportBounds.top)
                    }
                    if (scale == 125 && InstrumentationRegistry.getArguments().getString("requireAddPickerScroll") == "true") {
                        assertTrue("Populated native fixture must actually exercise vertical scrolling", viewport.scrollY > 0)
                    }
                }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Add persists without leaving for Home") {
                    prefs.getString("favorite_packages_order", "") == id &&
                        findViewOnMain(decor) { it.tag == "rftv-add-shortcuts-grid" ||
                            it is TextView && it.text == "Нет новых приложений для добавления." } != null &&
                        findViewOnMain(decor) { it.tag == CONTROL_CENTER_TRIGGER_TAG } == null
                }
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back after adding restores the settings entry") { focusedView(decor)?.tag == entryTag }
                press(KeyEvent.KEYCODE_DPAD_LEFT)
                waitUntilTrue("Left returns to Applications navigation") { focusedView(decor)?.tag == "settings-nav-APPLICATIONS" }
                press(KeyEvent.KEYCODE_BACK)
                assertNotNull(waitForView(decor, id))
            }
        }
    }

    @Test
    fun horizontalWallpaperNavigationNeverJumpsBetweenThemeRows() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, minimumFavorites = 1) { activity ->
                val decor = activity.window.decorView
                waitForDockFavorite(decor)
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Open settings") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                for (theme in listOf("light", "dark")) {
                    focus(waitForView(decor, "wallpaper-select-$theme-0"))
                    for (index in 1..9) {
                        press(KeyEvent.KEYCODE_DPAD_RIGHT)
                        waitUntilTrue("Right stays in $theme row at $scale%, tile $index") {
                            focusedView(decor)?.tag == "wallpaper-select-$theme-$index"
                        }
                    }
                    press(KeyEvent.KEYCODE_DPAD_RIGHT)
                    waitUntilTrue("Right at last tile stays on same theme") { focusedView(decor)?.tag == "wallpaper-select-$theme-9" }
                    for (index in 8 downTo 0) {
                        press(KeyEvent.KEYCODE_DPAD_LEFT)
                        waitUntilTrue("Left stays in $theme row at $scale%, tile $index") {
                            focusedView(decor)?.tag == "wallpaper-select-$theme-$index"
                        }
                    }
                }
            }
        }
    }

    @Test
    fun screensaverModeSelectionStaysInSettingsAndRestoresFocus() {
        for (scale in listOf(50, 75, 100, 125)) {
            withMainActivity(launcherScale = scale, minimumFavorites = 1,
                screensaverModeOverride = ScreensaverDisplayPolicy.MODE_SYSTEM) { activity ->
                val decor = activity.window.decorView
                val prefs = activity.getSharedPreferences("rftv_preferences", 0)
                waitForDockFavorite(decor)
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Open settings") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                focus(waitForView(decor, "settings-nav-SCREENSAVER_WEATHER"))
                for (mode in listOf(ScreensaverDisplayPolicy.MODE_LAUNCHER, ScreensaverDisplayPolicy.MODE_SYSTEM)) {
                    val tag = "screensaver-mode-$mode"
                    focus(waitForView(decor, tag))
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntilTrue("Chosen mode persists at $scale%: $mode") {
                        prefs.getString("screensaver_mode", null) == mode
                    }
                    waitUntilTrue("RFTV retains window focus after choosing $mode at $scale%") {
                        activity.hasWindowFocus()
                    }
                    try {
                        waitUntilTrue("Chosen mode stays focused at $scale%: $mode") {
                            focusedView(decor)?.tag == tag
                        }
                    } catch (error: AssertionError) {
                        throw AssertionError("Expected $tag after mode selection, actual focus=${focusedView(decor)?.tag}; " +
                            "RFTV window=${activity.hasWindowFocus()}, city present=${findViewOnMain(decor) { it.tag == "system-weather-city" } != null}",
                            error)
                    }
                    assertNotNull(waitForView(decor, "screensaver-system-settings"))
                    assertNotNull(waitForView(decor, "system-weather-city"))
                    if (mode == ScreensaverDisplayPolicy.MODE_LAUNCHER) {
                        assertNotNull(waitForView(decor, "screensaver-timeout-5"))
                    } else assertNull(findViewOnMain(decor) { it.tag == "screensaver-timeout-5" })
                }
            }
        }
    }

    @Test
    fun screensaverWeatherSectionIsReachableAtCompactAndLargeLauncherScales() {
        for (scale in listOf(50, 125)) {
            withMainActivity(themeMode = 1, launcherScale = scale, minimumFavorites = 1) { activity ->
                val decor = activity.window.decorView
                waitForDockFavorite(decor)
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Open launcher settings") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertNotNull(findViewOnMain(decor) { it.tag == "launcher-scale-$scale" })
                assertTrue("Appearance must not contain weather or screensaver controls",
                    findViewOnMain(decor) { it.tag == "screensaver-mode-system" ||
                        it.tag == "system-weather-city" } == null)
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                val sectionLabel = waitUntil("Screensaver and Weather selected at scale $scale") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text == "Заставка и погода" }
                } as android.widget.TextView
                instrumentation.runOnMainSync {
                    val bounds = android.graphics.Rect()
                    assertTrue(sectionLabel.getGlobalVisibleRect(bounds))
                    assertTrue("Section label must fit in its two lines", sectionLabel.layout != null &&
                        (0 until sectionLabel.lineCount).all { sectionLabel.layout.getEllipsisCount(it) == 0 })
                }
                assertTrue(findViewOnMain(decor) { it.tag == "launcher-scale-$scale" } == null)
                assertNotNull(findViewOnMain(decor) { it.tag == "screensaver-timeout-5" })
                assertNotNull(findViewOnMain(decor) { it.tag == "screensaver-brightness-50" })
                assertTrue(findViewOnMain(decor) { it.tag == "system-home-picker" } == null)
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                waitUntilTrue("Right enters the first screensaver setting") {
                    focusedView(decor)?.tag == "screensaver-mode-system"
                }
                repeat(12) {
                    if (focusedView(decor)?.tag != "system-weather-city") press(KeyEvent.KEYCODE_DPAD_DOWN)
                }
                waitUntilTrue("City must be reachable by D-pad without entering System") {
                    focusedView(decor)?.tag == "system-weather-city"
                }
                instrumentation.runOnMainSync {
                    val city = findView(decor) { it.tag == "system-weather-city" }!!
                    assertTrue(city.getGlobalVisibleRect(android.graphics.Rect()))
                }
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
            }
        }
    }

    @Test
    fun settingsSidebarMovesFocusWithDpadAfterOpeningFromControlCenter() {
        val mode = InstrumentationRegistry.getArguments().getString("tvTheme")?.toIntOrNull() ?: 0
        withMainActivity(themeMode = mode) { activity ->
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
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
            waitUntilTrue("The new screensaver and weather section must receive focus") {
                focusedView(decor)?.let { view ->
                    findView(view) { it is android.widget.TextView && it.text == "Заставка и погода" } != null
                } == true
            }
            assertNotNull("Weather must be in the same section as the screensaver",
                findViewOnMain(decor) { it.tag == "system-weather-city" })
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            val nextSettingsFocus = focusedView(decor)
            val applicationsSection = waitUntil("Settings must expose the Applications navigation item") {
                findViewOnMain(decor) { view ->
                    view is android.widget.LinearLayout && view.isFocusable && findView(view) {
                        it is android.widget.TextView && it.text == "Приложения и ярлыки"
                    } != null
                }
            }
            assertSame("DPAD_DOWN must move focus from Screensaver and Weather to Applications", applicationsSection, nextSettingsFocus)
            assertTrue("Settings focus must remain inside the Activity window", isDescendantOf(nextSettingsFocus!!, decor))

            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            val addEntry = waitForView(decor, "rftv-settings-add-dock-shortcuts")
            assertSame("RIGHT enters Add shortcuts, the first Applications action", addEntry, focusedView(decor))
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            val appCatalogEntry = waitUntil("the Applications section must expose its catalog subpage") {
                findViewOnMain(decor) { it.tag == SETTINGS_APP_CATALOG_TAG }
            }
            waitUntilTrue("Down reaches the catalog") { focusedView(decor) === appCatalogEntry }

            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("the Settings catalog subpage must open") {
                focusedView(decor)?.takeIf { it !== appCatalogEntry && isDescendantOf(it, decor) }
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from the Settings subpage must restore its exact entry tile") {
                findViewOnMain(decor) { it.tag == SETTINGS_APP_CATALOG_TAG }?.hasFocus() == true
            }

            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("Hidden apps tile") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_HIDDEN_APPS
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Hidden apps must open") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_HIDDEN_APPS } == null
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back must restore hidden apps") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_HIDDEN_APPS
            }

            // Move from Applications to TV Manager using the remote, then verify
            // all four destinations and the search-free manual package list.
            press(KeyEvent.KEYCODE_DPAD_LEFT)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            val tvManagerSection = waitUntil("TV Manager must be the next Settings section") {
                findViewOnMain(decor) { view ->
                    view.isFocusable && findView(view) {
                        it is android.widget.TextView && it.text == "ТВ-менеджер"
                    } != null
                }
            }
            assertTrue("DPAD_DOWN must move focus to TV Manager", tvManagerSection.hasFocus())
            press(KeyEvent.KEYCODE_DPAD_RIGHT)

            val tvSectionTags = listOf(
                SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS,
                SettingsNavigationSpec.RETURN_TV_CLEANUP,
                SettingsNavigationSpec.RETURN_TV_DISABLED,
                SettingsNavigationSpec.RETURN_TV_RECOVERY,
                SettingsNavigationSpec.RETURN_TV_DEVICE_INFO
            )
            tvSectionTags.forEach { tag ->
                assertNotNull("TV Manager must expose destination $tag", findViewOnMain(decor) { it.tag == tag })
            }
            assertTrue(
                "The first TV Manager destination must receive focus",
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS }?.hasFocus() == true
            )
            for (tag in tvSectionTags.drop(1)) {
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                waitUntilTrue("Down follows the five manager actions in order") { focusedView(decor)?.tag == tag }
            }
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("Manager guide is reachable with the remote") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_HELP
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("Guide shows read-only instructions") {
                findViewOnMain(decor) { it is android.widget.TextView && it.text == LauncherHelpText.TV_TITLE }
            }
            assertNotNull(findViewOnMain(decor) { it is android.widget.TextView && it.text == LauncherHelpText.tvManagerSteps.first().text })
            assertNull(findViewOnMain(decor) { it.tag == "tv-adb-connect" || it.tag == "tv-enable-all" || it.tag == "tv-restore-rftv" })
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from Guide restores its exact Settings tile") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_HELP
            }
            press(KeyEvent.KEYCODE_DPAD_UP)
            waitUntilTrue("Up from Guide returns to TV information") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_DEVICE_INFO
            }
            fun openManagerTile(title: String) {
                val tile = waitUntil("TV Manager must expose $title") {
                    findViewOnMain(decor) { view ->
                        view.isFocusable && view.isClickable && findView(view) {
                                it is android.widget.TextView && it.text == title
                            } != null
                    }
                }
                focus(tile)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
            }
            fun waitForText(label: String) {
                val observed = waitUntil("TV Manager must render $label") {
                    findViewOnMain(decor) { it is android.widget.TextView && it.text == label }
                }
                if (label in setOf("ЛОКАЛЬНЫЙ ADB", "Нет проверенного списка для этой прошивки")) {
                    val heading = waitForView(decor, "tv-panel-heading")
                    val status = findViewOnMain(decor) { it.tag == "tv-adb-status" }
                    val action = findViewOnMain(decor) { it.tag == "tv-adb-connect" }
                        ?: findViewOnMain(decor) { it is android.widget.TextView && it.text == "Открыть ручную очистку" }
                    recordBounds(label, listOfNotNull(heading, observed, status, action))
                }
                assertTrue("The launcher must remain active in $label", !activity.isFinishing && !activity.isDestroyed)
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitForText("Данные по ТВ")
            val deviceHeading = waitForView(decor, "tv-panel-heading")
            val firmware = waitUntil("Firmware displayed locally") {
                findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Прошивка:") }
            }
            val cpu = waitUntil("CPU displayed locally") {
                findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Процессор:") }
            }
            recordBounds("Данные по ТВ", listOf(deviceHeading, firmware, cpu))
            assertNotNull(findViewOnMain(decor) {
                it is android.widget.TextView && it.text == "Fingerprint: ${android.os.Build.FINGERPRINT}"
            })
            assertNull(findViewOnMain(decor) {
                it is android.widget.TextView && it.text == "Подробности устройства"
            })
            assertNull(findViewOnMain(decor) { it is android.widget.EditText ||
                (it is android.widget.TextView && it.text == "Установленные пакеты") })
            val installedCount = waitUntil("Installed package count") {
                findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Установленных пакетов:") }
            } as android.widget.TextView
            val disabledCount = waitUntil("Disabled package count") {
                findViewOnMain(decor) { it is android.widget.TextView && it.text.startsWith("Отключённых пакетов:") }
            } as android.widget.TextView
            val checkedApps = activity.packageManager.getInstalledApplications(android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
            assertEquals("Установленных пакетов: ${checkedApps.size}", installedCount.text)
            assertEquals("Отключённых пакетов: ${checkedApps.count { !it.enabled }}", disabledCount.text)
            recordBounds("Счётчики ТВ", listOf(installedCount, disabledCount))
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from device info must restore its entry tile") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_DEVICE_INFO }?.hasFocus() == true
            }
            press(KeyEvent.KEYCODE_DPAD_UP)
            waitUntilTrue("Up from TV info reaches Recovery") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_RECOVERY
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitForText("Восстановление приложений")
            val recovery = waitForView(decor, "tv-restore-rftv")
            focus(recovery)
            recordBounds("Восстановление приложений", listOf(recovery))
            focus(recovery)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertTrue(UiDevice.getInstance(instrumentation).wait(
                Until.hasObject(By.text(Pattern.compile("(?s)Можно включить: 0.*Другие отключённые пакеты не изменятся.*"))), 5000))
            press(KeyEvent.KEYCODE_BACK)
            val enable = waitForView(decor, "tv-enable-all")
            focus(enable)
            waitUntilTrue("Broad enable remains fully visible after scrolling") {
                val visible = java.util.concurrent.atomic.AtomicBoolean(false)
                instrumentation.runOnMainSync {
                    val rect = android.graphics.Rect()
                    visible.set(enable.getGlobalVisibleRect(rect) && rect.height() == enable.height && rect.width() == enable.width)
                }
                visible.get()
            }
            recordBounds("Общее включение", listOf(waitForView(decor, "tv-panel-heading"), enable))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertTrue(UiDevice.getInstance(instrumentation).wait(
                Until.hasObject(By.text(Pattern.compile("(?s)Можно включить: 0.*Заблокировано:.*"))), 5000))
            press(KeyEvent.KEYCODE_BACK)
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from Recovery restores its own tile") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_RECOVERY
            }
            repeat(3) { press(KeyEvent.KEYCODE_DPAD_UP) }
            waitUntilTrue("Up reaches access") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitForText("Доступ к очистке")
            waitForText("Получить доступ")
            assertNull(findViewOnMain(decor) { it.tag == "tv-restore-rftv" || it.tag == "tv-enable-all" })
            if (android.os.Build.VERSION.SDK_INT < 30) {
                val attempts = java.util.concurrent.atomic.AtomicInteger()
                val finish = java.util.concurrent.CountDownLatch(1)
                instrumentation.runOnMainSync {
                    (activity as MainActivity).legacyAdbConnect = {
                        attempts.incrementAndGet()
                        finish.await(15, java.util.concurrent.TimeUnit.SECONDS)
                        throw SecurityException("Denied by test firmware")
                    }
                }
                val connect = waitForView(decor, "tv-adb-connect")
                assertEquals("Получить доступ", (connect as android.widget.TextView).text.toString())
                focus(connect)
                try {
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    waitUntil("OK must visibly start ADB before the worker returns") {
                        findViewOnMain(decor) { it.tag == "tv-adb-status" && it is android.widget.TextView &&
                            it.text.startsWith("Подключаем ADB") }
                    }
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                } finally {
                    finish.countDown()
                }
                waitUntil("The firmware denial and retry must remain visible") {
                    findViewOnMain(decor) { it.tag == "tv-adb-status" && it is android.widget.TextView &&
                        it.text.contains("прошивка запретила") &&
                        // setText updates immediately, while wrap-content height updates on the next traversal.
                        !it.isLayoutRequested && !decor.isLayoutRequested }
                }
                assertEquals(1, attempts.get())
                assertEquals("Настройки ТВ", connect.text.toString())
                recordBounds("ADB error", listOf(waitForView(decor, "tv-adb-status"), connect))
                val accessStatus = waitForView(decor, "tv-adb-status")
                instrumentation.runOnMainSync {
                    assertEquals(accessStatus.width, connect.width)
                }
                assertSame(connect, focusedView(decor))
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from Manager Settings must restore its exact Settings tile") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_MANAGER_SETTINGS }?.hasFocus() == true
            }
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("DPAD_DOWN must focus automatic cleanup") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_CLEANUP }?.hasFocus() == true
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitForText("Нет проверенного списка для этой прошивки")
            waitForText("Автоматическая очистка недоступна. В ручной очистке можно проверить рекомендации для похожих ТВ.")
            waitUntilTrue("Automatic cleanup must focus its first available action after scan") {
                (focusedView(decor) as? android.widget.TextView)?.text == "Открыть ручную очистку"
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from automatic cleanup must restore its entry") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_CLEANUP }?.hasFocus() == true
            }
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("DPAD_DOWN must focus Manual Cleanup") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_DISABLED }?.hasFocus() == true
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("Manual cleanup must finish loading its package list") {
                findViewOnMain(decor) { it is android.widget.TextView && it.tag == "manual-package-count" }
            }
            assertNull(
                "Manual cleanup must not show a package-name search field",
                findViewOnMain(decor) { it is android.widget.EditText && it.isShown }
            )
            val allFilter = waitUntil("Manual cleanup must expose its traffic-light filters") {
                findViewOnMain(decor) { it is android.widget.TextView && it.tag == "manual-filter:Все" }
            }
            val inventory = waitForView(decor, "manual-packages") as ViewGroup
            val installed = activity.packageManager.getInstalledApplications(
                android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS
            ).associateBy { it.packageName }
            fun visibleRows(): List<ViewGroup> = (0 until inventory.childCount)
                .map { inventory.getChildAt(it) }
                .filter { it.tag?.toString()?.startsWith("package-row:") == true }
                .map { it as ViewGroup }
            val heading = waitForView(decor, "tv-panel-heading")
            val status = waitForView(decor, "tv-adb-status") as android.widget.TextView
            val action = waitForView(decor, "tv-adb-connect")
            val filters = waitForView(decor, "manual-package-filters") as ViewGroup
            val count = waitForView(decor, "manual-package-count")
            waitUntilTrue("Initial manual list must lay out its first row") {
                val visible = java.util.concurrent.atomic.AtomicBoolean()
                instrumentation.runOnMainSync {
                    visible.set(visibleRows().firstOrNull()?.width?.let { it > 0 } == true)
                }
                visible.get()
            }
            instrumentation.runOnMainSync {
                val scroll = inventory.parent.parent as android.widget.ScrollView
                assertEquals("Measure before the package list has scrolled", 0, scroll.scrollY)
                assertTrue(scroll.clipChildren && scroll.clipToPadding)
                assertTrue((scroll.parent as ViewGroup).clipChildren)
                assertTrue(allFilter.isSelected)
                assertTrue((allFilter as android.widget.TextView).text.startsWith("✓"))
                assertTrue(status.text.contains("прошивка запретила"))
                val fullRows = visibleRows().takeWhile { row ->
                    val bounds = android.graphics.Rect()
                    row.getGlobalVisibleRect(bounds) && bounds.height() == row.height && bounds.width() == row.width
                }
                assertTrue("At least two full rows before scrolling, found ${fullRows.size}", fullRows.size >= 2)
                recordBoundsOnMain("Ручная очистка · полных строк ${fullRows.size}",
                    listOf(heading, status, action) + (0 until filters.childCount).map(filters::getChildAt) +
                        listOf(count) + fullRows)
            }
            // All rows exist for DPAD and filter semantics, but offscreen app icons must not
            // enqueue PackageManager icon rasterization until the user scrolls toward them.
            val lastId = AtomicReference<String>()
            instrumentation.runOnMainSync {
                val rows = visibleRows()
                val last = rows.last()
                val bounds = android.graphics.Rect()
                assertFalse("Last package must initially be outside the viewport", last.getGlobalVisibleRect(bounds))
                lastId.set(last.tag.toString().substringAfterLast(':'))
                assertNull("Do not request icons for offscreen packages",
                    findView(last) { it.tag?.toString()?.startsWith("rftv-app-icon:${lastId.get()}@") == true })
                val scroll = inventory.parent.parent as android.widget.ScrollView
                scroll.scrollTo(0, inventory.bottom)
            }
            waitUntilTrue("Scrolling requests the now-visible last package icon") {
                findViewOnMain(inventory) { it.tag?.toString()?.startsWith("rftv-app-icon:${lastId.get()}@") == true } != null
            }
            instrumentation.runOnMainSync { (inventory.parent.parent as android.widget.ScrollView).scrollTo(0, 0) }
            // The catalogue can legitimately recommend preloaded clients on emulator images.
            // ADB denial locks every switch; it does not erase the recommendation colour.
            val initialRowsByColour = AtomicReference<Map<String, List<String>>>()
            instrumentation.runOnMainSync {
                val rows = visibleRows()
                initialRowsByColour.set(rows.map { it.tag.toString() }.groupBy { it.split(':')[1] })
                assertEquals(installed.keys, rows.map { it.tag.toString().substringAfterLast(':') }.toSet())
                assertEquals(installed.size, rows.size)
                val green = rows.count { it.tag.toString().startsWith("package-row:GREEN:") }
                val yellow = rows.count { it.tag.toString().startsWith("package-row:YELLOW:") }
                val red = rows.size - green - yellow
                assertTrue((count as android.widget.TextView).text.toString().contains(
                    "Зелёные: $green · Жёлтые: $yellow · Красные: $red"))
                val order = rows.map { listOf("GREEN", "YELLOW", "RED").indexOf(it.tag.toString().split(':')[1]) }
                assertEquals(order.sorted(), order)
                assertTrue(rows.any { it.tag == "package-row:RED:${activity.packageName}" })
                for (row in rows) {
                    val info = row.getChildAt(row.childCount - 1)
                    val state = row.getChildAt(row.childCount - 2) as android.widget.Switch
                    assertTrue(info.isFocusable && info.isClickable && info.isEnabled)
                    assertEquals("i", (info as android.widget.TextView).text.toString())
                    assertTrue(!row.getChildAt(row.childCount - 3).hasFocusable())
                    if (row.width > 0) assertTrue(state.right <= info.left)
                    assertTrue(info.contentDescription.startsWith("Информация о пакете"))
                    assertEquals(View.VISIBLE, state.visibility)
                    assertTrue(!state.isEnabled && !state.isClickable && !state.isFocusable)
                    assertEquals(installed.getValue(row.tag.toString().substringAfterLast(':')).enabled, state.isChecked)
                }
            }
            val report = waitForView(decor, "manual-report")
            focus(report)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Report opens without a package action") { !decor.hasWindowFocus() }
            val buildInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
            val buildCode = if (android.os.Build.VERSION.SDK_INT >= 28) buildInfo.longVersionCode else buildInfo.versionCode.toLong()
            val buildLabel = Pattern.quote("RFTV ${buildInfo.versionName} ($buildCode)")
            assertTrue("Report identifies the installed launcher and explains source recommendations even without available switches",
                UiDevice.getInstance(instrumentation).wait(Until.hasObject(By.text(Pattern.compile(
                    "(?s).*$buildLabel.*Доступно из них · 0.*(?:Сопоставленные отчёты|Подходящих рекомендаций из базы нет).*"
                ))), 5000))
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back returns to report button") { decor.hasWindowFocus() && focusedView(decor) === report }
            val firstRow = AtomicReference<View>()
            instrumentation.runOnMainSync { firstRow.set(visibleRows().first()) }
            focus(allFilter)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            instrumentation.runOnMainSync {
                assertSame("Re-selecting active filter must not recreate its rows", firstRow.get(), visibleRows().first())
            }
            val yellowFilter = waitForView(decor, "manual-filter:Жёлтые")
            repeat(5) {
                focus(yellowFilter)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                instrumentation.runOnMainSync {
                    val rows = visibleRows()
                    assertEquals("Yellow filter must retain exactly the initial yellow recommendations",
                        initialRowsByColour.get()["YELLOW"].orEmpty(), rows.map { it.tag.toString() })
                    assertTrue(yellowFilter.isSelected)
                    assertFalse(allFilter.isSelected)
                    for (row in rows) {
                        val state = row.getChildAt(row.childCount - 2) as android.widget.Switch
                        assertFalse("ADB denial must lock yellow switches", state.isEnabled || state.isClickable || state.isFocusable)
                        assertEquals(installed.getValue(row.tag.toString().substringAfterLast(':')).enabled, state.isChecked)
                    }
                }
                focus(allFilter)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                instrumentation.runOnMainSync {
                    assertEquals(installed.keys, visibleRows().map { it.tag.toString().substringAfterLast(':') }.toSet())
                }
            }
            val redFilter = waitUntil("Red filter must remain accessible") {
                findViewOnMain(decor) { it is android.widget.TextView && it.tag == "manual-filter:Красные" }
            }
            focus(redFilter)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            instrumentation.runOnMainSync {
                assertTrue(visibleRows().isNotEmpty())
                assertEquals("Red filter must retain exactly the initial red rows",
                    initialRowsByColour.get()["RED"].orEmpty(), visibleRows().map { it.tag.toString() })
                assertTrue(redFilter.isSelected)
                assertFalse(allFilter.isSelected)
                assertTrue((redFilter as android.widget.TextView).text.startsWith("✓"))
            }
            focus(allFilter)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            instrumentation.runOnMainSync { assertEquals(installed.size, visibleRows().size) }
            focus(redFilter)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            focus(allFilter)
            instrumentation.runOnMainSync {
                assertTrue(allFilter.hasFocus())
                assertTrue("Moving focus must not change the active red filter", redFilter.isSelected)
                assertFalse(allFilter.isSelected)
                assertTrue(visibleRows().all { it.tag.toString().startsWith("package-row:RED:") })
            }
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            waitUntilTrue("DOWN must skip locked switches and reach Info") {
                focusedView(decor)?.contentDescription?.startsWith("Информация о пакете") == true
            }
            instrumentation.runOnMainSync {
                val info = decor.findFocus() as android.widget.TextView
                val rect = android.graphics.Rect()
                assertTrue(info.getGlobalVisibleRect(rect))
                assertEquals(1, info.lineCount)
                assertTrue(info.layout.getLineWidth(0) <= info.width - info.totalPaddingLeft - info.totalPaddingRight + 1)
            }
            val selectedInfo = focusedView(decor)?.tag as? String
            assertTrue(selectedInfo?.startsWith("manual-info:") == true)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("Manual cleanup must show package details without leaving the launcher") {
                findViewOnMain(decor) { it.tag == "package-diagnostics-toggle" }
            }
            assertTrue("Package details must remain in the launcher", !activity.isFinishing && !activity.isDestroyed)
            val diagnostics = waitForView(decor, "package-diagnostics-toggle")
            val purpose = waitForView(decor, "package-purpose")
            val availability = waitForView(decor, "package-availability")
            val evidence = waitForView(decor, "package-evidence")
            instrumentation.runOnMainSync {
                val parent = purpose.parent as ViewGroup
                assertTrue(parent.indexOfChild(purpose) < parent.indexOfChild(availability))
                assertTrue(parent.indexOfChild(availability) < parent.indexOfChild(evidence))
                assertTrue(parent.indexOfChild(evidence) < parent.indexOfChild(diagnostics))
                assertNull(decor.findViewWithTag<View>("package-scan-codes"))
                assertNull(findView(parent) { it is android.widget.Switch })
            }
            focus(diagnostics)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Technical codes remain available by remote") {
                findViewOnMain(decor) { it.tag == "package-scan-codes" && it.isShown } != null
            }
            val releaseScan = java.util.concurrent.CountDownLatch(1)
            val launcher = activity as MainActivity
            launcher.beforeManualInventoryScan = {
                check(releaseScan.await(20, java.util.concurrent.TimeUnit.SECONDS))
            }
            try {
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, "manual-refreshing")
                waitForView(decor, "manual-package-count")
                waitUntilTrue("The previous list and Info focus must return while the scan is blocked") {
                    focusedView(decor)?.tag == selectedInfo &&
                        focusedView(decor)?.contentDescription?.toString()?.contains("Обновляем сведения") == true
                }
                val retained = waitForView(decor, "manual-packages")
                instrumentation.runOnMainSync {
                    assertTrue(decor.findViewWithTag<View>("manual-filter:Красные").isSelected)
                    assertFalse(decor.findViewWithTag<View>("manual-report").isEnabled)
                    assertNull(findView(retained) { it is android.widget.Switch && it.isEnabled })
                    val staleSwitch = findView(retained) { it is android.widget.Switch }
                    assertNotNull(staleSwitch)
                    assertTrue(staleSwitch?.contentDescription.toString().startsWith("Обновляем сведения."))
                    val staleNode = requireNotNull(staleSwitch).createAccessibilityNodeInfo()
                    try {
                        assertFalse(staleNode.isEnabled)
                        assertTrue(staleNode.contentDescription.toString().startsWith("Обновляем сведения."))
                        assertFalse(staleNode.contentDescription.toString().contains("Действие:"))
                    } finally { staleNode.recycle() }
                    assertNotNull(findView(retained) {
                        it is android.widget.TextView && it.text == "Обновляем сведения"
                    })
                    assertNull(findView(retained) {
                        it is android.widget.TextView && (it.text.startsWith("Выбрать для отключения") ||
                            it.text == "Сверить журнал" || it.text == "Восстановить прежнюю операцию")
                    })
                }
                val yellowFilter = waitForView(decor, "manual-filter:Жёлтые")
                focus(yellowFilter)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val refreshingCount = waitForView(decor, "manual-package-count") as android.widget.TextView
                instrumentation.runOnMainSync {
                    assertTrue(yellowFilter.isSelected && yellowFilter.hasFocus())
                    assertTrue(refreshingCount.text.contains("Обновляем сведения"))
                    assertFalse(refreshingCount.text.contains("Совпало с базой"))
                    assertFalse(refreshingCount.text.contains("можно отключить"))
                }
            } finally {
                launcher.beforeManualInventoryScan = null
                releaseScan.countDown()
            }
            waitUntilTrue("Fresh inventory unlocks the report without stealing filter focus") {
                findViewOnMain(decor) { it.tag == "manual-refreshing" } == null &&
                    findViewOnMain(decor) { it.tag == "manual-report" && it.isEnabled } != null &&
                    focusedView(decor)?.tag == "manual-filter:Жёлтые"
            }
            focus(redFilter.takeIf { it.isAttachedToWindow } ?: waitForView(decor, "manual-filter:Красные"))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val failureInfo = waitForView(decor, "manual-info:${activity.packageName}")
            focus(failureInfo)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntil("Package details open before injecting a failed refresh") {
                findViewOnMain(decor) {
                    it.tag == "package-diagnostics-toggle"
                }
            }
            val failScan = java.util.concurrent.CountDownLatch(1)
            launcher.beforeManualInventoryScan = {
                check(failScan.await(20, java.util.concurrent.TimeUnit.SECONDS))
                throw java.io.IOException("Контрольный отказ сканирования")
            }
            fun assertNoInventoryActions() {
                val list = waitForView(decor, "manual-packages")
                val report = waitForView(decor, "manual-report")
                instrumentation.runOnMainSync {
                    assertFalse(report.isEnabled)
                    assertNull(findView(list) {
                        (it is android.widget.Switch && it.isEnabled) ||
                            (it is android.widget.TextView && (it.text.startsWith("Выбрать для отключения") ||
                                it.text == "Сверить журнал" || it.text == "Восстановить прежнюю операцию"))
                    })
                }
            }
            try {
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, "manual-refreshing")
                waitForView(decor, "manual-info:${activity.packageName}")
                assertNoInventoryActions()
                failScan.countDown()
                waitUntil("Failed scan explains why actions are blocked") {
                    findViewOnMain(decor) {
                        it is android.widget.TextView && it.text == "Список не подтверждён · изменения заблокированы"
                    }
                }
                assertNoInventoryActions()
                assertNull(findViewOnMain(decor) { it.tag == "manual-refreshing" })
            } finally {
                launcher.beforeManualInventoryScan = null
                failScan.countDown()
            }
            val failedList = waitForView(decor, "manual-packages")
            val retryRead = java.util.concurrent.CountDownLatch(1)
            val retryRelease = java.util.concurrent.CountDownLatch(1)
            val retryCalls = java.util.concurrent.atomic.AtomicInteger()
            launcher.beforeManualInventoryScan = {
                retryCalls.incrementAndGet()
                retryRead.countDown()
                check(retryRelease.await(20, java.util.concurrent.TimeUnit.SECONDS))
            }
            try {
                focus(waitForView(decor, "manual-inventory-retry"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(retryRead.await(5, java.util.concurrent.TimeUnit.SECONDS))
                val retryList = waitForView(decor, "manual-packages")
                assertNotSame(failedList, retryList)
                assertNoInventoryActions()
                val retryFilter = waitForView(decor, "manual-filter:Красные")
                instrumentation.runOnMainSync { assertTrue(retryFilter.isSelected) }
                retryRelease.countDown()
                waitUntilTrue("Retry must show fresh inventory and retain the selected filter") {
                    findViewOnMain(decor) { it.tag == "manual-report" && it.isEnabled } != null &&
                    findViewOnMain(decor) { it.tag == "manual-inventory-retry" } == null &&
                    focusedView(decor)?.tag == "manual-filter:Красные"
                }
                assertEquals(1, retryCalls.get())
            } finally {
                retryRelease.countDown()
                launcher.beforeManualInventoryScan = null
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back from Manual cleanup must restore its exact Settings tile") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_DISABLED }?.hasFocus() == true
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Leaving the new scan must keep the Settings tile focused") {
                findViewOnMain(decor) { it.tag == SettingsNavigationSpec.RETURN_TV_DISABLED }?.hasFocus() == true
            }
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val reopened = waitForView(decor, "manual-packages") as ViewGroup
            waitForView(decor, "manual-package-count")
            // Successful direct retry retains both its authoritative cache and
            // the selected red filter across reopening. Select All before
            // asserting the full installed-package set, and wait for fresh data.
            focus(waitForView(decor, "manual-filter:Все"))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("All filter and current inventory must be ready") {
                findViewOnMain(decor) { it.tag == "manual-filter:Все" && it.isSelected } != null &&
                    findViewOnMain(decor) { it.tag == "manual-refreshing" } == null &&
                    findViewOnMain(decor) { it.tag == "manual-report" && it.isEnabled } != null
            }
            instrumentation.runOnMainSync {
                assertFalse(inventory.isAttachedToWindow)
                // The inventory can contain untagged section/divider views between colour groups.
                val ids = (0 until reopened.childCount).mapNotNull { reopened.getChildAt(it).tag?.toString() }
                    .filter { it.startsWith("package-row:") }.map { it.substringAfterLast(':') }
                assertEquals("Reopened inventory must contain each installed package once", installed.size, ids.size)
                assertEquals(installed.keys, ids.toSet())
            }

            val repeatedRedFilter = waitForView(decor, "manual-filter:Красные")
            focus(repeatedRedFilter)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Settings retains the manual inventory destination") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_DISABLED
            }
            val repeatScan = java.util.concurrent.CountDownLatch(1)
            launcher.beforeManualInventoryScan = {
                check(repeatScan.await(20, java.util.concurrent.TimeUnit.SECONDS))
                throw java.io.IOException("Повторный скан недоступен")
            }
            try {
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitForView(decor, "manual-refreshing")
                waitForView(decor, "package-row:RED:${activity.packageName}")
                val selected = waitForView(decor, "manual-filter:Красные")
                instrumentation.runOnMainSync { assertTrue(selected.isSelected) }
                assertNoInventoryActions()
                repeatScan.countDown()
                waitUntil("A failed repeat scan keeps the inventory locked") {
                    findViewOnMain(decor) {
                        it is android.widget.TextView && it.text == "Список не подтверждён · изменения заблокированы"
                    }
                }
                assertNoInventoryActions()
            } finally {
                launcher.beforeManualInventoryScan = null
                repeatScan.countDown()
            }
            press(KeyEvent.KEYCODE_BACK)
            waitUntilTrue("Back restores the destination after a repeat scan failure") {
                focusedView(decor)?.tag == SettingsNavigationSpec.RETURN_TV_DISABLED
            }
        }
    }

    @Test
    fun appearanceExportUsesRemoteConsentAndOnlySelectedDocument() {
        withMainActivity(themeMode = 0, lightWallpaperMembers = setOf(0, 2)) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val chosen = android.net.Uri.parse("content://rftv-test/backup")
            val launches = mutableListOf<Intent>()
            val writes = java.util.concurrent.atomic.AtomicInteger()
            val payload = AtomicReference<ByteArray>()
            try {
                waitForDockFavorite(decor)
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_ENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Launcher settings tile") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val export = waitForView(decor, "appearance-export")
                instrumentation.runOnMainSync {
                    launcher.appearanceExportPickerOverrideForTest = { intent -> launches.add(intent) }
                    launcher.appearanceExportWriterOverrideForTest = { uri, bytes ->
                        assertEquals(chosen, uri)
                        payload.set(bytes)
                        writes.incrementAndGet()
                    }
                    // An unsolicited result must not write even to a valid content URI.
                    launcher.handleAppearanceExportResult(Activity.RESULT_OK, Intent().setData(chosen))
                }
                focus(export)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                instrumentation.runOnMainSync {
                    assertEquals(1, launches.size)
                    assertEquals(Intent.ACTION_CREATE_DOCUMENT, launches.single().action)
                    assertTrue(launches.single().hasCategory(Intent.CATEGORY_OPENABLE))
                    assertTrue(launches.single().flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
                    launcher.handleAppearanceExportResult(Activity.RESULT_CANCELED, null)
                    launcher.handleAppearanceExportResult(Activity.RESULT_OK, Intent().setData(chosen))
                }
                assertEquals(0, writes.get())
                waitUntilTrue("Cancel restores export focus") { focusedView(decor)?.tag == "appearance-export" }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                instrumentation.runOnMainSync {
                    launcher.handleAppearanceExportResult(Activity.RESULT_OK, Intent().setData(android.net.Uri.parse("file:///invalid")))
                }
                assertEquals(0, writes.get())
                waitUntilTrue("Invalid result restores export focus") { focusedView(decor)?.tag == "appearance-export" }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                instrumentation.runOnMainSync {
                    launcher.handleAppearanceExportResult(Activity.RESULT_OK, Intent().setData(chosen))
                    launcher.handleAppearanceExportResult(Activity.RESULT_OK, Intent().setData(chosen))
                }
                waitUntilTrue("Exactly one chosen document written") { writes.get() == 1 }
                val decoded = AppearanceBackupCodec.decode(payload.get())
                assertEquals(0, decoded.themeMode)
                assertEquals(setOf(0, 2), decoded.lightCarousel)
                assertEquals(prefs.getInt("wallpaper_interval", 5), decoded.carouselIntervalMinutes)
                assertEquals(prefs.getInt("launcher_scale_percent", 100), decoded.scalePercent)
                assertEquals(prefs.getString("favorite_packages_order", "").orEmpty().split("|").filter { it.isNotBlank() }, decoded.dockPackages)
                assertNull(prefs.getString("local_wallpaper_revision", null))
                waitUntilTrue("Save returns to export focus") { focusedView(decor)?.tag == "appearance-export" }
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, ALL_APPS_TAG)
            } finally {
                instrumentation.runOnMainSync {
                    launcher.appearanceExportPickerOverrideForTest = null
                    launcher.appearanceExportWriterOverrideForTest = null
                }
            }
        }
    }

    @Test
    fun appearanceImportRequiresFreshConsentAndPreservesNonAppearanceState() {
        withMainActivity(themeMode = 0, launcherScale = 100, lightWallpaperMembers = setOf(0, 2)) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val chosen = android.net.Uri.parse("content://rftv-test/import")
            val missing = "com.rftv.fixture.uninstalled"
            val backup = AppearanceBackupCodec.encode(AppearanceBackupCodec.Appearance(1, 75, 4, 3,
                setOf(4, 6), setOf(1, 3), 10, listOf(missing), false, 0))
            val data = Intent().setData(chosen)
            val opens = java.util.concurrent.atomic.AtomicInteger()
            val payload = AtomicReference(backup)
            val priorSourceReader = launcher.inputSourceReader
            try {
                waitForDockFavorite(decor)
                val favoriteBefore = prefs.getString("favorite_packages_order", "")
                val hiddenBefore = prefs.getStringSet("hidden_packages", emptySet())?.toSet()
                val saverBefore = prefs.getInt("screensaver_timeout_minutes", 15)
                val inputBefore = prefs.getBoolean("dock_input_shortcut_enabled", true)
                val inputPositionBefore = prefs.getInt("dock_input_shortcut_position", Int.MAX_VALUE)
                instrumentation.runOnMainSync {
                    launcher.inputSourceReader = { emptyList() }
                    launcher.appearanceImportPickerOverrideForTest = { intent ->
                        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
                        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
                    }
                    launcher.appearanceImportReaderOverrideForTest = { uri ->
                        assertEquals(chosen, uri)
                        opens.incrementAndGet()
                        payload.get().inputStream()
                    }
                    launcher.handleAppearanceImportResult(Activity.RESULT_OK, data)
                }
                assertEquals(0, opens.get())
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_ENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Launcher settings tile") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                fun assertUnchanged() {
                    assertEquals(0, prefs.getInt("theme_mode", 2))
                    assertEquals(100, prefs.getInt("launcher_scale_percent", 100))
                    assertEquals(setOf("0", "2"), prefs.getStringSet("wallpaper_light_carousel_items", null))
                    assertEquals(favoriteBefore, prefs.getString("favorite_packages_order", ""))
                }
                fun startResult(code: Int, result: Intent?) {
                    focus(waitForView(decor, "appearance-import"))
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    instrumentation.runOnMainSync { launcher.handleAppearanceImportResult(code, result) }
                }
                fun dialogFocused(which: Int): Boolean {
                    val result = java.util.concurrent.atomic.AtomicBoolean()
                    instrumentation.runOnMainSync {
                        val dialog = launcher.appearanceImportDialogForTest
                        result.set(dialog?.isShowing == true && dialog.getButton(which)?.hasFocus() == true)
                    }
                    return result.get()
                }
                fun waitPreview() = waitUntilTrue("Appearance import preview defaults to Cancel") {
                    dialogFocused(android.app.AlertDialog.BUTTON_NEGATIVE)
                }
                startResult(Activity.RESULT_CANCELED, null)
                assertEquals(0, opens.get())
                assertUnchanged()
                startResult(Activity.RESULT_OK, data)
                waitPreview()
                assertUnchanged()
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Cancel returns to restore control") { focusedView(decor)?.tag == "appearance-import" }
                assertUnchanged()
                startResult(Activity.RESULT_OK, data)
                waitPreview()
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back returns to restore control") { focusedView(decor)?.tag == "appearance-import" }
                assertUnchanged()

                payload.set(byteArrayOf(1, 2, 3))
                startResult(Activity.RESULT_OK, data)
                waitUntilTrue("Damaged document has been read") { opens.get() == 3 }
                instrumentation.waitForIdleSync()
                assertUnchanged()
                payload.set(backup)
                // Wait for the failed worker to release the request guard before retrying.
                waitUntilTrue("Invalid file restores focus and releases request") {
                    val idle = java.util.concurrent.atomic.AtomicBoolean()
                    instrumentation.runOnMainSync { idle.set(launcher.appearanceImportIdleForTest) }
                    idle.get() && focusedView(decor)?.tag == "appearance-import"
                }
                // Retry from the real button after the invalid-file completion.
                startResult(Activity.RESULT_OK, data)
                waitPreview()
                press(KeyEvent.KEYCODE_DPAD_RIGHT)
                waitUntilTrue("Restore receives fresh explicit selection") {
                    dialogFocused(android.app.AlertDialog.BUTTON_POSITIVE)
                }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Imported appearance applied") { prefs.getInt("theme_mode", 2) == 1 }
                assertEquals(75, prefs.getInt("launcher_scale_percent", 100))
                assertEquals(setOf("4", "6"), prefs.getStringSet("wallpaper_light_carousel_items", null))
                assertEquals(setOf("1", "3"), prefs.getStringSet("wallpaper_dark_carousel_items", null))
                assertEquals(10, prefs.getInt("wallpaper_interval", 5))
                assertEquals("", prefs.getString("favorite_packages_order", ""))
                assertEquals(hiddenBefore, prefs.getStringSet("hidden_packages", emptySet()))
                assertEquals(saverBefore, prefs.getInt("screensaver_timeout_minutes", 15))
                assertEquals(inputBefore, prefs.getBoolean("dock_input_shortcut_enabled", true))
                assertEquals(inputPositionBefore, prefs.getInt("dock_input_shortcut_position", Int.MAX_VALUE))
                assertNull(prefs.getString("local_wallpaper_revision", null))
                waitUntilTrue("Restore returns to exact control after scale update") { focusedView(decor)?.tag == "appearance-import" }
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, ALL_APPS_TAG)
            } finally {
                instrumentation.runOnMainSync {
                    launcher.inputSourceReader = priorSourceReader
                    launcher.appearanceImportPickerOverrideForTest = null
                    launcher.appearanceImportReaderOverrideForTest = null
                }
            }
        }
    }

    @Test
    fun customWallpaperImportAndReturnPreserveCarouselAndHomeReuse() {
        withMainActivity(themeMode = 0, lightWallpaperMembers = setOf(0, 2)) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val preferences = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val directory = java.io.File(activity.cacheDir, "local-wallpaper-test-" + java.util.UUID.randomUUID())
            val light = preferences.getStringSet("wallpaper_light_carousel_items", null)?.toSet()
            val dark = preferences.getStringSet("wallpaper_dark_carousel_items", null)?.toSet()
            val interval = preferences.getInt("wallpaper_interval", 5)
            val bytes = java.io.ByteArrayOutputStream().use { output ->
                val bitmap = android.graphics.Bitmap.createBitmap(320, 180, android.graphics.Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(android.graphics.Color.MAGENTA)
                    assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, output))
                    output.toByteArray()
                } finally { bitmap.recycle() }
            }
            try {
                instrumentation.runOnMainSync {
                    launcher.localWallpaperStoreOverrideForTest = LocalWallpaperStore(directory)
                }
                waitForDockFavorite(decor)
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_ENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Launcher settings tile") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val choose = waitForView(decor, "local-wallpaper-import")
                val launches = mutableListOf<String?>()
                instrumentation.runOnMainSync {
                    launcher.localWallpaperPickerOverrideForTest = { intent ->
                        launches.add(intent.action)
                        throw android.content.ActivityNotFoundException()
                    }
                }
                focus(choose)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertEquals(listOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT), launches)
                assertNull(preferences.getString("local_wallpaper_revision", null))
                instrumentation.runOnMainSync {
                    launcher.localWallpaperPickerOverrideForTest = { intent ->
                        assertEquals("image/*", intent.type)
                        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
                        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
                    }
                }
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                instrumentation.runOnMainSync {
                    launcher.handleLocalWallpaperResult(Activity.RESULT_CANCELED, null)
                    launcher.localWallpaperPickerOverrideForTest = null
                    launcher.importLocalWallpaper { bytes.inputStream() }
                }
                waitForView(decor, "local-wallpaper-reset")
                waitUntilTrue("Import status is visible without leaving Appearance") {
                    (waitForView(decor, "local-wallpaper-status") as TextView).text.contains("Карусель приостановлена")
                }
                val revision = preferences.getString("local_wallpaper_revision", null)
                assertNotNull(revision)
                instrumentation.runOnMainSync { launcher.importLocalWallpaper { byteArrayOf(1, 2, 3).inputStream() } }
                waitUntilTrue("Invalid image leaves previous selection active") {
                    findViewOnMain(decor) { it.tag == "local-wallpaper-import" && it.isEnabled } != null
                }
                assertEquals(revision, preferences.getString("local_wallpaper_revision", null))
                press(KeyEvent.KEYCODE_BACK)
                waitForView(decor, ALL_APPS_TAG)
                val original = waitUntil("Locally imported image appears on Home") {
                    findViewOnMain(decor) { view ->
                        view is android.widget.ImageView && view.contentDescription == "Собственные обои" &&
                            launcher.homeWallpaperFullSelectionKey == "local:$revision"
                    }
                } as android.widget.ImageView
                val bitmap = AtomicReference<android.graphics.Bitmap>()
                instrumentation.runOnMainSync { bitmap.set((original.drawable as android.graphics.drawable.BitmapDrawable).bitmap) }
                focus(waitForView(decor, ALL_APPS_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Catalog opens") { focusedView(decor)?.parent is android.widget.GridLayout }
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Catalog return reuses complete local wallpaper") {
                    findViewOnMain(decor) {
                        it is android.widget.ImageView &&
                            (it.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap === bitmap.get()
                    } != null
                }
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_ENTER)
                val secondOverlay = waitForView(decor, CONTROL_CENTER_TAG)
                focus(waitUntil("Launcher settings tile after local import") {
                    findViewOnMain(secondOverlay) { it.contentDescription == "Настройки лаунчера" }
                })
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                focus(waitForView(decor, "local-wallpaper-reset"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Return to bundled restores normal mode") {
                    preferences.getString("local_wallpaper_revision", null) == null
                }
                assertEquals(light, preferences.getStringSet("wallpaper_light_carousel_items", null))
                assertEquals(dark, preferences.getStringSet("wallpaper_dark_carousel_items", null))
                assertEquals(interval, preferences.getInt("wallpaper_interval", 5))
                press(KeyEvent.KEYCODE_BACK)
                waitUntil("Bundled wallpaper restored") {
                    findViewOnMain(decor) { it is android.widget.ImageView &&
                        it.contentDescription?.contains(" — ") == true && launcher.homeWallpaperFullSelectionKey != null }
                }
            } finally {
                instrumentation.runOnMainSync {
                    launcher.localWallpaperStoreOverrideForTest = null
                    launcher.localWallpaperPickerOverrideForTest = null
                }
                directory.deleteRecursively()
            }
        }
    }

    @Test
    fun customWallpaperColdStartAndMissingFileFallbackAtExtremeScales() {
        val context = instrumentation.targetContext
        val directory = java.io.File(context.cacheDir, "local-wallpaper-cold-" + java.util.UUID.randomUUID())
        val store = LocalWallpaperStore(directory)
        val bytes = java.io.ByteArrayOutputStream().use { output ->
            val bitmap = android.graphics.Bitmap.createBitmap(320, 180, android.graphics.Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(android.graphics.Color.MAGENTA)
                assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, output))
                output.toByteArray()
            } finally { bitmap.recycle() }
        }
        val revision = requireNotNull(store.importImage { bytes.inputStream() })
        LocalWallpaperSelection.storeOverrideForTest = store
        try {
            for (scale in listOf(50, 125)) {
                withMainActivity(themeMode = 0, launcherScale = scale, lightWallpaperMembers = setOf(0, 3),
                    localWallpaperRevisionSeed = revision) { activity ->
                    val launcher = activity as MainActivity
                    val decor = activity.window.decorView
                    val view = waitUntil("Cold start restores local image at $scale%") {
                        findViewOnMain(decor) { it is android.widget.ImageView &&
                            it.contentDescription == "Собственные обои" &&
                            launcher.homeWallpaperFullSelectionKey == "local:$revision" &&
                            it.width > 0 && it.height > 0 }
                    } as android.widget.ImageView
                    instrumentation.runOnMainSync {
                        val bitmap = (view.drawable as android.graphics.drawable.BitmapDrawable).bitmap
                        val color = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                        assertTrue(android.graphics.Color.red(color) > 200 && android.graphics.Color.blue(color) > 200)
                    }
                    val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
                    assertEquals(revision, LocalWallpaperSelection.revision(prefs))
                    assertEquals(setOf("0", "3"), prefs.getStringSet("wallpaper_light_carousel_items", null))
                }
            }

            val saved = java.io.File(directory, "custom-wallpaper.jpg")
            assertTrue(saved.delete())
            for (corrupt in listOf(false, true)) {
                if (corrupt) saved.writeBytes(byteArrayOf(1, 2, 3))
                withMainActivity(themeMode = 0, launcherScale = if (corrupt) 125 else 50,
                    localWallpaperRevisionSeed = revision, lightWallpaperMembers = setOf(0, 3)) { activity ->
                    val launcher = activity as MainActivity
                    val decor = activity.window.decorView
                    waitUntil("Missing/corrupt local photo falls back to bundled offline image") {
                        findViewOnMain(decor) { it is android.widget.ImageView &&
                            it.contentDescription?.contains(" — ") == true &&
                            launcher.homeWallpaperFullSelectionKey?.startsWith("local:") == false }
                    }
                    val prefs = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
                    assertNull(LocalWallpaperSelection.revision(prefs))
                    assertEquals(setOf("0", "3"), prefs.getStringSet("wallpaper_light_carousel_items", null))
                }
            }
        } finally {
            LocalWallpaperSelection.storeOverrideForTest = null
            directory.deleteRecursively()
        }
    }

    @Test
    fun customControlsExposeButtonChoiceAndMembershipSemanticsToAccessibility() {
        for (scale in listOf(50, 125)) {
            withMainActivity(themeMode = 0, launcherScale = scale, lightWallpaperMembers = setOf(0, 3)) { activity ->
                val decor = activity.window.decorView
                val trigger = waitForView(decor, CONTROL_CENTER_TRIGGER_TAG)
                fun assertNode(view: View, role: String, checked: Boolean? = null, selected: Boolean? = null) {
                    instrumentation.runOnMainSync {
                        val node = view.createAccessibilityNodeInfo()
                        try {
                            assertEquals(role, node.className.toString())
                            assertTrue("At $scale%: ${view.tag ?: view.contentDescription}, enabled=${node.isEnabled}, clickable=${node.isClickable}, attached=${view.isAttachedToWindow}", node.isEnabled && node.isClickable)
                            if (checked != null) {
                                assertTrue(node.isCheckable)
                                assertEquals(checked, node.isChecked)
                            }
                            if (selected != null) assertEquals(selected, node.isSelected)
                            assertFalse(node.contentDescription.isNullOrBlank() && node.text.isNullOrBlank())
                        } finally { node.recycle() }
                    }
                }
                assertNode(trigger, android.widget.Button::class.java.name)
                assertNode(waitForView(decor, ALL_APPS_TAG), android.widget.Button::class.java.name)
                focus(trigger)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                val settings = waitUntil("Launcher settings tile") {
                    findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
                }
                assertNode(settings, android.widget.Button::class.java.name)
                focus(settings)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertNode(waitForView(decor, "settings-nav-APPEARANCE"), android.widget.Button::class.java.name, selected = true)
                assertNode(waitForView(decor, "theme-mode-0"), android.widget.RadioButton::class.java.name, checked = true)
                assertNode(waitForView(decor, "theme-mode-1"), android.widget.RadioButton::class.java.name, checked = false)
                assertNode(waitForView(decor, "launcher-scale-$scale"), android.widget.RadioButton::class.java.name, checked = true)
                val member = waitForView(decor, "wallpaper-select-light-0")
                assertNode(member, android.widget.CheckBox::class.java.name, checked = true)
                focus(member)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("Membership change remains on the same focus target") {
                    focusedView(decor) === member && member.contentDescription.toString().contains("не в карусели")
                }
                assertNode(member, android.widget.CheckBox::class.java.name, checked = false)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertNode(member, android.widget.CheckBox::class.java.name, checked = true)
            }
        }
    }

    @Test
    fun wallpaperCarouselMembershipIsIndependentOfActivePhotoAndOtherTheme() {
        withMainActivity(themeMode = 0) { activity ->
            val decor = activity.window.decorView
            waitForDockFavorite(decor)
            val preferences = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val currentLight = preferences.getInt("wallpaper_light", 0)
            val currentDark = preferences.getInt("wallpaper_dark", 0)
            val originalLight = WallpaperCarouselPolicy.initialEnabledIndices(
                preferences.getStringSet("wallpaper_light_carousel_items", null),
                preferences.getBoolean("wallpaper_light_carousel", false), currentLight, 10)
            val originalDark = preferences.getStringSet("wallpaper_dark_carousel_items", null)?.toSet()
            val index = if (originalLight.size > 1) originalLight.first()
                else (0 until 10).first { it !in originalLight }
            val expected = WallpaperCarouselPolicy.toggleEnabled(originalLight, index, 10)
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_ENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            val settings = waitUntil("Launcher settings tile") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            }
            focus(settings)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val tile = waitForView(decor, "wallpaper-select-light-$index")
            focus(tile)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("OK must change carousel membership, not the active wallpaper") {
                preferences.getStringSet("wallpaper_light_carousel_items", null) ==
                    expected.map(Int::toString).toSet()
            }
            assertEquals(currentLight, preferences.getInt("wallpaper_light", 0))
            assertEquals(currentDark, preferences.getInt("wallpaper_dark", 0))
            assertEquals(originalDark, preferences.getStringSet("wallpaper_dark_carousel_items", null))
            assertSame("The focused thumbnail must not be rebuilt", tile, focusedView(decor))
            assertEquals(expected.size > 1, preferences.getBoolean("wallpaper_light_carousel", false))
            assertTrue((waitForView(decor, "wallpaper-carousel-light") as android.widget.TextView)
                .text.toString().contains("${expected.size} из 10"))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Second OK must restore membership without changing current photo") {
                preferences.getStringSet("wallpaper_light_carousel_items", null) ==
                    originalLight.map(Int::toString).toSet()
            }
            assertEquals(currentLight, preferences.getInt("wallpaper_light", 0))
        }
    }

    @Test
    fun lastWallpaperActionUpdatesWhenAnotherPhotoIsAddedOrRemoved() {
        withMainActivity(themeMode = 0, lightWallpaperMembers = setOf(0)) { activity ->
            val decor = activity.window.decorView
            val preferences = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            val active = preferences.getInt("wallpaper_light", 0)
            val dark = preferences.getStringSet("wallpaper_dark_carousel_items", null)?.toSet()
            waitForDockFavorite(decor)
            focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
            press(KeyEvent.KEYCODE_ENTER)
            val overlay = waitForView(decor, CONTROL_CENTER_TAG)
            focus(waitUntil("Launcher settings tile") {
                findViewOnMain(overlay) { it.contentDescription == "Настройки лаунчера" }
            })
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            val first = waitForView(decor, "wallpaper-select-light-0")
            val second = waitForView(decor, "wallpaper-select-light-1")
            val hint = waitForView(decor, "wallpaper-carousel-light") as android.widget.TextView
            assertTrue(first.contentDescription.toString().contains("Необходимо оставить хотя бы один фон"))
            assertTrue(hint.text.toString().contains("автоматическая смена выключена"))
            focus(first)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(setOf("0"), preferences.getStringSet("wallpaper_light_carousel_items", null))
            focus(second)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("Both wallpapers can now be excluded") {
                first.contentDescription.toString().contains("OK — исключить") &&
                    second.contentDescription.toString().contains("OK — исключить")
            }
            assertSame(second, focusedView(decor))
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            waitUntilTrue("The other tile is again the only remaining wallpaper") {
                first.contentDescription.toString().contains("Необходимо оставить хотя бы один фон") &&
                    second.contentDescription.toString().contains("OK — добавить")
            }
            assertSame(first, waitForView(decor, "wallpaper-select-light-0"))
            assertSame(second, focusedView(decor))
            assertEquals(active, preferences.getInt("wallpaper_light", 0))
            assertEquals(dark, preferences.getStringSet("wallpaper_dark_carousel_items", null))
        }
    }

    @Test
    fun slowInputDiscoveryCanBeCancelledAndOnlyPhysicalSourcesAreShown() {
        withMainActivity(minimumFavorites = 1) { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val device = UiDevice.getInstance(instrumentation)
            val started = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val completed = java.util.concurrent.CountDownLatch(1)
            fun source(id: String, title: String, subtitle: String, type: Int, connected: Boolean) =
                TvInputSourceCandidate(id, title, subtitle, "content://android.media.tv/passthrough/$id",
                    "vnd.android.cursor.item/channel", "tv.inputs", connected, type, true, null)
            val candidates = listOf(
                source("hdmi1", "HDMI 1", "подключён", android.media.tv.TvInputInfo.TYPE_HDMI, true),
                source("hdmi2", "HDMI 2", "в ожидании", android.media.tv.TvInputInfo.TYPE_HDMI, false),
                source("hdmi3", "HDMI 3", "не подключён", android.media.tv.TvInputInfo.TYPE_HDMI, false),
                source("av", "AV", "состояние неизвестно", android.media.tv.TvInputInfo.TYPE_COMPOSITE, false),
                source("stream", "Приложение", "подключён", android.media.tv.TvInputInfo.TYPE_OTHER, true)
            )
            val original = launcher.inputSourceReader
            val shownDialog = AtomicReference<android.app.AlertDialog>()
            launcher.inputSourceDialogShownForTest = { shownDialog.set(it) }
            launcher.inputSourceReader = {
                started.countDown()
                try {
                    check(release.await(15, java.util.concurrent.TimeUnit.SECONDS))
                    candidates
                } finally {
                    completed.countDown()
                }
            }
            try {
                waitForDockFavorite(decor)
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                val input = waitForView(overlay, "control-center-input")
                focus(input)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertTrue(device.wait(Until.hasObject(By.text("Получаем источники сигнала…")), WAIT_TIMEOUT_MS))
                press(KeyEvent.KEYCODE_BACK)
                release.countDown()
                assertTrue(completed.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertTrue(device.wait(Until.gone(By.text("Получаем источники сигнала…")), WAIT_TIMEOUT_MS))
                // The controlled reader has returned; allow its posted result to run.
                SystemClock.sleep(250)
                instrumentation.waitForIdleSync()
                assertFalse(device.hasObject(By.text("HDMI 1")))
                assertSame(overlay, waitForView(decor, CONTROL_CENTER_TAG))

                launcher.inputSourceReader = {
                    TvInputSourcePolicy.readIndependently(candidates + source("broken", "HDMI 4",
                        "состояние неизвестно", android.media.tv.TvInputInfo.TYPE_HDMI, false), {}) { candidate ->
                        if (candidate.inputId == "broken") throw SecurityException("Unavailable OEM input")
                        candidate
                    }
                }
                focus(input)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(device.wait(Until.hasObject(By.text("HDMI 1")), WAIT_TIMEOUT_MS))
                assertTrue(device.hasObject(By.text("AV")))
                assertTrue(device.hasObject(By.text("HDMI 2")))
                assertTrue(device.hasObject(By.text("HDMI 3")))
                assertFalse(device.hasObject(By.text("Приложение")))
                assertFalse(device.hasObject(By.text(Pattern.compile(".* · (подключён|в ожидании|не подключён|состояние неизвестно)"))))
                instrumentation.runOnMainSync {
                    val list = requireNotNull(shownDialog.get()).listView
                    val expected = mapOf("HDMI 1" to 0xFF22C55E.toInt(),
                        "HDMI 2" to 0xFF9CA3AF.toInt(), "HDMI 3" to 0xFF9CA3AF.toInt(), "AV" to 0xFF9CA3AF.toInt())
                    assertEquals(4, list.childCount)
                    for (i in 0 until list.childCount) {
                        val row = list.getChildAt(i)
                        val label = (row as? TextView) ?: row.findViewById<TextView>(android.R.id.text1)
                        val dot = label.compoundDrawablesRelative[2] as android.graphics.drawable.GradientDrawable
                        assertEquals(expected[label.text.toString()], dot.color?.defaultColor)
                        assertTrue(dot.bounds.width() > 0 && dot.bounds.width() < label.height)
                    }
                }
                press(KeyEvent.KEYCODE_BACK)
                assertSame(overlay, waitForView(decor, CONTROL_CENTER_TAG))
                launcher.inputSourceReader = { emptyList() }
                focus(input)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(device.wait(Until.hasObject(By.text("Штатные источники телевизора")), WAIT_TIMEOUT_MS))
                assertTrue(device.hasObject(By.text(Pattern.compile(".*INPUT / SOURCE / TV.*", Pattern.DOTALL))))
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Native input help closes to control center") { launcher.hasWindowFocus() }
                assertSame(overlay, waitForView(decor, CONTROL_CENTER_TAG))
                val tuner = TvInputSourceCandidate("tuner1", "ТВ", "подключён",
                    "content://android.media.tv/channel?input=1", "vnd.android.cursor.dir/channel",
                    "tv.inputs", true, android.media.tv.TvInputInfo.TYPE_TUNER, false, null, true)
                launcher.inputSourceReader = { listOf(tuner, tuner.copy(inputId = "tuner2",
                    uri = "content://android.media.tv/channel?input=2"), candidates.first(),
                    source("mislabelled-av", "ТВ", "не подключён", android.media.tv.TvInputInfo.TYPE_COMPOSITE, false),
                    source("mislabelled-hdmi", "ТВ", "не подключён", android.media.tv.TvInputInfo.TYPE_HDMI, false)) }
                focus(input)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(device.wait(Until.hasObject(By.text("ТВ")), WAIT_TIMEOUT_MS))
                assertEquals("Two tuner services must yield one visible TV row", 1,
                    device.findObjects(By.text("ТВ")).size)
                assertTrue(device.hasObject(By.text("HDMI 1")))
                assertTrue("Physical AV mislabelled as TV must remain AV", device.hasObject(By.text("AV")))
                assertTrue("Physical HDMI mislabelled as TV must remain HDMI", device.hasObject(By.text("HDMI")))
                device.findObject(By.text("ТВ")).click()
                assertTrue(device.wait(Until.hasObject(By.text("Телевидение")), WAIT_TIMEOUT_MS))
                assertTrue(device.hasObject(By.text("ТВ — вариант 1")))
                assertTrue(device.hasObject(By.text("ТВ — вариант 2")))
                press(KeyEvent.KEYCODE_BACK)
                assertTrue(device.wait(Until.hasObject(By.text("ТВ")), WAIT_TIMEOUT_MS))
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Grouped TV choices return to control center") { launcher.hasWindowFocus() }
                assertSame(overlay, waitForView(decor, CONTROL_CENTER_TAG))
            } finally {
                release.countDown()
                launcher.inputSourceReader = original
                launcher.inputSourceDialogShownForTest = null
            }
        }
    }

    @Test
    fun blockedInputServiceCannotDelayRamDisplayAfterBack() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val decor = activity.window.decorView
            val device = UiDevice.getInstance(instrumentation)
            waitForDockFavorite(decor)
            val entered = java.util.concurrent.CountDownLatch(1)
            val release = java.util.concurrent.CountDownLatch(1)
            val finished = java.util.concurrent.CountDownLatch(1)
            launcher.inputSourceReader = {
                entered.countDown()
                try {
                    // Simulate an OEM Binder call that does not honor interruption.
                    val deadline = SystemClock.elapsedRealtime() + 20000L
                    while (release.count > 0L && SystemClock.elapsedRealtime() < deadline) {
                        try { release.await(200, java.util.concurrent.TimeUnit.MILLISECONDS) }
                        catch (_: InterruptedException) { }
                    }
                    listOf(TvInputSourceCandidate("hdmi1", "HDMI 1", "подключён",
                        "content://android.media.tv/passthrough/hdmi1", "vnd.android.cursor.item/channel",
                        "tv.inputs", true, android.media.tv.TvInputInfo.TYPE_HDMI, true, null))
                } finally { finished.countDown() }
            }
            launcher.ramMemoryReader = { RamCleanupPolicy.Memory(1000L, 300L) }
            try {
                focus(waitForView(decor, "rftv-dock-input"))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                assertTrue(device.wait(Until.hasObject(By.text("Получаем источники сигнала…")), WAIT_TIMEOUT_MS))
                press(KeyEvent.KEYCODE_BACK)
                assertTrue(device.wait(Until.gone(By.text("Получаем источники сигнала…")), WAIT_TIMEOUT_MS))
                focus(waitForView(decor, CONTROL_CENTER_TRIGGER_TAG))
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                val overlay = waitForView(decor, CONTROL_CENTER_TAG)
                val ram = waitForView(overlay, "control-center-ram")
                waitUntilTrue("RAM must be available even while OEM input lookup is still blocked") {
                    ram.contentDescription.toString().contains("RAM · 70%")
                }
                assertEquals("Input service remains blocked during the independent read", 1L, finished.count)
                release.countDown()
                assertTrue(finished.await(5, java.util.concurrent.TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                assertFalse(device.hasObject(By.text("HDMI 1")))
                assertSame(overlay, waitForView(decor, CONTROL_CENTER_TAG))
            } finally { release.countDown() }
        }
    }

    @Test
    fun dockActionsDialogDismissesWithBackAndRestoresTheFocusedTile() {
        withMainActivity { activity ->
            val decor = activity.window.decorView
            val (allApps, dockTile) = waitForDockFavorite(decor)
            assertTrue("The selected Dock favorite must be a direct sibling of All apps", dockTile.parent === allApps.parent)

            val expectedPackage = dockTile.tag as String
            val pm = activity.packageManager
            val launchIntent = pm.getLeanbackLaunchIntentForPackage(expectedPackage)
                ?: pm.getLaunchIntentForPackage(expectedPackage)
                ?: throw AssertionError("Dock favorite has no launch intent")
            val component = launchIntent.component ?: launchIntent.resolveActivity(pm)
                ?: throw AssertionError("Dock favorite has no launch component")
            val launchMonitor = instrumentation.addMonitor(
                component.className, android.app.Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true
            )
            try {
                focus(dockTile)
                pressLong(KeyEvent.KEYCODE_DPAD_CENTER)
                val launcher = activity as MainActivity
                waitUntilTrue("A real long-press on the focused Dock tile must open its actions dialog") {
                    findViewOnMain(decor) { it.tag == "rftv-dock-actions-modal" && it.isShown } != null
                }

                fun dialogAction(): String? {
                    val result = AtomicReference<String?>()
                    instrumentation.runOnMainSync {
                        val modal = launcher.activeDockActionsOverlay
                        val focused = decor.findFocus()
                        if (modal?.isShown == true && activity.hasWindowFocus() && focused != null &&
                            isDescendantOf(focused, modal)) {
                            result.set((focused as? android.widget.TextView)?.text?.toString())
                        }
                    }
                    return result.get()
                }
                fun restoredDock(): Boolean {
                    val result = AtomicReference(false)
                    instrumentation.runOnMainSync {
                        val current = decor.findFocus()
                        result.set(launcher.activeDockActionsOverlay == null && activity.hasWindowFocus() &&
                            current != null && current.tag == expectedPackage && current.isAttachedToWindow && current.isShown && current.isFocusable)
                    }
                    return result.get()
                }
                try {
                    waitUntilTrue("The dialog must initially focus Move") { dialogAction() == "Переместить" }
                } catch (failure: AssertionError) {
                    val state = AtomicReference<String>()
                    instrumentation.runOnMainSync {
                        val modal = launcher.activeDockActionsOverlay
                        state.set(
                            "activityWindowFocus=${activity.hasWindowFocus()}, " +
                                "activityFocus=${describeView(decor.findFocus())}, " +
                                "modalShowing=${modal?.isShown}, " +
                                "modalAttached=${modal?.isAttachedToWindow}, " +
                                "focusWithinModal=${modal != null && decor.findFocus()?.let { isDescendantOf(it, modal) } == true}, " +
                                "dialogLabel=${(decor.findFocus() as? android.widget.TextView)?.text}, " +
                                "launches=${launchMonitor.hits}"
                        )
                    }
                    throw AssertionError(
                        "Initial Dock dialog focus failed: ${state.get()}\n" +
                            dumpWindowHierarchy(UiDevice.getInstance(instrumentation)),
                        failure
                    )
                }
                fun assertFocusedActionVisible() {
                    waitUntilTrue("The focused action, including its text, must fit in the modal viewport") {
                        val visible = AtomicReference(false)
                        instrumentation.runOnMainSync {
                            val button = decor.findFocus() as? android.widget.TextView
                                ?: return@runOnMainSync
                            val rect = android.graphics.Rect()
                            val layout = button.layout ?: return@runOnMainSync
                            visible.set(button.getGlobalVisibleRect(rect) &&
                                rect.width() >= button.width && rect.height() >= button.height &&
                                layout.height <= button.height - button.compoundPaddingTop - button.compoundPaddingBottom)
                        }
                        visible.get()
                    }
                }
                assertFocusedActionVisible()
                press(KeyEvent.KEYCODE_DPAD_UP)
                assertEquals("Up boundary must keep Move focused", "Переместить", dialogAction())
                for (label in listOf("Убрать с главного экрана", "Системные настройки приложения", "Отмена")) {
                    press(KeyEvent.KEYCODE_DPAD_DOWN)
                    waitUntilTrue("DPAD down must focus $label") { dialogAction() == label }
                    assertFocusedActionVisible()
                }
                press(KeyEvent.KEYCODE_DPAD_DOWN)
                assertEquals("Down boundary must keep Cancel focused", "Отмена", dialogAction())
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                waitUntilTrue("OK must dismiss the dialog and restore the same attached Dock package", ::restoredDock)

                assertEquals("Long DPAD_CENTER and Cancel must never launch the favorite", 0, launchMonitor.hits)
                pressHeld(KeyEvent.KEYCODE_ENTER) {
                    waitUntilTrue("ENTER must open the focused dialog while held") { dialogAction() == "Переместить" }
                }
                waitUntilTrue("ENTER repeat and release must leave the reopened dialog focused") { dialogAction() == "Переместить" }
                press(KeyEvent.KEYCODE_BACK)
                waitUntilTrue("Back must dismiss the dialog and restore the same attached Dock package", ::restoredDock)
                assertEquals("Long ENTER and Back must never launch the favorite", 0, launchMonitor.hits)
                press(KeyEvent.KEYCODE_DPAD_CENTER)
                assertEquals("A fresh short OK must dispatch exactly one app launch", 1, launchMonitor.hits)
                press(KeyEvent.KEYCODE_ENTER)
                assertEquals("A fresh short ENTER must dispatch exactly one more app launch", 2, launchMonitor.hits)
            } finally {
                instrumentation.removeMonitor(launchMonitor)
            }
        }
    }

    @Test
    fun screensaverReusesHeadlineRowsAndUnchangedWeatherAcrossRefreshes() {
        withMainActivity { activity ->
            instrumentation.runOnMainSync {
                val cache = activity.getSharedPreferences("rftv_weather_cache", 0)
                val previous = cache.all.toMap()
                check(RftvWeatherRepository.setLocation(activity, RftvWeatherRepository.Location(
                    "Екатеринбург", 56.8389, 60.6057, "Asia/Yekaterinburg")))
                try {
                    val dashboard = ScreensaverDashboardView(activity)
                    val root = dashboard.root
                    val news = root.findViewWithTag<android.widget.LinearLayout>("screensaver-news-list")
                    val weather = root.findViewWithTag<android.widget.TextView>("screensaver-weather-value")
                    val rates = root.findViewWithTag<android.widget.TextView>("screensaver-rates-value")
                    val caption = root.findViewWithTag<android.widget.TextView>("screensaver-rates-caption")
                    val first = ScreensaverDashboardRepository.Snapshot("−5 °C", "USD 90 ₽",
                        listOf("Первая новость", "Вторая новость"), listOf("Мировая новость"), 1L, false)
                    dashboard.renderDashboard(first)
                    assertEquals(3, news.childCount)
                    val retained = (0 until news.childCount).map { news.getChildAt(it) }
                    val weatherUpdates = java.util.concurrent.atomic.AtomicInteger()
                    val ratesUpdates = java.util.concurrent.atomic.AtomicInteger()
                    fun watch(target: android.widget.TextView, count: java.util.concurrent.atomic.AtomicInteger) {
                        target.addTextChangedListener(object : android.text.TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                            override fun afterTextChanged(s: android.text.Editable?) { count.incrementAndGet() }
                        })
                    }
                    watch(weather, weatherUpdates)
                    watch(rates, ratesUpdates)
                    dashboard.renderDashboard(first.copy(updatedAt = 2L))
                    retained.forEachIndexed { i, view -> assertSame(view, news.getChildAt(i)) }
                    assertEquals(0, weatherUpdates.get())
                    assertEquals(0, ratesUpdates.get())
                    val changed = first.copy(weather = "−4 °C", russia = listOf("Новая новость", "Вторая новость"), ratesStale = true)
                    dashboard.renderDashboard(changed)
                    retained.forEachIndexed { i, view -> assertSame(view, news.getChildAt(i)) }
                    assertNotNull(findView(news) { it is android.widget.TextView && it.text == "Новая новость" })
                    assertEquals(1, weatherUpdates.get())
                    assertEquals(0, ratesUpdates.get())
                    assertTrue(caption.text.contains("АРХИВ"))
                    dashboard.renderDashboard(changed.copy(russia = emptyList(), world = emptyList()))
                    assertEquals(1, news.childCount)
                    assertSame(retained.first(), news.getChildAt(0))
                    assertEquals("Новости пока недоступны", (news.getChildAt(0) as android.widget.TextView).text.toString())
                    // An unconfigured city must hide even a stale supplied forecast.
                    check(cache.edit().clear().commit())
                    dashboard.renderDashboard(changed)
                    assertFalse(weather.text.contains("−4 °C"))
                } finally {
                    val restore = cache.edit().clear()
                    previous.forEach { (key, value) -> restore.putString(key, value as String) }
                    check(restore.commit())
                }
            }
        }
    }

    @Test
    fun screensaverLaunchesAndDismissesOnOrdinaryRemoteInput() {
        withMainActivity { activity ->
            val preferences = activity.getSharedPreferences("rftv_preferences", android.content.Context.MODE_PRIVATE)
            check(preferences.edit().putInt("screensaver_brightness_percent", 50).commit())
            val homeBrightness = activity.window.attributes.screenBrightness
            val monitor = instrumentation.addMonitor(ScreensaverActivity::class.java.name, null, false)
            var screensaver: ScreensaverActivity? = null
            try {
                val decor = activity.window.decorView
                waitForDockFavorite(decor)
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

                instrumentation.runOnMainSync {
                    assertEquals("Screensaver must request the selected window brightness",
                        0.5f, screensaver!!.window.attributes.screenBrightness, 0.001f)
                    val visualDim = screensaver!!.window.decorView.findViewWithTag<View>("screensaver-visual-dim")
                    assertNotNull("Every TV must visually dim RFTV screensaver at 50%", visualDim)
                    assertEquals(android.graphics.Color.argb(64, 0, 0, 0),
                        (visualDim.background as android.graphics.drawable.ColorDrawable).color)
                    assertFalse(visualDim.isFocusable)
                    assertFalse(visualDim.isClickable)
                }
                press(KeyEvent.KEYCODE_DPAD_LEFT)
                waitUntilTrue("An ordinary remote key must dismiss the ScreensaverActivity") {
                    screensaver!!.isFinishing || screensaver.isDestroyed
                }
                waitUntilTrue("MainActivity must regain window focus after dismissing the screensaver") {
                    activity.hasWindowFocus()
                }
                instrumentation.runOnMainSync {
                    assertEquals("Main launcher brightness must remain unchanged",
                        homeBrightness, activity.window.attributes.screenBrightness, 0.001f)
                }
                assertEquals("One remote action must not launch duplicate ScreensaverActivity instances", 1, monitor.hits)
            } finally {
                instrumentation.runOnMainSync { screensaver?.finish() }
                instrumentation.removeMonitor(monitor)
            }
        }
    }

    @Test
    fun screensaverWindowBrightnessRestoresTheOriginalValueAcrossSelectionsAndWindows() {
        withMainActivity { activity ->
            instrumentation.runOnMainSync {
                val first = android.app.Dialog(activity)
                val second = android.app.Dialog(activity)
                val adjustment = ScreensaverWindowBrightness()
                fun setOriginal(window: android.view.Window, value: Float) {
                    val attrs = window.attributes
                    attrs.screenBrightness = value
                    window.attributes = attrs
                }
                try {
                    first.setContentView(android.widget.TextView(activity))
                    first.show()
                    val firstWindow = requireNotNull(first.window)
                    setOriginal(firstWindow, 0.73f)
                    for ((percent, value) in listOf(10 to 0.1f, 50 to 0.5f, 100 to 1f,
                        ScreensaverDisplayPolicy.BRIGHTNESS_FOLLOW_TV to -1f)) {
                        adjustment.apply(firstWindow, percent)
                        assertEquals(value, firstWindow.attributes.screenBrightness, 0.001f)
                    }
                    second.setContentView(android.widget.TextView(activity))
                    second.show()
                    val secondWindow = requireNotNull(second.window)
                    setOriginal(secondWindow, 0.42f)
                    adjustment.apply(secondWindow, 50)
                    assertEquals(0.73f, firstWindow.attributes.screenBrightness, 0.001f)
                    assertEquals(0.5f, secondWindow.attributes.screenBrightness, 0.001f)
                    adjustment.restore()
                    adjustment.restore()
                    assertEquals(0.42f, secondWindow.attributes.screenBrightness, 0.001f)
                } finally {
                    adjustment.restore()
                    second.dismiss()
                    first.dismiss()
                }
            }
        }
    }

    @Test
    fun printSpoolerRemainsBlockedWithoutConclusiveServiceEvidence() {
        val info = PackageInfo().apply { packageName = "com.android.printspooler" }
        val decision = LocalPackageComponents.assess(info,
            { error("Missing print proof must block before inventory reads") },
            { error("Missing print proof must block before consumer exceptions") },
            { error("Missing print proof must block before permission exceptions") })
        assertEquals(LocalPackageComponents.Kind.UNKNOWN, decision.kind)
        assertEquals(TraceCode.PRINT_UNVERIFIED, decision.code)
        assertTrue(decision.reason.orEmpty().contains("печать"))
    }

    @Test
    fun reconcileAlreadyRestoredChecksAuthenticatedStateWithoutShell() {
        val target = instrumentation.targetContext
        val preferencesName = "rftv_reconcile_test_" + java.util.UUID.randomUUID()
        val context = object : android.content.ContextWrapper(target) {
            override fun getApplicationContext(): android.content.Context = this
            override fun getSharedPreferences(name: String, mode: Int) =
                target.getSharedPreferences(preferencesName, mode)
        }
        val prefs = context.getSharedPreferences(preferencesName, 0)
        try {
            val store = TvManagerOperationStore(context)
            val controller = TvManagerPackageController(context, { error("No shell allowed") },
                { error("No shell UID needed") }, { PackageOperationPolicy.AccessMode.NONE })
            val pm = context.packageManager
            val id = context.packageName
            val info = pm.getPackageInfo(id, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
            val enabled = pm.getApplicationEnabledSetting(id)
            val app = requireNotNull(info.applicationInfo)
            fun sha256(bytes: ByteArray) = java.security.MessageDigest.getInstance("SHA-256")
                .digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
            val signers = info.signingInfo!!.apkContentsSigners.map { sha256(it.toByteArray()) }.sorted()
            val snapshot = TvManagerOperationStore.Snapshot(
                "restored-test", id, 0, enabled, app.enabled, false, "Fixture",
                android.os.Build.FINGERPRINT, System.currentTimeMillis(),
                info.firstInstallTime, sha256(signers.joinToString(":").toByteArray())
            )
            fun assertBlocked(record: TvManagerOperationStore.Snapshot) {
                assertTrue(store.saveSnapshotBeforeChange(record))
                val before = prefs.all
                assertFalse(controller.reconcileAlreadyRestored(record).success)
                assertEquals(before, prefs.all)
                assertTrue(store.recordRestored(record, record.originalEnabledSetting, true))
            }
            assertBlocked(snapshot.copy(operationId = "wrong-state", originalEnabledSetting = if (enabled == 0) 1 else 0))
            assertBlocked(snapshot.copy(operationId = "wrong-signer", signingCertificateSha256 = "0".repeat(64)))
            // A real enabled application must not be reported as a successful
            // rollback to disabled merely because there is an authenticated record.
            assertTrue(app.enabled)
            val enableRollback = snapshot.copy(operationId = "failed-enable", originalEnabledSetting = 3,
                applicationEnabled = false, enableRollback = true)
            assertTrue(store.saveSnapshotBeforeChange(enableRollback))
            val pending = prefs.all
            assertFalse(controller.reconcileAlreadyRestored(enableRollback).success)
            assertEquals(pending, prefs.all)
            assertEquals(enabled, pm.getApplicationEnabledSetting(id))
            assertTrue(store.finishEnable(enableRollback, false)) // isolated fixture cleanup
            assertTrue(store.saveSnapshotBeforeChange(snapshot))
            val authenticMac = prefs.getString("active_snapshots_hmac", null)
            assertTrue(prefs.edit().putString("active_snapshots_hmac", "invalid").commit())
            val corrupted = prefs.all
            assertFalse(controller.reconcileAlreadyRestored(snapshot).success)
            assertEquals(corrupted, prefs.all)
            assertTrue(prefs.edit().putString("active_snapshots_hmac", authenticMac).commit())
            assertTrue(controller.reconcileAlreadyRestored(snapshot).success)
            assertEquals(null, store.activeSnapshot(id))
            assertEquals(1, store.journal().count { it.operationId == snapshot.operationId &&
                it.action == "RESTORED" })
            assertEquals(enabled, pm.getApplicationEnabledSetting(id))
        } finally {
            target.deleteSharedPreferences(preferencesName)
        }
    }

    @Test
    fun compatiblePrimaryEvidenceReachesManualInventorySwitch() {
        withMainActivity { ManualEvidenceAndroidTest().checkSparsePreviews(it as MainActivity) }
    }

    @Test
    fun preinstalledSurveyPreviewReachesRealSwitchOnlyWithIndependentChecks() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            var liveUid = 2000
            val shell = object : ITvManagerShellService.Stub() {
                override fun getUid() = liveUid
                override fun destroy() = Unit
                override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String =
                    error("Read-only fixture")
            }
            var connected = true
            val controller = TvManagerPackageController(activity, { if (connected) shell else null },
                { 2000 }, { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
            assertTrue(controller.integrityVerified())
            controller.refreshProtectionSnapshot()
            val app = ApplicationInfo().apply {
                packageName = "ru.sberdevices.survey"
                uid = 12888
                enabled = true
                flags = ApplicationInfo.FLAG_SYSTEM
                nonLocalizedLabel = "Опросы"
            }
            // Borrow only the test installation's public signer metadata, never its identity.
            val installed = activity.packageManager.getPackageInfo(activity.packageName,
                if (android.os.Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
                else android.content.pm.PackageManager.GET_SIGNATURES)
            val info = PackageInfo().apply {
                packageName = app.packageName
                applicationInfo = app
                firstInstallTime = installed.firstInstallTime
                if (android.os.Build.VERSION.SDK_INT >= 28) signingInfo = installed.signingInfo
                else signatures = installed.signatures
            }
            val device = ManualPackageEvidence.Device("Sber", "Different", "other", emptyList(), setOf("ru.sberdevices.survey", "ru.sberdevices.bugreporter", "ru.sberdevices.starcleaner", "ru.sberdevices.openbeta", "ru.sberdevices.smarthome.promo", "ru.sberdevices.music", "ru.sberdevices.videos", "ru.sberdevices.sberplay", "ru.sberdevices.starbrowser", "ru.sberdevices.starlivetv", "ru.sberdevices.starprofile", "ru.sberdevices.starscreensaver", "ru.sberdevices.subscriptions", "ru.sberdevices.huaweicast"))
            var owners: Array<String>? = arrayOf(app.packageName)
            val exact = TvManagerProfiles.PackageEntry(app.packageName, "Survey", "optional", "Test",
                verifiedOptional = true, confidenceHigh = true, dependenciesVerified = true)
            fun checkPreview(expected: PackageTrafficLightPolicy.Status, allowed: Boolean,
                             automatic: Boolean = false, verified: Boolean = false) {
                val mode = if (automatic) PackageOperationPolicy.Mode.AUTOMATIC else PackageOperationPolicy.Mode.MANUAL
                val preview = requireNotNull(controller.previewFromMetadata(app, info, 0, mode, null,
                    device, exact.takeIf { verified }, verified) { info to owners })
                assertTrue(preview.isSystemApp)
                assertEquals(preview.decision.reason, expected, launcher.inventoryStatus(app, preview))
                assertEquals(preview.decision.reason, allowed, preview.decision.allowed)
                val controls = AtomicReference<Triple<View, android.widget.Switch, View>?>()
                val windowFixture = AtomicReference<android.app.Dialog>()
                instrumentation.runOnMainSync {
                    val toggle = launcher.manualSwitch(app, "Опросы", preview, connected, false, false)
                    assertTrue(toggle.isChecked)
                    assertEquals(allowed, toggle.isEnabled)
                    assertEquals(allowed, toggle.isFocusable)
                    assertEquals(allowed, toggle.isClickable)
                    if (allowed && !automatic) {
                        val row = android.widget.LinearLayout(launcher)
                        val infoButton = launcher.manualPackageControls(row, toggle, "Опросы") {}
                        val fixture = android.app.Dialog(launcher)
                        fixture.setContentView(row)
                        fixture.show()
                        windowFixture.set(fixture)
                        controls.set(Triple(row, toggle, infoButton))
                    }
                }
                controls.get()?.let { (row, toggle, infoButton) ->
                    val fixture = windowFixture.get()
                    val fixtureDecor = fixture.window!!.decorView
                    try {
                        waitUntilTrue("Synthetic row window is ready for remote input") {
                            fixtureDecor.hasWindowFocus() && infoButton.width > 0
                        }
                        focus(toggle)
                        val neutral = row.background
                        press(KeyEvent.KEYCODE_DPAD_RIGHT)
                        assertSame(infoButton, focusedView(fixtureDecor))
                        press(KeyEvent.KEYCODE_DPAD_LEFT)
                        assertSame(toggle, focusedView(fixtureDecor))
                        assertSame(neutral, row.background)
                        val warning = AtomicReference<android.app.AlertDialog>()
                        var confirmed = 0
                        var cancelled = 0
                        instrumentation.runOnMainSync {
                            toggle.bindPackageRequest(true, true) {
                                warning.set(launcher.confirmYellowPackageDisable("Опросы", {
                                    cancelled++
                                    toggle.isEnabled = true
                                }, { confirmed++ }))
                            }
                        }
                        press(KeyEvent.KEYCODE_DPAD_CENTER)
                        instrumentation.runOnMainSync {
                            val dialog = requireNotNull(warning.get())
                            assertTrue(dialog.isShowing)
                            assertEquals(0, confirmed)
                            assertTrue(toggle.isChecked && !toggle.isEnabled)
                            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick()
                        }
                        waitUntilTrue("Focus returns to the candidate row after cancelling") { fixtureDecor.hasWindowFocus() }
                        focus(toggle)
                        press(KeyEvent.KEYCODE_DPAD_CENTER)
                        instrumentation.runOnMainSync {
                            assertEquals(1, cancelled)
                            assertEquals(0, confirmed)
                            requireNotNull(warning.get()).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
                        }
                        instrumentation.waitForIdleSync()
                        assertEquals(1, confirmed)
                    } finally {
                        instrumentation.runOnMainSync { fixture.dismiss() }
                        waitUntilTrue("Launcher focus returns after the fixture closes") { launcher.hasWindowFocus() }
                    }
                }
            }
            val yellow = PackageTrafficLightPolicy.Status.YELLOW
            val red = PackageTrafficLightPolicy.Status.RED
            app.enabled = false
            val previouslyDisabled = requireNotNull(controller.previewFromMetadata(app, info, 3,
                PackageOperationPolicy.Mode.MANUAL, false, device, null, false) { info to owners })
            assertTrue(previouslyDisabled.canEnablePreExisting)
            instrumentation.runOnMainSync {
                val toggle = launcher.manualSwitch(app, "Опросы", previouslyDisabled, true, true, false)
                assertTrue(toggle.isEnabled)
                assertTrue(!toggle.isChecked)
            }
            app.enabled = true
            checkPreview(yellow, true)
            checkPreview(yellow, false, automatic = true)
            checkPreview(PackageTrafficLightPolicy.Status.GREEN, true, automatic = true, verified = true)
            app.flags = ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            checkPreview(yellow, true)
            // Service object and cached UID still exist, but live transport is lost.
            liveUid = -1
            checkPreview(yellow, false)
            liveUid = 2000
            connected = false
            checkPreview(yellow, false)
            checkPreview(PackageTrafficLightPolicy.Status.GREEN, false, automatic = true, verified = true)
            connected = true
            checkPreview(yellow, true)
            // Evidence persists even if install/signature/UID verification cannot complete.
            // Neither case may permit a toggle or automatic operation.
            info.firstInstallTime = 0
            checkPreview(yellow, false)
            checkPreview(yellow, false, automatic = true, verified = true)
            info.firstInstallTime = installed.firstInstallTime
            owners = null
            checkPreview(yellow, false)
            owners = arrayOf(app.packageName, "org.example.other")
            checkPreview(red, false)
            checkPreview(red, false, automatic = true, verified = true)
            owners = arrayOf(app.packageName)
            info.sharedUserId = "android.uid.system"
            checkPreview(red, false)
            info.sharedUserId = null
            app.uid = 1000
            checkPreview(red, false)
            app.uid = 12888
            app.flags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_PERSISTENT
            checkPreview(red, false)
            app.flags = ApplicationInfo.FLAG_SYSTEM
            app.packageName = "org.example.unknown"
            info.packageName = app.packageName
            owners = arrayOf(app.packageName)
            checkPreview(red, false)
            val unknown = requireNotNull(controller.previewFromMetadata(app, info, 0,
                PackageOperationPolicy.Mode.MANUAL, true, device, null, false) { info to owners })
            assertTrue(!unknown.isProtected)
            instrumentation.runOnMainSync {
                assertTrue(!launcher.manualSwitch(app, "Снимок", unknown, true, true, true).isEnabled)
            }
            app.packageName = "com.android.captiveportallogin"
            info.packageName = app.packageName
            owners = arrayOf(app.packageName)
            checkPreview(red, false)
        }
    }

    @Test
    fun physicalSberInventoryKeepsEvidenceVisibleWhenLocalChecksAreIncomplete() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val controller = TvManagerPackageController(activity, { null }, { -1 },
                { PackageOperationPolicy.AccessMode.NONE })
            val device = ManualPackageEvidence.Device("SaluteTV", "SaluteTV", "m7332_eu", emptyList(), setOf("ru.sberdevices.survey", "ru.sberdevices.bugreporter", "ru.sberdevices.starcleaner", "ru.sberdevices.openbeta", "ru.sberdevices.smarthome.promo", "ru.sberdevices.music", "ru.sberdevices.videos", "ru.sberdevices.sberplay", "ru.sberdevices.starbrowser", "ru.sberdevices.starlivetv", "ru.sberdevices.starprofile", "ru.sberdevices.starscreensaver", "ru.sberdevices.subscriptions", "ru.sberdevices.huaweicast"))
            val fingerprint = "MediaTek/m7332_eu/m7332_eu:9/PPR2.180905.006.A1/" +
                "tuz_starosfw_jenkins06181502:user/release-keys"
            // Hardware and ABI were not measured in the report. No exact fingerprint exists,
            // so even a known ABI or hardware name cannot yield an exact profile.
            assertTrue(TvManagerProfiles.all.none { fingerprint in it.buildFingerprintTokens })
            data class Installed(val id: String, val uid: Int, val flags: Int, val version: String?)
            val packages = listOf(
                Installed("survey", 10044, 0, "1.5.2"),
                Installed("openbeta", 10047, 0, "1.2.2"),
                Installed("smarthome.promo", 10035, ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP, "1.6.0"),
                Installed("bugreporter", 1000, ApplicationInfo.FLAG_SYSTEM, null),
                Installed("starcleaner", 1000, ApplicationInfo.FLAG_SYSTEM, null)
            )
            val roles = TvManagerPackageController.ProtectionSnapshot(emptySet(), false, null)
            val state = android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            for (item in packages) {
                val id = "ru.sberdevices.${item.id}"
                val app = ApplicationInfo().apply {
                    packageName = id
                    uid = item.uid
                    flags = item.flags
                    enabled = false
                }
                val info = PackageInfo().apply {
                    packageName = id
                    applicationInfo = app
                    versionName = item.version
                    sharedUserId = if (item.uid == 1000) "android.uid.system" else null
                }
                val preview = requireNotNull(controller.previewFromMetadata(
                    app, info, state, PackageOperationPolicy.Mode.MANUAL, false, device, null, false, roles
                ) { info to arrayOf(id) })
                assertTrue("$id must have evidence from the shipped catalogue", preview.evidence.eligible)
                val color = launcher.inventoryStatus(app, preview)
                val expected = if (item.uid == 1000) PackageTrafficLightPolicy.Status.RED else PackageTrafficLightPolicy.Status.YELLOW
                assertEquals(id, expected, color)
                assertEquals(id, color, preview.trace.status)
                assertEquals(id, item.uid == 1000, TraceCode.NON_APPLICATION_UID in preview.trace.codes)
                assertTrue(preview.trace.codes.containsAll(listOf(TraceCode.DISABLED, TraceCode.ROLES_INCOMPLETE,
                    TraceCode.TV_INPUT_QUERY_FAILED, TraceCode.ADB_UNAVAILABLE, TraceCode.DISABLE_DENIED)))
                assertFalse(preview.trace.canDisable || preview.trace.canEnable || preview.trace.canRestore)
                assertEquals(id, item.uid == 1000, preview.isProtected)
                assertEquals(id, item.uid != 1000, PackageTrafficLightPolicy.matchesFilter(color, "Жёлтые"))
                assertEquals(state, preview.enabledSetting)
                assertTrue(!preview.decision.allowed && !preview.canEnablePreExisting && !preview.dependenciesVerified)
                assertTrue(preview.colorReason, preview.colorReason.contains(
                    if (item.uid == 1000) "UID" else "Не удалось проверить"))
                instrumentation.runOnMainSync {
                    assertTrue(!launcher.manualSwitch(app, item.id, preview, false, true, false).isEnabled)
                }
                android.util.Log.i("RFTV_TV_BOUNDS", "$id $color ${preview.colorReason}")
            }
            // Incomplete discovery still retains a role that was observed successfully.
            val home = ApplicationInfo().apply { packageName = "ru.sberdevices.survey"; uid = 10044 }
            val homeInfo = PackageInfo().apply { packageName = home.packageName; applicationInfo = home }
            val knownHome = requireNotNull(controller.previewFromMetadata(home, homeInfo, state,
                PackageOperationPolicy.Mode.MANUAL, false, device, null, false,
                roles.copy(dynamicProtectedPackages = setOf(home.packageName))) { error("Hard protection precedes dependencies") })
            assertTrue(knownHome.isProtected)
        }
    }

    @Test
    fun disabledSberManifestFixturesDistinguishStandardComponentsFromExternalDependencies() {
        withMainActivity { activity ->
            val launcher = activity as MainActivity
            val service = object : ITvManagerShellService.Stub() {
                override fun getUid() = 2000
                override fun destroy() = Unit
                override fun setEnabledSetting(packageName: String, enabledState: Int, userId: Int): String =
                    error("Read-only manifest fixture")
            }
            var access = true
            val controller = TvManagerPackageController(activity, { if (access) service else null },
                { if (access) 2000 else -1 }, { PackageOperationPolicy.AccessMode.LOCAL_ADB_SHELL })
            val device = ManualPackageEvidence.Device("Fixture OEM", "Other model", "other-board", listOf("other-build"), setOf("ru.sberdevices.survey", "ru.sberdevices.bugreporter", "ru.sberdevices.starcleaner", "ru.sberdevices.openbeta", "ru.sberdevices.smarthome.promo", "ru.sberdevices.music", "ru.sberdevices.videos", "ru.sberdevices.sberplay", "ru.sberdevices.starbrowser", "ru.sberdevices.starlivetv", "ru.sberdevices.starprofile", "ru.sberdevices.starscreensaver", "ru.sberdevices.subscriptions", "ru.sberdevices.huaweicast"))
            val roles = TvManagerPackageController.ProtectionSnapshot(emptySet(), true, emptySet())
            val signer = activity.packageManager.getPackageInfo(activity.packageName,
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
            val disabledUser = android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            fun manifest(id: String, uid: Int, version: String, flags: Int = 0) = PackageInfo().apply {
                packageName = "ru.sberdevices.$id"
                versionName = version
                applicationInfo = ApplicationInfo().apply {
                    packageName = "ru.sberdevices.$id"
                    this.uid = uid
                    this.flags = flags
                    enabled = false
                }
                firstInstallTime = signer.firstInstallTime
                signingInfo = signer.signingInfo
            }
            fun marker(info: PackageInfo) {
                val name = "${info.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
                info.permissions = arrayOf(android.content.pm.PermissionInfo().apply {
                    this.name = name
                    packageName = info.packageName
                    protectionLevel = android.content.pm.PermissionInfo.PROTECTION_SIGNATURE
                })
                info.requestedPermissions = arrayOf(name)
                info.requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
            }
            fun provider(info: PackageInfo, exported: Boolean) = android.content.pm.ProviderInfo().apply {
                packageName = info.packageName
                this.exported = exported
            }
            fun component(info: PackageInfo, name: String, permission: String?) =
                android.content.pm.ServiceInfo().apply {
                    packageName = info.packageName
                    this.name = name
                    this.permission = permission
                    exported = true
                }
            fun preview(info: PackageInfo, external: PackageInfo? = null, enabled: Boolean = false,
                        mode: PackageOperationPolicy.Mode = PackageOperationPolicy.Mode.MANUAL,
                        hasActiveSnapshot: Boolean = false): TvManagerPackageController.Preview {
                val app = requireNotNull(info.applicationInfo)
                app.enabled = enabled
                return requireNotNull(controller.previewFromMetadata(
                    app, info, if (enabled) 1 else disabledUser, mode, hasActiveSnapshot, device, null, false, roles,
                    permissionInventory = { listOfNotNull(info, external) }
                ) { info to arrayOf(info.packageName) })
            }
            val subscriptions = manifest("subscriptions", 10065, "fixture")
            val singleDonor = preview(subscriptions, enabled = true)
            assertTrue(singleDonor.evidence.observations.count { it.rebootChecked } >= 1)
            assertEquals("Подписки SberPrime. На PB766 пакет снова включился при загрузке.", singleDonor.evidence.purpose)
            assertTrue(singleDonor.rawPrimaryMatch)
            assertEquals(PackageTrafficLightPolicy.Status.YELLOW, singleDonor.trafficLight)
            assertTrue(singleDonor.decision.allowed)
            assertTrue(singleDonor.trace.codes.containsAll(listOf(TraceCode.ADB_VERIFIED,
                TraceCode.MANUAL_ONLY, TraceCode.UID_SINGLE_OWNER, TraceCode.DISABLE_ALLOWED)))
            assertTrue(singleDonor.trace.canDisable)
            assertFalse(preview(subscriptions, enabled = true,
                mode = PackageOperationPolicy.Mode.AUTOMATIC).trace.canDisable)
            assertFalse(preview(subscriptions, enabled = true, mode = PackageOperationPolicy.Mode.AUTOMATIC).decision.allowed)
            instrumentation.runOnMainSync {
                assertTrue(launcher.manualSwitch(subscriptions.applicationInfo!!,
                    "Подписки", singleDonor, true, false, false).isEnabled)
            }
            // A single compatible donor is sufficient for ordinary capability
            // when actual mandatory roles are independently known.
            subscriptions.requestedPermissions = arrayOf("android.permission.WRITE_SECURE_SETTINGS")
            subscriptions.requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
            val capabilityOnly = preview(subscriptions, enabled = true)
            assertEquals(PackageTrafficLightPolicy.Status.YELLOW, capabilityOnly.trafficLight)
            assertTrue(capabilityOnly.requiresIndividualWarning && capabilityOnly.decision.allowed)
            assertTrue(TraceCode.ROLE_CAPABILITY in capabilityOnly.trace.codes)
            assertEquals(listOf("WRITE_SECURE_SETTINGS"),
                capabilityOnly.trace.platformPermissions[TraceCode.ROLE_CAPABILITY])
            assertFalse(preview(subscriptions, enabled = true,
                mode = PackageOperationPolicy.Mode.AUTOMATIC).decision.allowed)
            subscriptions.requestedPermissions = null
            subscriptions.requestedPermissionsFlags = null
            // One compatible tested donor plus an ordinary exported feature service
            // supports an individual warning, never an automatic or batch operation.
            subscriptions.services = arrayOf(component(subscriptions, "com.example.ExternalService", null))
            val ordinaryService = preview(subscriptions, enabled = true)
            assertEquals(PackageTrafficLightPolicy.Status.YELLOW, ordinaryService.trafficLight)
            assertTrue(ordinaryService.evidence.eligible && ordinaryService.dependenciesVerified)
            assertTrue(ordinaryService.requiresIndividualWarning)
            assertTrue(ordinaryService.decision.allowed)
            assertTrue(ordinaryService.trace.codes.containsAll(listOf(TraceCode.EXTERNAL_SERVICE,
                TraceCode.NEARBY_WARNING, TraceCode.INDIVIDUAL_WARNING)))
            assertFalse(preview(subscriptions, enabled = true,
                mode = PackageOperationPolicy.Mode.AUTOMATIC).decision.allowed)
            // A real platform binder contract remains protected, even with the same donor.
            subscriptions.services = arrayOf(component(subscriptions, "com.example.ExternalService",
                "android.permission.BIND_TV_INPUT"))
            val platformService = preview(subscriptions, enabled = true)
            assertEquals(PackageTrafficLightPolicy.Status.RED, platformService.trafficLight)
            assertTrue(platformService.evidence.eligible)
            assertFalse(platformService.decision.allowed)
            assertEquals(listOf("BIND_TV_INPUT"), platformService.trace.platformPermissions[TraceCode.BINDER_ROLE])
            assertTrue(platformService.trace.codes.containsAll(listOf(TraceCode.BINDER_ROLE,
                TraceCode.DEPENDENCY_HARD, TraceCode.DISABLE_DENIED)))

            val beta = manifest("openbeta", 10047, "1.2.2")
            val promo = manifest("smarthome.promo", 10035, "1.6.0",
                ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)
            val jobClass = "androidx.work.impl.background.systemjob.SystemJobService"
            val jobPermission = "android.permission.BIND_JOB_SERVICE"
            marker(beta)
            marker(promo)
            beta.providers = Array(2) { provider(beta, false) }
            promo.providers = Array(3) { provider(promo, false) }
            beta.services = arrayOf(component(beta, jobClass, jobPermission))
            for (info in listOf(beta, promo)) {
                access = false
                val offline = preview(info)
                assertEquals(PackageTrafficLightPolicy.Status.YELLOW, offline.trafficLight)
                assertTrue(offline.evidence.eligible && offline.colorReason.contains("ADB"))
                assertTrue(offline.dependenciesVerified && !offline.canEnablePreExisting && !offline.decision.allowed)
                instrumentation.runOnMainSync {
                    assertTrue(!launcher.manualSwitch(info.applicationInfo!!, info.packageName, offline, false, true, false).isEnabled)
                }
                access = true
                val now = preview(info)
                assertEquals(info.packageName, PackageTrafficLightPolicy.Status.YELLOW, now.trafficLight)
                assertTrue(info.packageName, now.canEnablePreExisting)
                instrumentation.runOnMainSync {
                    assertTrue(launcher.manualSwitch(info.applicationInfo!!, info.packageName, now, true, true, false).isEnabled)
                }
                assertTrue(preview(info, enabled = true).decision.allowed)
                assertTrue(!preview(info, enabled = true, mode = PackageOperationPolicy.Mode.AUTOMATIC).decision.allowed)
            }
            val conflict = preview(beta, enabled = true, hasActiveSnapshot = true)
            assertEquals(PackageTrafficLightPolicy.Status.YELLOW, conflict.trafficLight)
            assertTrue(conflict.evidence.eligible && !conflict.decision.allowed && !conflict.canRestoreOwned)
            assertTrue(conflict.colorReason.contains("сохранённая операция"))
            instrumentation.runOnMainSync {
                assertTrue(!launcher.manualSwitch(beta.applicationInfo!!, beta.packageName, conflict, true, false, true).isEnabled)
            }
            val survey = manifest("survey", 10044, "1.5.2")
            val readCsat = "${survey.packageName}.READ_CSAT"
            survey.permissions = arrayOf(readCsat, "${survey.packageName}.READ_CSI").map { name ->
                android.content.pm.PermissionInfo().apply {
                    packageName = survey.packageName
                    this.name = name
                    protectionLevel = android.content.pm.PermissionInfo.PROTECTION_NORMAL
                }
            }.toTypedArray()
            survey.services = arrayOf(component(survey, "WidgetsUpdateService", null))
            survey.providers = Array(2) { provider(survey, true) }
            val live = manifest("starlivetv", 10055, "fixture").apply {
                requestedPermissions = arrayOf(readCsat)
                requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
            }
            val linked = preview(survey, external = live)
            assertTrue(linked.trafficLight != PackageTrafficLightPolicy.Status.GREEN)
            assertTrue(linked.evidence.eligible)
            assertTrue(!linked.dependenciesVerified && !linked.canEnablePreExisting)
            assertTrue(linked.colorReason.contains(live.packageName))
            instrumentation.runOnMainSync {
                assertTrue(!launcher.manualSwitch(survey.applicationInfo!!, survey.packageName, linked, true, true, false).isEnabled)
            }
            assertTrue(!preview(beta, external = live.apply { requestedPermissions = beta.requestedPermissions }).canEnablePreExisting)
            beta.services = arrayOf(component(beta, "com.example.OtherJobService", jobPermission))
            assertTrue(!preview(beta).canEnablePreExisting)
            beta.services = arrayOf(component(beta, jobClass, "com.example.CUSTOM_BIND"))
            assertTrue(!preview(beta).canEnablePreExisting)
            promo.providers = arrayOf(provider(promo, true))
            assertTrue(!preview(promo).canEnablePreExisting)
            promo.providers = emptyArray()
            promo.permissions.orEmpty().single().name = "com.example.CUSTOM"
            assertTrue(!preview(promo).canEnablePreExisting)
            marker(promo)
            promo.applicationInfo!!.uid = 1000
            promo.sharedUserId = "android.uid.system"
            assertEquals(PackageTrafficLightPolicy.Status.RED, preview(promo).trafficLight)
            assertTrue(!preview(promo).canEnablePreExisting)
        }
    }

    private fun recordBounds(label: String, views: List<View>) {
        instrumentation.runOnMainSync { recordBoundsOnMain(label, views) }
    }

    private fun recordBoundsOnMain(label: String, views: List<View>) {
        val rects = views.map { view ->
            android.graphics.Rect().also {
                assertTrue("$label must be visible", view.getGlobalVisibleRect(it))
                assertEquals("$label clipped vertically: ${view.tag}", view.height, it.height())
                assertEquals("$label clipped horizontally: ${view.tag}", view.width, it.width())
                if (view is android.widget.TextView && view.tag != null) {
                    assertTrue("$label text outside its bounds: ${view.tag}",
                        view.layout.height <= view.height - view.totalPaddingTop - view.totalPaddingBottom + 1)
                }
            }
        }
        for (first in rects.indices) for (next in first + 1 until rects.size) {
            assertTrue("$label overlaps: ${rects[first]} and ${rects[next]}",
                !android.graphics.Rect.intersects(rects[first], rects[next]))
        }
        val config = views.first().resources.configuration
        android.util.Log.i("RFTV_TV_BOUNDS", "$label ${config.screenWidthDp}x${config.screenHeightDp}dp dpi=${config.densityDpi} font=${config.fontScale} $rects")
    }

    private fun withMainActivity(themeMode: Int? = null, launcherScale: Int? = null, firstRunPending: Boolean = false,
                                 seedFavorites: Boolean = true, lightWallpaperMembers: Set<Int>? = null,
                                 minimumFavorites: Int = 7, hiddenAppCount: Int = 0, emptyDock: Boolean = false,
                                 missingDockFavorite: Boolean = false, defaultInputShortcut: Boolean = false,
                                 screensaverModeOverride: String? = null, inputPositionSeed: Int? = null,
                                 localWallpaperRevisionSeed: String? = null,
                                 wallpaperIntervalMinutes: Int? = null,
                                 freshPreferencesFixture: Boolean = false,
                                 block: (Activity) -> Unit) {
        val context = instrumentation.targetContext
        val preferences = context.getSharedPreferences(
            "rftv_preferences",
            android.content.Context.MODE_PRIVATE
        )
        // Tests need deterministic favorites, but must never leave test state in app preferences.
        val originalPreferences = preferences.all
        var activity: Activity? = null
        try {
            if (seedFavorites) seedLaunchableFavorites(context, minimumFavorites)
            // Keep general launcher fixtures independent of user-selected local wallpaper.
            check(preferences.edit().apply {
                remove(LocalWallpaperSelection.KEY)
                if (localWallpaperRevisionSeed != null) putString(LocalWallpaperSelection.KEY, localWallpaperRevisionSeed)
            }.commit())
            if (defaultInputShortcut) check(preferences.edit().remove("dock_input_shortcut_position")
                .remove("dock_input_shortcut_enabled").commit())
            if (screensaverModeOverride != null) check(preferences.edit().putString("screensaver_mode", screensaverModeOverride).commit())
            if (inputPositionSeed != null) check(preferences.edit().putInt("dock_input_shortcut_position", inputPositionSeed).commit())
            if (emptyDock || missingDockFavorite) check(preferences.edit().putString("favorite_packages_order",
                if (missingDockFavorite) "rftv.test.uninstalled.fixture" else "")
                .putBoolean("favorites_initialized", true).remove("dock_input_shortcut_enabled").commit())
            if (hiddenAppCount > 0) {
                val hidden = preferences.getString("favorite_packages_order", "").orEmpty()
                    .split('|').filter { it.isNotBlank() }.take(hiddenAppCount).toSet()
                check(hidden.size == hiddenAppCount)
                check(preferences.edit().putStringSet("hidden_packages", hidden).commit())
            }
            check(preferences.edit().putString(FirstRunSetupPolicy.KEY,
                if (firstRunPending) FirstRunSetupPolicy.PENDING else FirstRunSetupPolicy.DONE).commit())
            if (themeMode != null) check(preferences.edit().putInt("theme_mode", themeMode).commit())
            if (launcherScale != null) check(preferences.edit().putInt("launcher_scale_percent", launcherScale).commit())
            if (wallpaperIntervalMinutes != null) check(preferences.edit().putInt("wallpaper_interval", wallpaperIntervalMinutes).commit())
            if (lightWallpaperMembers != null) check(preferences.edit()
                .putStringSet("wallpaper_light_carousel_items", lightWallpaperMembers.map(Int::toString).toSet())
                .putBoolean("wallpaper_light_carousel", lightWallpaperMembers.size > 1).commit())
            if (freshPreferencesFixture) check(preferences.edit().clear().commit())
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val launchedActivity = instrumentation.startActivitySync(intent)
            activity = launchedActivity
            instrumentation.waitForIdleSync()
            assertTrue("MainActivity must remain active after launch", !launchedActivity.isFinishing)
            waitUntilTrue("MainActivity must acquire window focus before remote input") {
                launchedActivity.hasWindowFocus()
            }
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

    private fun seedLaunchableFavorites(context: android.content.Context, minimumFavorites: Int = 7) {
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
        check(favorites.size >= minimumFavorites) {
            "This TV test requires at least $minimumFavorites launchable, visible apps; found ${favorites.size}"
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

    /**
     * Wait for the populated Dock, not the initial placeholder row. The app catalog loads
     * asynchronously and buildDockContent() replaces the entire row when it completes,
     * so retaining the first All Apps View can leave the test inspecting a detached row.
     */
    private fun waitForDockFavorite(root: View): Pair<View, View> {
        val deadline = SystemClock.elapsedRealtime() + WAIT_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            val result = AtomicReference<Pair<View, View>?>()
            instrumentation.runOnMainSync {
                val allApps = findView(root) { it.tag == ALL_APPS_TAG }
                val row = allApps?.parent as? ViewGroup
                val index = if (row != null && allApps != null) row.indexOfChild(allApps) else -1
                if (row != null && allApps != null && index > 0) {
                    // focusFirstApp() targets row child 0. Do not mistake the last
                    // favorite immediately before All Apps for the first Dock tile.
                    val favorite = row.getChildAt(0)
                    if (favorite.tag is String && favorite.tag !in setOf(ALL_APPS_TAG, "rftv-dock-input", "rftv-dock-add")) {
                        result.set(allApps to favorite)
                    }
                }
            }
            result.get()?.let { return it }
            instrumentation.waitForIdleSync()
            SystemClock.sleep(POLL_INTERVAL_MS)
        }

        val state = AtomicReference("All Apps view unavailable")
        instrumentation.runOnMainSync {
            val allApps = findView(root) { it.tag == ALL_APPS_TAG }
            val row = allApps?.parent as? ViewGroup
            state.set(
                if (row == null) "allApps=${allApps != null}, parent=${allApps?.parent?.javaClass?.simpleName}"
                else "allAppsIndex=${row.indexOfChild(allApps)}, rowChildCount=${row.childCount}, " +
                    "rowTags=" + (0 until row.childCount).joinToString(",") {
                        row.getChildAt(it).tag?.toString() ?: "<untagged>"
                    }
            )
        }
        throw AssertionError("Populated Dock favorite did not appear before timeout: ${state.get()}")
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

    private fun describeView(view: View?): String = view?.let {
        "${it.javaClass.simpleName}(tag=${it.tag}, description=${it.contentDescription}, " +
            "shown=${it.isShown}, focusable=${it.isFocusable})"
    } ?: "null"

    private fun dumpWindowHierarchy(device: UiDevice): String = runCatching {
        val file = java.io.File(instrumentation.targetContext.cacheDir, "rftv-dialog-hierarchy.xml")
        device.dumpWindowHierarchy(file)
        file.readText().take(8_000)
    }.getOrElse { "<hierarchy dump failed: ${it.message}>" }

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

    private fun pressLong(keyCode: Int) {
        // Preserve coverage of the shell's synthetic long-press repeat sequence.
        // Android 9 input --longpress delivers down/repeat/up without a timed hold.
        UiDevice.getInstance(instrumentation).executeShellCommand("input keyevent --longpress $keyCode")
        instrumentation.waitForIdleSync()
    }

    // Deliver a genuine held key through the global input dispatcher. Wait for
    // the observable dialog state, then exercise repeats and release across windows.
    private fun pressHeld(keyCode: Int, whileHeld: () -> Unit) {
        val automation = instrumentation.uiAutomation
        val downTime = SystemClock.uptimeMillis()
        fun inject(action: Int, repeat: Int = 0, flags: Int = 0): Boolean {
            return automation.injectInputEvent(
                KeyEvent(downTime, SystemClock.uptimeMillis(), action, keyCode, repeat,
                    0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags,
                    android.view.InputDevice.SOURCE_KEYBOARD), true
            )
        }
        assertTrue("Held key down must reach the input dispatcher", inject(KeyEvent.ACTION_DOWN))
        try {
            whileHeld()
            assertTrue("Held repeat must reach the input dispatcher",
                inject(KeyEvent.ACTION_DOWN, 1, KeyEvent.FLAG_LONG_PRESS))
        } finally {
            assertTrue("Held key up must reach the input dispatcher", inject(KeyEvent.ACTION_UP))
        }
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
