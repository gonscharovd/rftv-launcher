package com.rftv.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Durable before/after snapshots for package changes performed by RFTV.
 * Writes are synchronous by design: a change must never start before its
 * original state has been committed and read back successfully.
 */
internal class TvManagerOperationStore(context: Context) {
    data class Snapshot(
        val operationId: String,
        val packageName: String,
        val userId: Int,
        val originalEnabledSetting: Int,
        val applicationEnabled: Boolean,
        val originalHidden: Boolean,
        val provider: String,
        val deviceFingerprint: String,
        val createdAt: Long
    )

    data class JournalEntry(
        val operationId: String,
        val packageName: String,
        val action: String,
        val beforeState: Int?,
        val afterState: Int?,
        val provider: String,
        val timestamp: Long,
        val result: String
    )

    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME, Context.MODE_PRIVATE
    )

    @Synchronized
    fun saveSnapshotBeforeChange(snapshot: Snapshot): Boolean {
        if (!PACKAGE_NAME.matches(snapshot.packageName) ||
            snapshot.operationId.isBlank() ||
            snapshot.userId != 0 ||
            snapshot.originalEnabledSetting !in 0..4 ||
            snapshot.provider.isBlank() ||
            snapshot.deviceFingerprint.isBlank()
        ) return false
        val active = readSnapshots()
        validateSnapshots(active)
        validateJournal(readJournal())
        if (active.has(snapshot.packageName)) return false
        active.put(snapshot.packageName, snapshot.toJson())
        val entry = JournalEntry(
            snapshot.operationId, snapshot.packageName, "SNAPSHOT_SAVED",
            snapshot.originalEnabledSetting, snapshot.originalEnabledSetting,
            snapshot.provider, snapshot.createdAt, "Исходное состояние сохранено"
        )
        val journal = appendJournal(readJournal(), entry)
        if (!preferences.edit()
                .putString(KEY_ACTIVE, active.toString())
                .putString(KEY_JOURNAL, journal.toString())
                .commit()) return false
        val stored = readSnapshots().optJSONObject(snapshot.packageName) ?: return false
        return stored.optString("operationId") == snapshot.operationId &&
            stored.optString("packageName") == snapshot.packageName &&
            stored.optInt("userId", -1) == snapshot.userId &&
            stored.optInt("originalEnabledSetting", Int.MIN_VALUE) == snapshot.originalEnabledSetting &&
            stored.optBoolean("applicationEnabled", !snapshot.applicationEnabled) == snapshot.applicationEnabled &&
            stored.optBoolean("originalHidden", !snapshot.originalHidden) == snapshot.originalHidden &&
            stored.optString("provider") == snapshot.provider &&
            stored.optString("deviceFingerprint") == snapshot.deviceFingerprint &&
            stored.optLong("createdAt", Long.MIN_VALUE) == snapshot.createdAt
    }

    @Synchronized
    fun integrityVerified(): Boolean {
        val snapshotsValid = runCatching { validateSnapshots(readSnapshots()) }.isSuccess
        val journalValid = runCatching { validateJournal(readJournal()) }.isSuccess
        return TvManagerStoreIntegrityPolicy.canMutate(snapshotsValid, journalValid)
    }

    @Synchronized
    fun activeSnapshots(): List<Snapshot> {
        val active = readSnapshots()
        validateSnapshots(active)
        return active.keys().asSequence().map { key ->
            val json = active.optJSONObject(key)
                ?: throw IllegalStateException("Повреждён snapshot пакета: " + key)
            val snapshot = json.toSnapshot()
            check(snapshot.packageName == key && snapshot.isValid()) {
                "Некорректный snapshot пакета: " + key
            }
            snapshot
        }.toList()
    }

    @Synchronized
    fun activeSnapshot(packageName: String): Snapshot? {
        val active = readSnapshots()
        validateSnapshots(active)
        val json = active.optJSONObject(packageName) ?: return null
        return json.toSnapshot().also {
            check(it.packageName == packageName && it.isValid()) {
                "Некорректный snapshot пакета: " + packageName
            }
        }
    }

    @Synchronized
    fun recordApplied(snapshot: Snapshot, resultingEnabledSetting: Int, verified: Boolean): Boolean {
        if (!verified) return appendEvent(snapshot, "DISABLE_FAILED", null, "Состояние отключения не подтверждено")
        return appendEvent(snapshot, "DISABLED", resultingEnabledSetting, "Отключение подтверждено")
    }

    @Synchronized
    fun recordFailure(snapshot: Snapshot, message: String): Boolean =
        appendEvent(snapshot, "DISABLE_FAILED", null, message)

    @Synchronized
    fun recordRestored(snapshot: Snapshot, resultingEnabledSetting: Int, verified: Boolean): Boolean {
        if (!verified) return appendEvent(snapshot, "RESTORE_FAILED", resultingEnabledSetting, "Исходное состояние не подтверждено")
        val active = readSnapshots()
        val stored = active.optJSONObject(snapshot.packageName) ?: return false
        if (stored.optString("operationId") != snapshot.operationId) return false
        active.remove(snapshot.packageName)
        val journal = appendJournal(
            readJournal(),
            JournalEntry(
                snapshot.operationId, snapshot.packageName, "RESTORED",
                null, resultingEnabledSetting, snapshot.provider,
                System.currentTimeMillis(), "Исходное состояние восстановлено"
            )
        )
        return preferences.edit()
            .putString(KEY_ACTIVE, active.toString())
            .putString(KEY_JOURNAL, journal.toString())
            .commit()
    }

    @Synchronized
    fun recordRollback(snapshot: Snapshot, restored: Boolean, details: String): Boolean =
        appendEvent(
            snapshot,
            if (restored) "ROLLBACK_RESTORED" else "ROLLBACK_FAILED",
            if (restored) snapshot.originalEnabledSetting else null,
            details
        )

    @Synchronized
    fun journal(): List<JournalEntry> {
        val entries = readJournal()
        validateJournal(entries)
        return (0 until entries.length()).map { index ->
            val json = entries.optJSONObject(index)
                ?: throw IllegalStateException("Повреждена запись журнала: " + index)
            json.toJournalEntry().also {
                check(it.isValid()) { "Некорректная запись журнала: " + index }
            }
        }.asReversed()
    }

    private fun appendEvent(
        snapshot: Snapshot,
        action: String,
        afterState: Int?,
        result: String
    ): Boolean {
        val journal = appendJournal(
            readJournal(),
            JournalEntry(
                snapshot.operationId, snapshot.packageName, action,
                snapshot.originalEnabledSetting, afterState, snapshot.provider,
                System.currentTimeMillis(), result
            )
        )
        return preferences.edit().putString(KEY_JOURNAL, journal.toString()).commit()
    }

    private fun appendJournal(journal: JSONArray, entry: JournalEntry): JSONArray {
        journal.put(entry.toJson())
        while (journal.length() > MAX_JOURNAL_ENTRIES) journal.remove(0)
        return journal
    }

    private fun readSnapshots(): JSONObject {
        val raw = preferences.getString(KEY_ACTIVE, "{}") ?: "{}"
        val parsed = try {
            JSONObject(raw)
        } catch (error: Exception) {
            throw IllegalStateException("Хранилище исходных состояний повреждено; операции заблокированы.", error)
        }
        validateSnapshots(parsed)
        return parsed
    }

    private fun readJournal(): JSONArray {
        val raw = preferences.getString(KEY_JOURNAL, "[]") ?: "[]"
        val parsed = try {
            JSONArray(raw)
        } catch (error: Exception) {
            throw IllegalStateException("Журнал операций повреждён; операции заблокированы.", error)
        }
        validateJournal(parsed)
        return parsed
    }

    private fun validateSnapshots(active: JSONObject) {
        val keys = active.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val json = active.optJSONObject(key)
                ?: throw IllegalStateException("Повреждён snapshot пакета: " + key)
            val snapshot = json.toSnapshot()
            check(snapshot.packageName == key && snapshot.isValid()) {
                "Некорректный snapshot пакета: " + key
            }
        }
    }

    private fun validateJournal(entries: JSONArray) {
        for (index in 0 until entries.length()) {
            val json = entries.optJSONObject(index)
                ?: throw IllegalStateException("Повреждена запись журнала: " + index)
            check(json.toJournalEntry().isValid()) { "Некорректная запись журнала: " + index }
        }
    }

    private fun JournalEntry.isValid(): Boolean =
        operationId.isNotBlank() &&
            PACKAGE_NAME.matches(packageName) &&
            action.isNotBlank() &&
            (beforeState == null || beforeState in 0..4) &&
            (afterState == null || afterState in 0..4) &&
            provider.isNotBlank() &&
            timestamp > 0L &&
            result.isNotBlank()

    private fun Snapshot.toJson() = JSONObject().apply {
        put("operationId", operationId)
        put("packageName", packageName)
        put("userId", userId)
        put("originalEnabledSetting", originalEnabledSetting)
        put("applicationEnabled", applicationEnabled)
        put("originalHidden", originalHidden)
        put("provider", provider)
        put("deviceFingerprint", deviceFingerprint)
        put("createdAt", createdAt)
    }

    private fun Snapshot.isValid(): Boolean =
        PACKAGE_NAME.matches(packageName) &&
            operationId.isNotBlank() &&
            userId == 0 &&
            originalEnabledSetting in 0..4 &&
            provider.isNotBlank() &&
            deviceFingerprint.isNotBlank() &&
            createdAt > 0L

    private fun JSONObject.toSnapshot() = Snapshot(
        operationId = optString("operationId"),
        packageName = optString("packageName"),
        userId = optInt("userId", -1),
        originalEnabledSetting = optInt("originalEnabledSetting", Int.MIN_VALUE),
        applicationEnabled = optBoolean("applicationEnabled", true),
        originalHidden = optBoolean("originalHidden", false),
        provider = optString("provider"),
        deviceFingerprint = optString("deviceFingerprint"),
        createdAt = optLong("createdAt", 0L)
    )

    private fun JournalEntry.toJson() = JSONObject().apply {
        put("operationId", operationId)
        put("packageName", packageName)
        put("action", action)
        if (beforeState == null) put("beforeState", JSONObject.NULL) else put("beforeState", beforeState)
        if (afterState == null) put("afterState", JSONObject.NULL) else put("afterState", afterState)
        put("provider", provider)
        put("timestamp", timestamp)
        put("result", result)
    }

    private fun JSONObject.toJournalEntry() = JournalEntry(
        operationId = optString("operationId"),
        packageName = optString("packageName"),
        action = optString("action"),
        beforeState = if (isNull("beforeState")) null else optInt("beforeState"),
        afterState = if (isNull("afterState")) null else optInt("afterState"),
        provider = optString("provider"),
        timestamp = optLong("timestamp"),
        result = optString("result")
    )

    companion object {
        private const val PREFERENCES_NAME = "rftv_tv_manager_operations"
        private const val KEY_ACTIVE = "active_snapshots"
        private const val KEY_JOURNAL = "operation_journal"
        private const val MAX_JOURNAL_ENTRIES = 500
        private val PACKAGE_NAME = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

        fun newOperationId(): String = UUID.randomUUID().toString()
    }
}
