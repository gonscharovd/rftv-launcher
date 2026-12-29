package com.rftv.launcher

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Locale

class InstalledAppInventoryTest {
    @Test
    fun metadataIncludesActualApkAndMissingPackageIsHarmless() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = context.packageManager
        val own = context.packageName
        val missing = "${own}.missing.inventory.fixture"
        val inventory = InstalledAppInventory(pm, own)
        val info = pm.getPackageInfo(own, 0)
        val application = pm.getApplicationInfo(own, 0)
        val expectedBytes = (listOfNotNull(application.sourceDir) +
            application.splitSourceDirs.orEmpty().toList()).distinct().sumOf { File(it).length() }
        val result = requireNotNull(inventory.readTableMetadata(listOf(own, missing), obsolete = { false }))
        assertEquals(listOf(own, missing), result.keys.toList())
        assertEquals(info.firstInstallTime, result.getValue(own).firstInstallTime)
        assertTrue(expectedBytes > 0L)
        assertEquals(expectedBytes, result.getValue(own).apkSizeBytes)
        assertEquals(InstalledAppInventory.Metadata(0L, 0L), result.getValue(missing))
    }

    @Test
    fun abandonedMetadataScanStopsAfterTheFirstReadHookAndNotifiesOnce() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val inventory = InstalledAppInventory(context.packageManager, context.packageName)
        var cancelled = false
        var notifications = 0
        val attempted = mutableListOf<String>()
        val result = inventory.readTableMetadata(
            listOf(context.packageName, "second"),
            obsolete = { cancelled },
            beforeRead = { attempted += it; cancelled = true },
            afterScan = { notifications++ }
        )
        assertNull(result)
        assertEquals(listOf(context.packageName), attempted)
        assertEquals(1, notifications)
    }

    @Test
    fun launchableInventoryExcludesItsOwnPackageAndKeepsLabelOrder() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val inventory = InstalledAppInventory(context.packageManager, context.packageName)
        val apps = inventory.loadLaunchableApps()
        assertTrue(apps.none { it.packageName == context.packageName })
        assertTrue(apps.all { it.label.isNotBlank() && it.packageName.isNotBlank() })
        val labels = apps.map { it.label.lowercase(Locale.getDefault()) }
        assertEquals(labels.sorted(), labels)
    }
}
