package com.rftv.launcher

import android.content.Context
import java.util.UUID

internal enum class OtaInstallState { SUBMITTED, CONFIRMATION, CONFIRMATION_UNAVAILABLE, SUCCEEDED, FAILED, ABORTED }
internal enum class OtaSessionPresence { PRESENT, ABSENT, UNKNOWN }

internal data class OtaInstallReceipt(
    val sessionId: Int,
    val nonce: String,
    val tag: String,
    val state: OtaInstallState
) {
    val callbackAction: String get() = "com.rftv.launcher.OTA_RESULT.$nonce"

    fun transition(id: Int, action: String?, next: OtaInstallState): OtaInstallReceipt? {
        if (id != sessionId || action != callbackAction) return null
        if (state in setOf(OtaInstallState.SUCCEEDED, OtaInstallState.FAILED, OtaInstallState.ABORTED)) return null
        if (next == state || next == OtaInstallState.SUBMITTED) return null
        if (next == OtaInstallState.CONFIRMATION && state != OtaInstallState.SUBMITTED) return null
        if (next == OtaInstallState.CONFIRMATION_UNAVAILABLE && state != OtaInstallState.CONFIRMATION) return null
        return copy(state = next)
    }

    fun presentation(installed: String, presence: OtaSessionPresence): OtaInstallPresentation {
        val installedConfirmed = runCatching { ReleaseVersionPolicy.compare(tag, installed) <= 0 }.getOrDefault(false)
        if (installedConfirmed && presence == OtaSessionPresence.ABSENT) return OtaInstallPresentation("Установлена версия $installed", false, false)
        val blocked = presence != OtaSessionPresence.ABSENT
        val message = when (state) {
            OtaInstallState.FAILED -> "Системный установщик не завершил обновление."
            OtaInstallState.ABORTED -> "Установка обновления прервана."
            OtaInstallState.CONFIRMATION_UNAVAILABLE -> "Не удалось открыть системное подтверждение установки."
            OtaInstallState.CONFIRMATION -> if (blocked) "Ожидаем подтверждение установки на телевизоре." else "Установка не подтверждена."
            OtaInstallState.SUBMITTED, OtaInstallState.SUCCEEDED -> if (blocked) "Проверяем результат установки." else "Результат установки не подтверждён."
        }
        val suffix = if (presence == OtaSessionPresence.UNKNOWN) " Не удалось проверить состояние установщика."
            else if (blocked) " Дождись завершения и проверь обновления ещё раз." else " Можно повторить проверку и загрузку."
        return OtaInstallPresentation(message + suffix, blocked, !blocked)
    }
}

internal data class OtaInstallPresentation(val message: String, val blocksRetry: Boolean, val canRetry: Boolean)

/** One recent install receipt, private to this app, never a grant to install another APK. */
internal class OtaInstallReceiptStore(context: Context, preferencesName: String = "rftv_ota_install_receipt") {
    private val appContext = context.applicationContext
    val preferences = appContext.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    fun read(): OtaInstallReceipt? = synchronized(lock) {
        runCatching {
            val id = preferences.getInt("session", -1)
            val nonce = preferences.getString("nonce", null) ?: return@synchronized null
            val tag = preferences.getString("tag", null) ?: return@synchronized null
            val state = OtaInstallState.valueOf(preferences.getString("state", "") ?: "")
            if (id < 0 || nonce.isBlank() || tag.isBlank()) null else OtaInstallReceipt(id, nonce, tag, state)
        }.getOrNull()
    }

    fun begin(sessionId: Int, tag: String): OtaInstallReceipt = synchronized(lock) {
        read()?.let { previous ->
            check(appContext.packageManager.packageInstaller.getSessionInfo(previous.sessionId) == null) {
                "Предыдущая установка ещё не завершена"
            }
        }
        val receipt = OtaInstallReceipt(sessionId, UUID.randomUUID().toString(), tag, OtaInstallState.SUBMITTED)
        check(write(receipt)) { "Не удалось сохранить состояние установки" }
        receipt
    }

    fun transition(sessionId: Int, action: String?, next: OtaInstallState): Boolean = synchronized(lock) {
        val updated = read()?.transition(sessionId, action, next) ?: return@synchronized false
        write(updated)
    }

    private fun write(receipt: OtaInstallReceipt): Boolean =
        preferences.edit().putInt("session", receipt.sessionId).putString("nonce", receipt.nonce)
            .putString("tag", receipt.tag).putString("state", receipt.state.name).commit()

    private companion object { val lock = Any() }
}
