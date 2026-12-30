package com.rftv.launcher

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.provider.Settings
import android.widget.ProgressBar
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Owns an Activity's update lifecycle, serial work, pending permission state and
 * the bound About screen. Artifact trust checks stay in OtaArtifactRepository.
 * The host supplies navigation visibility and refresh only.
 */
internal class OtaUpdateCoordinator(
    private val activity: Activity,
    private val prefs: SharedPreferences,
    private val handler: Handler,
    private val isAlive: () -> Boolean,
    private val isAboutVisible: () -> Boolean,
    private val isSettingsVisible: () -> Boolean,
    private val refreshSettings: () -> Unit,
    private val otaArtifactRepository: OtaArtifactRepository = OtaArtifactRepository(),
    private val otaApk: File = File(activity.filesDir, "rftv-update.apk")
) {
    private val packageManager get() = activity.packageManager
    private val packageName get() = activity.packageName
    private val filesDir get() = activity.filesDir
    private val applicationContext get() = activity.applicationContext

    private val otaExecutor = Executors.newSingleThreadExecutor()
    @Volatile internal var beforeOtaReleaseLookupForTest: (() -> Unit)? = null
    private var otaCheckFuture: Future<*>? = null
    private var otaReleaseFuture: Future<*>? = null
    private var otaDownloadFuture: Future<*>? = null
    private var otaStatusView: TextView? = null
    private var otaUpdateButtonView: TextView? = null
    private var otaProgressView: android.widget.ProgressBar? = null
    private var otaStatus = "Обновления ещё не проверялись"
    private var otaProgress = 0
    private var otaInProgress = false
    private var otaInstallerPreparationInProgress = false
    private var otaCheckInProgress = false

    private val installReceipts = OtaInstallReceiptStore(applicationContext)
    private val receiptListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "state" || key == "nonce") postOtaCallback { refreshInstallReceipt() }
    }

    init { installReceipts.preferences.registerOnSharedPreferenceChangeListener(receiptListener) }

    private fun receiptPresentation(): OtaInstallPresentation? {
        val receipt = installReceipts.read() ?: return null
        val installed = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
        val presence = try {
            if (packageManager.packageInstaller.getSessionInfo(receipt.sessionId) == null)
                OtaSessionPresence.ABSENT else OtaSessionPresence.PRESENT
        } catch (_: Exception) { OtaSessionPresence.UNKNOWN }
        return receipt.presentation(installed, presence)
    }

    private fun refreshInstallReceipt() {
        if (otaCheckInProgress || otaInProgress || otaInstallerPreparationInProgress) return
        val summary = receiptPresentation() ?: return
        otaStatus = summary.message
        otaStatusView?.text = otaStatus
        otaUpdateButtonView?.apply {
            isEnabled = summary.canRetry
            alpha = if (isEnabled) 1f else 0.55f
            text = if (summary.canRetry) "Повторить обновление" else "Скачать и установить обновление"
        }
    }

    private fun installerBlocksRetry(): Boolean {
        if (receiptPresentation()?.blocksRetry != true) return false
        refreshInstallReceipt()
        return true
    }

    private fun priorReceiptMessage(message: String): String {
        val receipt = receiptPresentation() ?: return message
        return if (receipt.canRetry || receipt.blocksRetry) receipt.message + "\n" + message else message
    }

    val status: String get() = otaStatus
    val progress: Int get() = otaProgress

    fun bind(status: TextView, updateButton: TextView, progress: ProgressBar) {
        otaStatusView = status
        otaUpdateButtonView = updateButton
        otaProgressView = progress
        refreshInstallReceipt()
    }

    fun clearBindings() {
        otaStatusView = null
        otaUpdateButtonView = null
        otaProgressView = null
    }

    fun resumePendingInstall() {
        refreshInstallReceipt()
        if (prefs.getBoolean("ota_install_pending_permission", false)) {
            val identity = runCatching {
                OtaArtifactIdentity(
                    prefs.getString("ota_pending_tag", "").orEmpty(),
                    prefs.getString("ota_pending_sha256", "").orEmpty(),
                    prefs.getLong("ota_pending_size", 0L)
                )
            }.getOrNull()
            clearPendingOtaPermission()
            if (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()) {
                if (identity != null && pendingOtaApk().isFile) {
                    otaStatus = "Разрешение получено · повторно проверяем APK"
                    installOta(pendingOtaApk(), identity)
                } else {
                    otaStatus = "Проверенный APK не найден. Запусти загрузку обновления повторно."
                }
            } else {
                otaStatus = "Разрешение на установку не предоставлено. Обновление отменено."
            }
            otaStatusView?.text = otaStatus
        }
    }

    fun close() {
        installReceipts.preferences.unregisterOnSharedPreferenceChangeListener(receiptListener)
        otaCheckFuture?.cancel(true)
        otaReleaseFuture?.cancel(true)
        otaDownloadFuture?.cancel(true)
        otaCheckFuture = null
        otaReleaseFuture = null
        otaDownloadFuture = null
        otaArtifactRepository.cancelActiveConnection()
        otaStatusView = null
        otaUpdateButtonView = null
        otaProgressView = null
        otaExecutor.shutdownNow()
    }

    private fun postOtaCallback(action: () -> Unit) {
        handler.post {
            if (!isAlive() || activity.isFinishing || activity.isDestroyed) return@post
            action()
        }
    }

    private fun fetchOtaRelease(): OtaArtifactRepository.OtaRelease {
        beforeOtaReleaseLookupForTest?.invoke()
        return otaArtifactRepository.fetchRelease()
    }

    fun checkForUpdates(statusView: TextView, updateButton: TextView) {
        if (otaCheckInProgress || otaInProgress || otaInstallerPreparationInProgress) {
            statusView.text = otaStatus
            updateButton.isEnabled = false
            updateButton.alpha = 0.55f
            return
        }
        otaStatusView = statusView
        otaUpdateButtonView = updateButton
        if (installerBlocksRetry()) return
        otaCheckInProgress = true
        otaStatus = priorReceiptMessage("Проверяем последний стабильный релиз GitHub…")
        statusView.text = otaStatus
        updateButton.isEnabled = false
        updateButton.alpha = 0.55f
        val installedVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
        otaCheckFuture = otaExecutor.submit {
            try {
                val release = fetchOtaRelease()
                val identity = release.identity
                val tag = identity.tag
                val verifiedUrl = release.apkUrl
                val verifiedDigest = identity.sha256
                val releaseUrl = release.releaseUrl
                val notes = release.notes
                val comparison = ReleaseVersionPolicy.compare(tag, installedVersion)
                prefs.edit()
                    .putString("ota_url", verifiedUrl)
                    .putString("ota_sha256", verifiedDigest)
                    .putString("ota_asset_name", "app-release.apk")
                    .putString("ota_release_url", releaseUrl)
                    .putString("ota_tag", tag)
                    .putString("ota_changelog", notes)
                    .apply()
                postOtaCallback {
                    otaCheckInProgress = false
                    otaStatus = priorReceiptMessage(when {
                        comparison > 0 -> "Доступно обновление $tag"
                        comparison == 0 -> "Установлена последняя версия $installedVersion"
                        else -> "Установленная версия $installedVersion новее опубликованной $tag"
                    })
                    if (isAboutVisible()) {
                        (otaStatusView ?: statusView).text = otaStatus
                        val activeButton = otaUpdateButtonView ?: updateButton
                        activeButton.text = if (comparison > 0) "Скачать и установить $tag" else "Обновлений нет"
                        activeButton.isEnabled = comparison > 0
                        activeButton.alpha = if (comparison > 0) 1f else 0.55f
                    }
                }
            } catch (error: Exception) {
                postOtaCallback {
                    otaCheckInProgress = false
                    otaStatus = priorReceiptMessage("Не удалось проверить обновления. ${OtaReleaseLookup.message(error)}")
                    if (isAboutVisible()) {
                        (otaStatusView ?: statusView).text = otaStatus
                        val activeButton = otaUpdateButtonView ?: updateButton
                        activeButton.isEnabled = false
                        activeButton.alpha = 0.55f
                    }
                }
            }
        }
    }
    fun downloadLatestAndInstall(
        statusView: TextView,
        progressView: android.widget.ProgressBar
    ) {
        if (otaCheckInProgress || otaInProgress || otaInstallerPreparationInProgress) return
        otaStatusView = statusView
        otaProgressView = progressView
        if (installerBlocksRetry()) return
        otaUpdateButtonView?.apply { isEnabled = false; alpha = 0.55f }
        otaInProgress = true
        otaProgress = 0
        otaStatus = "Ищем последний стабильный релиз GitHub…"
        statusView.text = otaStatus
        progressView.progress = 0

        otaReleaseFuture = otaExecutor.submit {
            try {
                val release = fetchOtaRelease()
                val identity = release.identity
                val tag = identity.tag
                val verifiedApkUrl = release.apkUrl
                val verifiedDigest = identity.sha256
                val releaseUrl = release.releaseUrl
                val notes = release.notes
                val installed = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                val comparison = ReleaseVersionPolicy.compare(tag, installed)
                if (comparison <= 0) {
                    postOtaCallback {
                        otaInProgress = false
                        otaStatus = if (comparison == 0) "Установлена последняя версия $installed"
                            else "Установленная версия $installed новее опубликованной $tag"
                        otaStatusView?.text = otaStatus
                        otaUpdateButtonView?.apply { isEnabled = false; alpha = 0.55f }
                    }
                    return@submit
                }
                prefs.edit()
                    .putString("ota_url", verifiedApkUrl)
                    .putString("ota_sha256", verifiedDigest)
                    .putString("ota_asset_name", "app-release.apk")
                    .putString("ota_release_url", releaseUrl)
                    .putString("ota_tag", tag)
                    .putString("ota_changelog", notes)
                    .apply()
                postOtaCallback {
                    otaStatus = "Найден стабильный релиз $tag · загружаем APK…"
                    if (isAboutVisible()) {
                        (otaStatusView ?: statusView).text = otaStatus
                    }
                    downloadOta(verifiedApkUrl, identity) { value, message ->
                        otaProgress = value
                        otaStatus = message
                        if (isAboutVisible()) {
                            (otaStatusView ?: statusView).text = message
                            (otaProgressView ?: progressView).progress = value
                        }
                    }
                }
            } catch (error: Exception) {
                postOtaCallback {
                    otaInProgress = false
                    otaStatus = "Не удалось начать обновление. Текущая версия не изменена. ${OtaReleaseLookup.message(error)}"
                    if (isAboutVisible()) {
                        (otaStatusView ?: statusView).text = otaStatus
                        otaUpdateButtonView?.apply {
                            text = "Скачать и установить обновление"
                            isEnabled = false
                            alpha = 0.55f
                        }
                    }
                }
            }
        }
    }
    private fun downloadOta(address: String, identity: OtaArtifactIdentity, update: (Int, String) -> Unit) {
        if (otaDownloadFuture?.isDone == false) {
            update(otaProgress, otaStatus)
            return
        }
        otaStatus = "Загрузка обновления…"
        otaProgress = 0
        otaDownloadFuture = otaExecutor.submit {
            val apk = pendingOtaApk()
            val directory = apk.parentFile ?: filesDir
            try {
                otaArtifactRepository.downloadVerifiedApk(address, identity, apk, directory, packageManager, packageName) { percent, message ->
                    postOtaCallback { update(percent, message) }
                }
                postOtaCallback {
                    otaProgress = 100
                    otaStatus = "Проверки пройдены · запускаем системный установщик"
                    update(100, otaStatus)
                    otaInProgress = false
                    installOta(apk, identity)
                }
            } catch (error: Exception) {
                postOtaCallback {
                    otaInProgress = false
                    otaProgress = 0
                    otaStatus = "Загрузка не завершена. Текущая версия не изменена. ${OtaReleaseLookup.message(error)}"
                    update(0, otaStatus)
                    if (isAboutVisible()) {
                        // A retry starts over with a fresh stable release lookup.
                        otaUpdateButtonView?.apply {
                            text = "Повторить загрузку"
                            isEnabled = true
                            alpha = 1f
                        }
                    }
                }
            }
        }
    }
    private fun pendingOtaApk(): File = otaApk

    private fun clearPendingOtaPermission() {
        prefs.edit().remove("ota_install_pending_permission")
            .remove("ota_pending_tag").remove("ota_pending_sha256").remove("ota_pending_size").apply()
    }

    private fun installOta(apk: File, identity: OtaArtifactIdentity) {
        if (otaInstallerPreparationInProgress || installerBlocksRetry()) return
        // Permission checks and the system permission screen must remain on the UI thread.
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            prefs.edit().putBoolean("ota_install_pending_permission", true)
                .putString("ota_pending_tag", identity.tag)
                .putString("ota_pending_sha256", identity.sha256)
                .putLong("ota_pending_size", identity.size).apply()
            otaStatus = "Разреши установку неизвестных приложений для RFTV. После возврата установка продолжится автоматически."
            otaStatusView?.text = otaStatus
            try {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                clearPendingOtaPermission()
                otaStatus = "На этой прошивке не удалось открыть разрешение на установку."
                otaStatusView?.text = otaStatus
            }
            return
        }
        clearPendingOtaPermission()
        otaInstallerPreparationInProgress = true
        otaStatus = "Подготавливаем установку обновления…"
        otaStatusView?.text = otaStatus
        otaExecutor.submit {
            var uncommittedSessionId: Int? = null
            var receipt: OtaInstallReceipt? = null
            try {
                // Recheck the exact downloaded artifact immediately before staging,
                // including the path resumed after granting installation permission.
                otaArtifactRepository.verifyDownloadedApk(apk, identity, packageManager, packageName)
                val installer = packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(packageName)
                params.setSize(identity.size)
                val sessionId = installer.createSession(params)
                uncommittedSessionId = sessionId
                installer.openSession(sessionId).use { session ->
                    apk.inputStream().use { input ->
                        session.openWrite("rftv-update", 0, apk.length()).use { output ->
                            input.copyTo(output)
                            session.fsync(output)
                        }
                    }
                    val createdReceipt = installReceipts.begin(sessionId, identity.tag)
                    receipt = createdReceipt
                    val callback = Intent(applicationContext, OtaInstallReceiver::class.java).setAction(createdReceipt.callbackAction)
                    val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getBroadcast(applicationContext, sessionId, callback, pendingFlags)
                    // Once commit is attempted, a transport exception does not prove that\n                    // Android rejected it. Never abandon a potentially committed session.\n                    uncommittedSessionId = null\n                    session.commit(pending.intentSender)\n                }
                postOtaCallback {
                    otaInstallerPreparationInProgress = false
                    refreshInstallReceipt()
                    if (isSettingsVisible()) refreshSettings()
                }
            } catch (error: Exception) {
                uncommittedSessionId?.let { id ->
                    runCatching { packageManager.packageInstaller.abandonSession(id) }
                }
                val attempted = receipt != null && uncommittedSessionId == null
                if (!attempted) receipt?.let { installReceipts.transition(it.sessionId, it.callbackAction, OtaInstallState.FAILED) }
                postOtaCallback {
                    otaInstallerPreparationInProgress = false
                    if (attempted) refreshInstallReceipt() else {
                        otaStatus = "Не удалось запустить установку: ${error.message ?: "ошибка"}"
                        otaStatusView?.text = otaStatus
                    }
                    if (isSettingsVisible()) refreshSettings()
                }
            }
        }
    }
}
