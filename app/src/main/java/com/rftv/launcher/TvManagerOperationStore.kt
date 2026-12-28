package com.rftv.launcher

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Durable before/after snapshots for package changes performed by RFTV.
 *
 * Authenticated records are MACed with a non-exportable Android Keystore key.
 * Pre-MAC records remain recoverable through a deliberately restricted,
 * restore-only compatibility path; they can never authorize a new mutation.
 */
internal class TvManagerOperationStore(context: Context) {
    enum class IntegrityStatus { VERIFIED, LEGACY_RESTORE_ONLY, INVALID }

    data class Snapshot(
        val operationId: String,
        val packageName: String,
        val userId: Int,
        val originalEnabledSetting: Int,
        val applicationEnabled: Boolean,
        val originalHidden: Boolean,
        val provider: String,
        val deviceFingerprint: String,
        val createdAt: Long,
        val firstInstallTime: Long = 0L,
        val signingCertificateSha256: String = "",
        val enableRollback: Boolean = false
    ) {
        fun hasPackageIdentity(): Boolean =
            firstInstallTime > 0L && SIGNATURE_DIGEST.matches(signingCertificateSha256)

        companion object {
            private val SIGNATURE_DIGEST = Regex("[0-9a-f]{64}")
        }
    }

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
        if (integrityStatus() != IntegrityStatus.VERIFIED ||
            !PACKAGE_NAME.matches(snapshot.packageName) ||
            snapshot.operationId.isBlank() ||
            snapshot.userId != 0 ||
            snapshot.originalEnabledSetting !in 0..4 ||
            (snapshot.enableRollback && !PackageOperationPolicy.canEnableState(snapshot.originalEnabledSetting)) ||
            snapshot.provider.isBlank() ||
            snapshot.deviceFingerprint.isBlank() ||
            !snapshot.hasPackageIdentity()
        ) return false

        val active = readSnapshots()
        if (active.has(snapshot.packageName)) return false
        active.put(snapshot.packageName, snapshot.toJson())
        val journal = appendJournal(
            readJournal(),
            JournalEntry(
                snapshot.operationId, snapshot.packageName, if (snapshot.enableRollback) "ENABLE_BEFORE" else "SNAPSHOT_SAVED",
                snapshot.originalEnabledSetting, snapshot.originalEnabledSetting,
                snapshot.provider, snapshot.createdAt, "Исходное состояние сохранено"
            )
        )
        return writeAuthenticated(active, journal)
    }

    @Synchronized
    fun integrityStatus(): IntegrityStatus = try {
        readIntegrityStatus()
    } catch (error: Exception) {
        // A corrupt preference type or inaccessible OEM storage must fail closed,
        // not escape the manager's worker thread and terminate the launcher.
        android.util.Log.e("RFTVManager", "Unable to verify operation store", error)
        IntegrityStatus.INVALID
    }

    private fun readIntegrityStatus(): IntegrityStatus {
        val activeRaw = preferences.getString(KEY_ACTIVE, "{}") ?: "{}"
        val journalRaw = preferences.getString(KEY_JOURNAL, "[]") ?: "[]"
        val activeMac = preferences.getString(KEY_ACTIVE_MAC, null)
        val journalMac = preferences.getString(KEY_JOURNAL_MAC, null)

        val active = runCatching { JSONObject(activeRaw).also(::validateSnapshots) }.getOrNull()
            ?: return IntegrityStatus.INVALID
        val journal = runCatching { JSONArray(journalRaw).also(::validateJournal) }.getOrNull()
            ?: return IntegrityStatus.INVALID

        if (activeMac == null && journalMac == null) {
            // An empty/fully-restored legacy store can be safely enrolled now.
            if (active.length() == 0) {
                return if (writeAuthenticated(active, journal)) {
                    IntegrityStatus.VERIFIED
                } else {
                    IntegrityStatus.INVALID
                }
            }
            return IntegrityStatus.LEGACY_RESTORE_ONLY
        }
        if (activeMac.isNullOrBlank() || journalMac.isNullOrBlank()) {
            return IntegrityStatus.INVALID
        }

        val key = loadMacKey(createIfMissing = false) ?: return IntegrityStatus.INVALID
        val valid = TvManagerStoreIntegrityPolicy.canMutate(
            { TvManagerStoreMac.verify(activeRaw, activeMac, key) },
            { TvManagerStoreMac.verify(journalRaw, journalMac, key) })
        return if (valid) IntegrityStatus.VERIFIED else IntegrityStatus.INVALID
    }

    @Synchronized
    fun integrityVerified(): Boolean = integrityStatus() == IntegrityStatus.VERIFIED

    /**
     * Legacy records predate authentication. They may only be used to undo an
     * existing RFTV disable; they never authorize a new disable or hide action.
     */
    @Synchronized
    fun hasLegacySnapshot(packageName: String): Boolean {
        if (integrityStatus() != IntegrityStatus.LEGACY_RESTORE_ONLY) return false
        val snapshot = runCatching { activeSnapshot(packageName) }.getOrNull() ?: return false
        return readJournal().let { journal ->
            (0 until journal.length()).any { index ->
                val entry = journal.optJSONObject(index) ?: return@any false
                entry.optString("operationId") == snapshot.operationId &&
                    entry.optString("packageName") == packageName &&
                    entry.optString("action") == "SNAPSHOT_SAVED" &&
                    entry.optInt("beforeState", Int.MIN_VALUE) == snapshot.originalEnabledSetting
            }
        }
    }

    @Synchronized
    fun canRestoreLegacySnapshot(packageName: String): Boolean {
        if (!hasLegacySnapshot(packageName)) return false
        val snapshot = activeSnapshot(packageName) ?: return false
        val restoreEvidence = setOf("DISABLED", "ROLLBACK_FAILED", "RESTORE_FAILED")
        return readJournal().let { journal ->
            (0 until journal.length()).any { index ->
                val entry = journal.optJSONObject(index) ?: return@any false
                val action = entry.optString("action")
                entry.optString("operationId") == snapshot.operationId &&
                    entry.optString("packageName") == packageName &&
                    action in restoreEvidence &&
                    entry.optInt("beforeState", Int.MIN_VALUE) == snapshot.originalEnabledSetting &&
                    (action != "DISABLED" ||
                        entry.optInt("afterState", Int.MIN_VALUE) ==
                        PackageOperationPolicy.EnabledSetting.DISABLED_USER.value)
            }
        }
    }

    /** A settings-only recovery exception needs affirmative, authenticated disable evidence. */
    @Synchronized
    fun hasVerifiedDisableEvidence(snapshot: Snapshot): Boolean = try {
        integrityStatus() == IntegrityStatus.VERIFIED &&
            activeSnapshot(snapshot.packageName) == snapshot &&
            !snapshot.enableRollback &&
            journal().firstOrNull {
                it.operationId == snapshot.operationId && it.packageName == snapshot.packageName &&
                    it.action in setOf("DISABLED", "RESTORED", "ROLLBACK_RESTORED", "ENABLE_ROLLED_BACK")
            }?.let {
                it.action == "DISABLED" && it.beforeState == snapshot.originalEnabledSetting &&
                    it.afterState == PackageOperationPolicy.EnabledSetting.DISABLED_USER.value &&
                    it.provider == snapshot.provider && it.timestamp >= snapshot.createdAt
            } == true
    } catch (_: Exception) {
        false
    }

    @Synchronized
    fun hasLegacyActiveSnapshots(): Boolean =
        integrityStatus() == IntegrityStatus.LEGACY_RESTORE_ONLY &&
            runCatching { readSnapshots().length() > 0 }.getOrDefault(false)

    @Synchronized
    fun activeSnapshots(): List<Snapshot> {
        val active = readSnapshots()
        return active.keys().asSequence().map { key ->
            val json = active.optJSONObject(key)
                ?: throw IllegalStateException("Повреждён snapshot пакета: " + key)
            json.toSnapshot().also {
                check(it.packageName == key && it.isValid()) {
                    "Некорректный snapshot пакета: " + key
                }
            }
        }.toList()
    }

    @Synchronized
    fun activeSnapshot(packageName: String): Snapshot? {
        val json = readSnapshots().optJSONObject(packageName) ?: return null
        return json.toSnapshot().also {
            check(it.packageName == packageName && it.isValid()) {
                "Некорректный snapshot пакета: " + packageName
            }
        }
    }

    @Synchronized
    fun finishEnable(snapshot: Snapshot, enabled: Boolean): Boolean {
        if (integrityStatus() != IntegrityStatus.VERIFIED || !snapshot.enableRollback) return false
        val active = readSnapshots()
        if (active.optJSONObject(snapshot.packageName)?.toSnapshot() != snapshot) return false
        active.remove(snapshot.packageName)
        val journal = appendJournal(readJournal(), JournalEntry(
            snapshot.operationId, snapshot.packageName, if (enabled) "ENABLED" else "ENABLE_ROLLED_BACK",
            snapshot.originalEnabledSetting, if (enabled) 1 else snapshot.originalEnabledSetting,
            snapshot.provider, System.currentTimeMillis(),
            if (enabled) "Включение подтверждено" else "Исходное отключённое состояние подтверждено"
        ))
        return writeAuthenticated(active, journal)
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
    fun reconcileRestored(snapshot: Snapshot, verifyCurrentState: () -> Boolean): Boolean {
        if (integrityStatus() != IntegrityStatus.VERIFIED ||
            !snapshot.hasPackageIdentity() || activeSnapshot(snapshot.packageName) != snapshot ||
            !verifyCurrentState()) return false
        // A failed attempt to enable an already-disabled app can also be
        // reconciled without issuing a command. Keep the correct journal action.
        return if (snapshot.enableRollback) finishEnable(snapshot, enabled = false)
        else recordRestored(snapshot, snapshot.originalEnabledSetting, verified = true)
    }

    @Synchronized
    fun recordRestored(snapshot: Snapshot, resultingEnabledSetting: Int, verified: Boolean): Boolean {
        if (!verified) {
            return appendEvent(
                snapshot, "RESTORE_FAILED", resultingEnabledSetting,
                "Исходное состояние не подтверждено"
            )
        }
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

        return when (integrityStatus()) {
            IntegrityStatus.VERIFIED -> writeAuthenticated(active, journal)
            IntegrityStatus.LEGACY_RESTORE_ONLY -> {
                if (!writeLegacy(active, journal)) return false
                // Only once every legacy active snapshot has been restored do we
                // enroll the informational history into the authenticated store.
                if (active.length() == 0) {
                    writeAuthenticated(active, journal)
                    true
                } else {
                    true
                }
            }
            IntegrityStatus.INVALID -> false
        }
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
        return when (integrityStatus()) {
            IntegrityStatus.VERIFIED -> writeAuthenticated(readSnapshots(), journal)
            IntegrityStatus.LEGACY_RESTORE_ONLY -> writeLegacy(readSnapshots(), journal)
            IntegrityStatus.INVALID -> false
        }
    }

    private fun appendJournal(journal: JSONArray, entry: JournalEntry): JSONArray {
        journal.put(entry.toJson())
        while (journal.length() > MAX_JOURNAL_ENTRIES) journal.remove(0)
        return journal
    }

    private fun readSnapshots(): JSONObject {
        val raw = preferences.getString(KEY_ACTIVE, "{}") ?: "{}"
        return try {
            JSONObject(raw).also(::validateSnapshots)
        } catch (error: Exception) {
            throw IllegalStateException("Хранилище исходных состояний повреждено; операции заблокированы.", error)
        }
    }

    private fun readJournal(): JSONArray {
        val raw = preferences.getString(KEY_JOURNAL, "[]") ?: "[]"
        return try {
            JSONArray(raw).also(::validateJournal)
        } catch (error: Exception) {
            throw IllegalStateException("Журнал операций повреждён; операции заблокированы.", error)
        }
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

    private fun writeAuthenticated(active: JSONObject, journal: JSONArray): Boolean {
        val activeRaw = active.toString()
        val journalRaw = journal.toString()
        val key = loadMacKey(createIfMissing = true) ?: return false
        val activeMac = TvManagerStoreMac.sign(activeRaw, key)
        val journalMac = TvManagerStoreMac.sign(journalRaw, key)
        return preferences.edit()
            .putString(KEY_ACTIVE, activeRaw)
            .putString(KEY_JOURNAL, journalRaw)
            .putString(KEY_ACTIVE_MAC, activeMac)
            .putString(KEY_JOURNAL_MAC, journalMac)
            .commit()
    }

    private fun writeLegacy(active: JSONObject, journal: JSONArray): Boolean =
        preferences.edit()
            .putString(KEY_ACTIVE, active.toString())
            .putString(KEY_JOURNAL, journal.toString())
            .remove(KEY_ACTIVE_MAC)
            .remove(KEY_JOURNAL_MAC)
            .commit()

    private fun loadMacKey(createIfMissing: Boolean): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(MAC_KEY_ALIAS, null) as? SecretKey
        if (existing != null || !createIfMissing) return@runCatching existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                MAC_KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            ).setKeySize(256).setDigests(KeyProperties.DIGEST_SHA256).build()
        )
        generator.generateKey()
    }.getOrNull()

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
        put("firstInstallTime", firstInstallTime)
        put("signingCertificateSha256", signingCertificateSha256)
        if (enableRollback) put("enableRollback", true)
    }

    private fun Snapshot.isValid(): Boolean =
        PACKAGE_NAME.matches(packageName) &&
            operationId.isNotBlank() &&
            userId == 0 &&
            originalEnabledSetting in 0..4 &&
            (!enableRollback || (PackageOperationPolicy.canEnableState(originalEnabledSetting) && !applicationEnabled && hasPackageIdentity())) &&
            provider.isNotBlank() &&
            deviceFingerprint.isNotBlank() &&
            createdAt > 0L &&
            firstInstallTime >= 0L &&
            (signingCertificateSha256.isBlank() || SIGNATURE_DIGEST.matches(signingCertificateSha256))

    private fun JSONObject.toSnapshot() = Snapshot(
        operationId = optString("operationId"),
        packageName = optString("packageName"),
        userId = optInt("userId", -1),
        originalEnabledSetting = optInt("originalEnabledSetting", Int.MIN_VALUE),
        applicationEnabled = optBoolean("applicationEnabled", true),
        originalHidden = optBoolean("originalHidden", false),
        provider = optString("provider"),
        deviceFingerprint = optString("deviceFingerprint"),
        createdAt = optLong("createdAt", 0L),
        firstInstallTime = optLong("firstInstallTime", 0L),
        signingCertificateSha256 = optString("signingCertificateSha256"),
        enableRollback = optBoolean("enableRollback", false)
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
        private const val KEY_ACTIVE_MAC = "active_snapshots_hmac"
        private const val KEY_JOURNAL_MAC = "operation_journal_hmac"
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val MAC_KEY_ALIAS = "rftv.tvmanager.store.hmac.v1"
        private const val MAX_JOURNAL_ENTRIES = 500
        private val PACKAGE_NAME = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")
        private val SIGNATURE_DIGEST = Regex("[0-9a-f]{64}")

        fun newOperationId(): String = UUID.randomUUID().toString()
    }
}
