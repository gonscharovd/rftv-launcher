package com.rftv.launcher

import android.content.pm.PackageManager
import android.os.Build
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Blocking, UI-independent OTA artifact operations. The caller owns the serial
 * executor and lifecycle, and decides when to present Android's installer.
 * This class owns the in-flight HTTP connection and the temporary APK only.
 */
internal class OtaArtifactRepository(
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    private val otaConnection = AtomicReference<HttpURLConnection?>()

    fun cancelActiveConnection() {
        otaConnection.getAndSet(null)?.disconnect()
    }

    internal fun readOtaArtifact(release: org.json.JSONObject): Pair<String, OtaArtifactIdentity> {
        if (release.optBoolean("draft", true) || release.optBoolean("prerelease", true)) {
            throw IllegalStateException("GitHub не вернул стабильный релиз")
        }
        val assets = release.optJSONArray("assets")
            ?: throw IllegalStateException("В релизе отсутствует список файлов")
        for (index in 0 until assets.length()) {
            val asset = assets.getJSONObject(index)
            if (asset.optString("name") != "app-release.apk") continue
            val url = OtaReleaseLookup.ownedApkUrl(release.optString("tag_name"),
                asset.optString("browser_download_url"))
            val digest = asset.optString("digest")
                .takeIf { it.startsWith("sha256:") }
                ?.removePrefix("sha256:")
                ?.lowercase(Locale.ROOT)
                ?: throw IllegalStateException("GitHub не предоставил SHA-256 APK")
            return url to OtaArtifactIdentity(
                release.optString("tag_name"), digest, asset.optLong("size", 0L)
            )
        }
        throw IllegalStateException("В стабильном релизе нет app-release.apk")
    }

    internal data class OtaRelease(val apkUrl: String, val identity: OtaArtifactIdentity, val releaseUrl: String, val notes: String)

    // Keep cancellation/connection ownership identical for API and fallback. Never
    // substitute a third-party mirror or skip the signed APK identity checks.
    private fun openOtaAsset(address: String, method: String = "GET",
                             connectMs: Int = 15000, readMs: Int = 30000): HttpURLConnection {
        var url = URL(address)
        require(OtaReleaseLookup.isOfficialAssetHost(url)) { "Недопустимый адрес файла GitHub" }
        var followed = 0
        while (true) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException("OTA cancelled")
            val active = connectionFactory(url).apply {
                requestMethod = method
                connectTimeout = connectMs
                readTimeout = readMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "RFTV-Launcher")
            }
            otaConnection.set(active)
            try {
                val status = active.responseCode
                if (!OtaReleaseLookup.isAssetRedirect(status)) return active
                url = OtaReleaseLookup.nextAssetRedirect(url, active.getHeaderField("Location"), followed++)
            } catch (error: Exception) {
                otaConnection.compareAndSet(active, null)
                active.disconnect()
                throw error
            }
            otaConnection.compareAndSet(active, null)
            active.disconnect()
        }
    }

    private fun <T> otaRequest(address: String, method: String = "GET", follow: Boolean = true,
                               block: (HttpURLConnection) -> T): T {
        if (Thread.currentThread().isInterrupted) throw InterruptedException("OTA cancelled")
        val connection = if (address.startsWith("${OtaReleaseLookup.RELEASES}/download/")) {
            openOtaAsset(address, method, connectMs = 10000, readMs = 15000)
        } else connectionFactory(URL(address)).apply {
            requestMethod = method
            connectTimeout = 10000
            readTimeout = 15000
            instanceFollowRedirects = follow && address != OtaReleaseLookup.API
            setRequestProperty("User-Agent", "RFTV-Launcher")
            if (address == OtaReleaseLookup.API) setRequestProperty("Accept", "application/vnd.github+json")
        }
        otaConnection.set(connection)
        try {
            return block(connection)
        } finally {
            otaConnection.compareAndSet(connection, null)
            connection.disconnect()
        }
    }

    fun fetchRelease(): OtaRelease {
        try {
            return otaRequest(OtaReleaseLookup.API) { connection ->
                if (connection.responseCode !in 200..299) throw IllegalStateException("GitHub HTTP ${connection.responseCode}")
                val release = org.json.JSONObject(OtaArtifactIdentity.readReleaseMetadata(connection.inputStream))
                val (url, identity) = readOtaArtifact(release)
                OtaRelease(url, identity, release.optString("html_url", OtaReleaseLookup.RELEASES),
                    release.optString("body", "").take(3000))
            }
        } catch (error: Exception) {
            // Transport failure only. Do not retry malformed metadata, invalid
            // checksums, TLS verification failures, draft or prerelease responses.
            if (!OtaReleaseLookup.isTransportFailure(error) || Thread.currentThread().isInterrupted) throw error
            try {
                val identity = OtaReleaseLookup.fallbackIdentity(
                    readLatestLocation = {
                        otaRequest("${OtaReleaseLookup.RELEASES}/latest", follow = false) { connection ->
                            check(connection.responseCode in setOf(301, 302, 307, 308)) { "Резервная проверка GitHub недоступна" }
                            connection.getHeaderField("Location")
                        }
                    },
                    readChecksum = { url ->
                        otaRequest(url) { connection ->
                            check(connection.responseCode in 200..299 && OtaReleaseLookup.isOfficialAssetHost(connection.url)) { "Недоступна контрольная сумма GitHub" }
                            OtaArtifactIdentity.readReleaseMetadata(connection.inputStream)
                        }
                    },
                    readApkSize = { url ->
                        otaRequest(url, method = "HEAD") { connection ->
                            check(connection.responseCode in 200..299 && OtaReleaseLookup.isOfficialAssetHost(connection.url)) { "Недоступен APK GitHub" }
                            connection.getHeaderField("Content-Length")?.toLongOrNull() ?: 0L
                        }
                    }
                )
                return OtaRelease(OtaReleaseLookup.assetUrl(identity.tag, "app-release.apk"), identity,
                    "${OtaReleaseLookup.RELEASES}/tag/${identity.tag}", "")
            } catch (fallback: Exception) {
                // Keep the original actionable DNS/connection diagnosis if neither route is reachable.
                if (OtaReleaseLookup.isTransportFailure(fallback)) throw error
                throw fallback
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    fun verifyDownloadedApk(apk: File, identity: OtaArtifactIdentity, packageManager: PackageManager, packageName: String) {
        if (!apk.isFile || apk.length() != identity.size) {
            throw IllegalStateException("Размер APK не совпадает с GitHub Release")
        }
        if (!identity.matchesFile(apk.length(), sha256(apk))) {
            throw IllegalStateException("SHA-256 не совпадает с GitHub Release. Обновление отменено.")
        }
        // Android 9 can return signingInfo=null for APK archives even when the
        // archive is correctly signed. Request both modern and legacy metadata.
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val candidate = packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw IllegalStateException("APK повреждён или не содержит корректный Android manifest")
        if (candidate.packageName != packageName) {
            throw IllegalStateException("Неверный package name: ${candidate.packageName}")
        }
        if (!identity.matchesVersion(candidate.versionName)) {
            throw IllegalStateException("Версия APK не совпадает с тегом GitHub Release")
        }
        val minSdk = candidate.applicationInfo?.minSdkVersion
            ?: throw IllegalStateException("Не удалось прочитать минимальную версию Android")
        if (minSdk > Build.VERSION.SDK_INT) {
            throw IllegalStateException("APK требует Android API $minSdk")
        }
        val installed = packageManager.getPackageInfo(packageName, flags)
        val candidateCode = if (Build.VERSION.SDK_INT >= 28) candidate.longVersionCode else candidate.versionCode.toLong()
        val installedCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
        if (candidateCode <= installedCode) {
            throw IllegalStateException("versionCode обновления ($candidateCode) должен быть больше установленного ($installedCode)")
        }

        @Suppress("DEPRECATION")
        fun certificateDigests(info: android.content.pm.PackageInfo, source: String): Set<String> {
            // Prefer SigningInfo, but fall back to PackageInfo.signatures. Some
            // Android 9 PackageParser paths populate only the legacy field.
            val modern = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else null
            val signatures = modern?.takeIf { it.isNotEmpty() }
                ?: info.signatures?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Не удалось прочитать сертификат $source (SigningInfo и signatures пусты)")
            if (signatures.isEmpty()) throw IllegalStateException("$source не имеет сертификата подписи")
            return signatures.map {
                java.security.MessageDigest.getInstance("SHA-256").digest(it.toByteArray())
                    .joinToString("") { byte -> "%02x".format(byte) }
            }.toSet()
        }
        if (certificateDigests(candidate, "скачанного APK") != certificateDigests(installed, "установленного приложения")) {
            throw IllegalStateException("Сертификат APK не совпадает с установленным приложением. Обновление отменено.")
        }

        java.util.zip.ZipFile(apk).use { zip ->
            val entries = zip.entries()
            val nativeAbis = mutableSetOf<String>()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                if (name.startsWith("lib/") && name.endsWith(".so")) {
                    nativeAbis.add(name.removePrefix("lib/").substringBefore('/'))
                }
            }
            if (!OtaArtifactIdentity.supportsDeviceAbi(nativeAbis, Build.SUPPORTED_ABIS.toSet())) {
                throw IllegalStateException("APK не содержит native-библиотеки для ABI этого устройства")
            }
        }
    }

    fun downloadVerifiedApk(address: String, identity: OtaArtifactIdentity, apk: File,
                            directory: File, packageManager: PackageManager, packageName: String,
                            update: (Int, String) -> Unit) {
        var connection: HttpURLConnection? = null
        val temporary = File(directory, "rftv-update.apk.part")
        var lastPercent = -1
        try {
            apk.delete()
            temporary.delete()
            connection = openOtaAsset(OtaReleaseLookup.ownedApkUrl(identity.tag, address))
            if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP ${connection.responseCode}")
            val total = identity.size
            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var received = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedException("OTA download cancelled")
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        received += count
                        if (received > identity.size) throw IllegalStateException("Загрузка превышает размер APK в GitHub Release")
                        output.write(buffer, 0, count)
                        val percent = (received * 100 / total).toInt().coerceIn(0, 99)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            val message = "Загрузка OTA: ${if (percent > 0) "$percent%" else "получено ${received / 1024} КБ"}"
                            update(percent, message)
                        }
                    }
                }
            }
            verifyDownloadedApk(temporary, identity, packageManager, packageName)
            if (!temporary.renameTo(apk)) throw IllegalStateException("Не удалось сохранить проверенный APK")
        } catch (error: Exception) {
            temporary.delete()
            apk.delete()
            throw error
        } finally {
            otaConnection.compareAndSet(connection, null)
            connection?.disconnect()
        }
    }
}
