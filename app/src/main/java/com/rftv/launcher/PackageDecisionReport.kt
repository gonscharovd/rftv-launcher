package com.rftv.launcher

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import android.os.Environment
import android.system.Os
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.Writer

/** A snapshot of the completed manual scan, never an input to an operation. */
internal class PackageDecisionReport(
    val rows: List<DecisionTrace>,
    private val sdk: Int,
    private val catalogueRevision: String?,
    val channelReady: Boolean,
    private val launcherBuild: LauncherBuild? = null
) {
    data class LauncherBuild(val name: String, val code: Long) {
        init { require(name.matches(Regex("[0-9A-Za-z._-]{1,48}")) && code > 0) }
    }
    companion object {
        const val FILE_NAME = "rftv-package-decisions-v1.jsonl"
        const val SCHEMA = 1
        const val POLICY = "scoped-reboot-evidence-v2"

        fun buildIdentity(info: PackageInfo?): LauncherBuild? = info?.let {
            val name = it.versionName ?: return@let null
            val code = if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong()
            runCatching { LauncherBuild(name, code) }.getOrNull()
        }
    }

    /** Visible diagnostic context; no device serial, app IDs or journal contents. */
    fun visibleContext(): String {
        val revision = catalogueRevision?.takeIf { it.matches(Regex("[0-9a-f]{40}")) }?.take(7)
        val database = revision?.let { "База CleanYourTV: $it" } ?: "База CleanYourTV: версия неизвестна"
        val version = launcherBuild?.let { "RFTV ${it.name} (${it.code})" } ?: "RFTV: версия неизвестна"
        return "$version\n$database · Android API $sdk\n" +
            if (channelReady) "Доступ для очистки: получен" else "Доступ для очистки: только просмотр"
    }

    // Explicit allowlist. No app labels, system properties, exception text, raw UIDs or journal data.
    fun write(out: Writer) {
        val ids = rows.mapTo(hashSetOf()) { it.packageId }
        require(ids.size == rows.size)
        val header = JSONObject()
            .put("schema", SCHEMA).put("policy", POLICY).put("sdk", sdk)
            .put("catalogue", catalogueRevision ?: JSONObject.NULL)
            .put("channelReady", channelReady).put("count", rows.size)
        // Both fields describe our own installed APK, never any other app or device.
        launcherBuild?.let { header.put("launcherVersion", it.name).put("launcherVersionCode", it.code) }
        out.append(header.toString()).append('\n')
        for (row in rows.sortedBy { it.packageId }) {
            val checks = JSONArray()
            for (code in row.codes) {
                val entry = JSONObject().put("stage", code.source.stage)
                    .put("source", code.source.name).put("code", code.name)
                val clients = row.clients[code]?.filter { it in ids }?.sorted()
                if (!clients.isNullOrEmpty()) entry.put("clients", JSONArray(clients))
                row.platformPermissions[code]?.let { entry.put("platformPermissions", JSONArray(it.sorted())) }
                checks.put(entry)
            }
            val donors = JSONArray()
            for (donor in row.donors) {
                donors.put(JSONObject().put("profile", donor.profile)
                    .put("basis", donor.basis.name).put("strength", donor.strength.name)
                    .put("overlap", donor.overlap).put("total", donor.total)
                    .put("vendorMatches", donor.vendorMatches ?: JSONObject.NULL))
            }
            out.append(JSONObject()
                .put("id", row.packageId).put("mode", row.mode.name)
                .put("setting", row.setting ?: JSONObject.NULL).put("status", row.status.name)
                .put("checked", row.checked).put("individualWarning", row.individualWarning)
                .put("canDisable", row.canDisable).put("canEnable", row.canEnable)
                .put("canRestore", row.canRestore).put("checks", checks).put("donors", donors)
                .put("riskProfile", row.riskProfile ?: JSONObject.NULL)
                .put("keepProfile", row.keepProfile ?: JSONObject.NULL)
                .put("reviewRequirements", JSONArray(row.reviewRequirements())).toString()).append('\n')
        }
    }

    /** Called on the serial TV Manager worker after explicit consent. No external intents. */
    fun save(context: Context) {
        val dir = checkNotNull(context.getExternalFilesDir(null))
        check(Environment.isExternalStorageEmulated(dir))
        val tmp = File.createTempFile("rftv-report-", ".tmp", dir)
        try {
            tmp.bufferedWriter(Charsets.UTF_8).use { write(it) }
            Os.rename(tmp.absolutePath, File(dir, FILE_NAME).absolutePath)
        } finally {
            tmp.delete()
        }
    }
}
