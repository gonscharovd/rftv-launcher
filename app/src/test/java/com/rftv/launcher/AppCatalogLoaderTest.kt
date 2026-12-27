package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCatalogLoaderTest {
    private data class FakeApp(val packageName: String, val label: String, val launchable: Boolean = true, val iconFails: Boolean = false)

    private class FakeSource(
        private val apps: List<FakeApp>
    ) : AppCatalogLoader.Source<FakeApp, String, String> {
        var iconReads = 0
            private set
        override fun installedApplications() = apps
        override fun packageName(application: FakeApp) = application.packageName
        override fun launchIntent(application: FakeApp): String? =
            if (application.launchable) "launch:" + application.packageName else null
        override fun label(application: FakeApp): String {
            if (application.label == "!error") error("label unavailable")
            return application.label
        }
        override fun icon(application: FakeApp): String? {
            iconReads++
            if (application.iconFails) error("icon unavailable")
            return "icon:" + application.packageName
        }
    }

    @Test
    fun loadsLaunchableAppsAndSortsByLocalizedLabel() {
        val loader = AppCatalogLoader(FakeSource(listOf(
            FakeApp("com.zeta", "Zulu"),
            FakeApp("com.alpha", "Alpha"),
            FakeApp("com.hidden", "Hidden", launchable = false)
        )))

        val result = loader.load()

        assertEquals(listOf("com.alpha", "com.zeta"), result.map { it.packageName })
        assertEquals("launch:com.alpha", result.first().launchIntent)
    }

    @Test
    fun metadataOnlyInventoryDoesNotReadAnyIconsAndKeepsNavigation() {
        val source = FakeSource(listOf(
            FakeApp("com.zeta", "Zulu"),
            FakeApp("com.alpha", "Alpha"),
            FakeApp("com.hidden", "Hidden", launchable = false)
        ))
        val result = AppCatalogLoader(source).load(includeIcons = false)
        assertEquals(0, source.iconReads)
        assertEquals(listOf("com.alpha", "com.zeta"), result.map { it.packageName })
        assertEquals(listOf("launch:com.alpha", "launch:com.zeta"), result.map { it.launchIntent })
        assertTrue(result.all { it.icon == null })
    }

    @Test
    fun iconFailureKeepsLaunchableAppAndReturnsNullIconForFallback() {
        val result = AppCatalogLoader(FakeSource(listOf(
            FakeApp("com.example.tv", "Example", iconFails = true)
        ))).load()

        assertEquals(1, result.size)
        assertNull(result.single().icon)
        assertEquals("Example", result.single().label)
    }

    @Test
    fun labelFailureFallsBackToPackageName() {
        val result = AppCatalogLoader(FakeSource(listOf(
            FakeApp("com.example.tv", "!error")
        ))).load()

        assertEquals("com.example.tv", result.single().label)
    }

    @Test
    fun interruptedInventoryStopsBeforeReadingMorePackages() {
        Thread.currentThread().interrupt()
        try {
            val result = runCatching {
                AppCatalogLoader(FakeSource(listOf(FakeApp("com.example", "Example")))).load()
            }
            assertTrue(result.exceptionOrNull() is InterruptedException)
        } finally {
            Thread.interrupted()
        }
    }
}
