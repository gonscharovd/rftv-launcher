package com.rftv.launcher

import java.util.Locale

internal data class AppCatalogEntry<I, L>(
    val label: String,
    val packageName: String,
    val icon: I?,
    val launchIntent: L
)

internal class AppCatalogLoader<A, I, L>(
    private val source: Source<A, I, L>
) {
    interface Source<A, I, L> {
        fun installedApplications(): List<A>
        fun packageName(application: A): String
        fun launchIntent(application: A): L?
        fun label(application: A): String
        fun icon(application: A): I?
    }

    fun load(includeIcons: Boolean = true): List<AppCatalogEntry<I, L>> {
        val result = ArrayList<AppCatalogEntry<I, L>>()
        for (application in source.installedApplications()) {
            if (Thread.currentThread().isInterrupted) {
                throw InterruptedException("App catalog request was cancelled")
            }

            val packageName = try {
                source.packageName(application).takeIf { it.isNotBlank() }
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw error
            } catch (_: Exception) {
                null
            } ?: continue

            val launchIntent = try {
                source.launchIntent(application)
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw error
            } catch (_: Exception) {
                null
            } ?: continue

            val label = try {
                source.label(application).takeIf { it.isNotBlank() } ?: packageName
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw error
            } catch (_: Exception) {
                packageName
            }
            val icon = if (!includeIcons) null else try {
                source.icon(application)
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw error
            } catch (_: Exception) {
                null
            }

            result += AppCatalogEntry(label, packageName, icon, launchIntent)
        }
        return result.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }
}
