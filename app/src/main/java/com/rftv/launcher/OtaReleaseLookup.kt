package com.rftv.launcher

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Same stable GitHub release, using its published checksum when the API cannot be reached. */
internal object OtaReleaseLookup {
    const val RELEASES = "https://github.com/gonscharovd/rftv-launcher/releases"
    const val API = "https://api.github.com/repos/gonscharovd/rftv-launcher/releases/latest"
    private val stableTag = Regex("v[0-9]+\\.[0-9]+\\.[0-9]+")
    private val checksum = Regex("([0-9a-f]{64})[ \\t]+\\*?app-release\\.apk")

    fun stableTagFromRedirect(location: String?): String {
        val prefix = "$RELEASES/tag/"
        require(location != null && location.startsWith(prefix)) { "Некорректная ссылка на стабильный релиз" }
        return location.removePrefix(prefix).also {
            require(stableTag.matches(it)) { "Некорректный тег стабильного релиза" }
        }
    }

    fun checksumFromAsset(text: String): String = checksum.matchEntire(text.trim())?.groupValues?.get(1)
        ?: throw IllegalStateException("Некорректный файл контрольной суммы APK")

    fun assetUrl(tag: String, file: String): String {
        require(stableTag.matches(tag))
        require(file == "app-release.apk" || file == "app-release.apk.sha256")
        return "$RELEASES/download/$tag/$file"
    }

    fun fallbackIdentity(readLatestLocation: () -> String?, readChecksum: (String) -> String,
                         readApkSize: (String) -> Long): OtaArtifactIdentity {
        // Resolve latest exactly once; every subsequent request uses that tag,
        // even if another stable release is published during the lookup.
        val tag = stableTagFromRedirect(readLatestLocation())
        val digest = checksumFromAsset(readChecksum(assetUrl(tag, "app-release.apk.sha256")))
        return OtaArtifactIdentity(tag, digest, readApkSize(assetUrl(tag, "app-release.apk")))
    }

    fun isTransportFailure(error: Throwable): Boolean = generateSequence(error) { it.cause?.takeUnless { cause -> cause === it } }
        .take(8).any { it is UnknownHostException || it is ConnectException || it is SocketTimeoutException }

    fun message(error: Throwable): String = when {
        generateSequence(error) { it.cause?.takeUnless { cause -> cause === it } }.take(8).any { it is UnknownHostException } ->
            "Не удалось найти сервер GitHub (DNS). Проверь интернет, DNS или VPN на телевизоре и повтори."
        isTransportFailure(error) -> "GitHub не отвечает. Проверь интернет на телевизоре и повтори."
        else -> error.message ?: "ошибка проверки обновления"
    }

    /** A release API response must point to the exact owned tag/asset, not just HTTPS. */
    fun ownedApkUrl(tag: String, advertised: String): String {
        val expected = assetUrl(tag, "app-release.apk")
        require(advertised == expected) { "Некорректный адрес APK стабильного релиза" }
        return expected
    }

    /** Validate every redirect before opening its next connection. CDN signed queries are preserved. */
    fun nextAssetRedirect(current: java.net.URL, location: String?, followed: Int): java.net.URL {
        require(followed < 5) { "Слишком много перенаправлений GitHub" }
        require(isOfficialAssetHost(current) && !location.isNullOrBlank()) { "Некорректное перенаправление GitHub" }
        val next = java.net.URL(current, location)
        require(isOfficialAssetHost(next)) { "GitHub перенаправил загрузку на неподдерживаемый адрес" }
        return next
    }

    fun isAssetRedirect(code: Int): Boolean = code in setOf(301, 302, 303, 307, 308)

    fun isOfficialAssetHost(url: java.net.URL): Boolean = url.protocol == "https" &&
        url.port in setOf(-1, 443) && url.userInfo == null &&
        url.host.lowercase(java.util.Locale.ROOT) in setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
}
