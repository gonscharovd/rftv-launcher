package com.rftv.launcher

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import java.io.File

/**
 * PackageManager-backed, read-only inventory. The caller owns worker scheduling,
 * lifecycle and the visible catalog/Dock; this repository never receives a View.
 */
internal class InstalledAppInventory(
    private val manager: PackageManager,
    private val ownPackageName: String
) {
    data class App(val label: String, val packageName: String, val launchIntent: Intent,
        val ordinaryCatalogVisible: Boolean = true)
    data class Metadata(val firstInstallTime: Long, val apkSizeBytes: Long)

    fun loadLaunchableApps(): List<App> {
        val applications = manager.getInstalledApplications(0).filter { it.packageName != ownPackageName }
        val flags = applications.associate { it.packageName to it.flags }
        val loader = AppCatalogLoader(object : AppCatalogLoader.Source<ApplicationInfo, Drawable, Intent> {
            override fun installedApplications(): List<ApplicationInfo> = applications

            override fun packageName(application: ApplicationInfo): String = application.packageName

            override fun launchIntent(application: ApplicationInfo): Intent? =
                manager.getLeanbackLaunchIntentForPackage(application.packageName)
                    ?: manager.getLaunchIntentForPackage(application.packageName)

            override fun label(application: ApplicationInfo): String =
                manager.getApplicationLabel(application).toString()

            override fun icon(application: ApplicationInfo): Drawable =
                manager.getApplicationIcon(application)
        })
        // Visible artwork is requested separately; do not decode app icons here.
        return loader.load(includeIcons = false).map { entry ->
            if (Thread.currentThread().isInterrupted) throw InterruptedException("App catalog request was cancelled")
            val system = ((flags[entry.packageName] ?: 0) and
                (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
            val infoOnly = entry.launchIntent.action == Intent.ACTION_MAIN &&
                entry.launchIntent.hasCategory(Intent.CATEGORY_INFO) &&
                !entry.launchIntent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
                !entry.launchIntent.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            val normal = if (AppCatalogPresentationPolicy.shouldProbe(system, infoOnly)) {
                try {
                    listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER).any { category ->
                        manager.queryIntentActivities(Intent(Intent.ACTION_MAIN)
                            .addCategory(category).setPackage(entry.packageName), 0).isNotEmpty()
                    }
                } catch (error: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw error
                } catch (_: Exception) {
                    null
                }
            } else null
            App(entry.label, entry.packageName, entry.launchIntent,
                AppCatalogPresentationPolicy.ordinaryVisible(system, infoOnly, normal))
        }
    }

    /**
     * Return null for an abandoned screen. Keep the two cancellation boundaries
     * per package and the completion notification even on cancellation/failure.
     */
    fun readTableMetadata(
        packageIds: List<String>,
        obsolete: () -> Boolean,
        beforeRead: (String) -> Unit = {},
        afterScan: () -> Unit = {}
    ): Map<String, Metadata>? {
        val metadata = linkedMapOf<String, Metadata>()
        try {
            for (packageId in packageIds) {
                if (obsolete()) return null
                beforeRead(packageId)
                if (obsolete()) return null
                val info = try {
                    manager.getPackageInfo(packageId, 0)
                } catch (_: Exception) {
                    null
                }
                val paths = info?.applicationInfo?.let { application ->
                    listOfNotNull(application.sourceDir) + (application.splitSourceDirs?.toList() ?: emptyList())
                }.orEmpty().distinct()
                val size = paths.sumOf { path ->
                    try { File(path).length().coerceAtLeast(0L) } catch (_: Exception) { 0L }
                }
                metadata[packageId] = Metadata(info?.firstInstallTime ?: 0L, size)
            }
        } finally {
            afterScan()
        }
        return metadata
    }
}
