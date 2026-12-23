package com.rftv.launcher

/** Immutable identity from one stable GitHub Release asset; never substitute later metadata. */
internal data class OtaArtifactIdentity(val tag: String, val sha256: String, val size: Long) {
    init {
        require(tag.matches(Regex("v[0-9]+\\.[0-9]+\\.[0-9]+"))) { "Некорректный тег релиза" }
        require(sha256.matches(Regex("[0-9a-f]{64}"))) { "Некорректный SHA-256 APK" }
        require(size in 100_000L..250L * 1024L * 1024L) { "Недопустимый размер APK" }
    }

    fun matchesFile(actualSize: Long, actualSha256: String): Boolean =
        actualSize == size && sha256.equals(actualSha256, ignoreCase = true)

    fun matchesVersion(versionName: String?): Boolean = versionName == tag.removePrefix("v")

    companion object {
        // Bound the decoded HTTP body even when a server omits Content-Length.
        internal const val MAX_METADATA_BYTES = 2 * 1024 * 1024

        fun readReleaseMetadata(stream: java.io.InputStream): String = stream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val size = input.read(buffer)
                if (size < 0) break
                check(output.size() + size <= MAX_METADATA_BYTES) { "Описание обновления превышает 2 МБ" }
                output.write(buffer, 0, size)
            }
            output.toString("UTF-8")
        }

        /** Pure JVM APKs are ABI-independent; native APKs must support this OS. */
        fun supportsDeviceAbi(nativeAbis: Set<String>, supportedAbis: Set<String>): Boolean =
            nativeAbis.isEmpty() || nativeAbis.any { it in supportedAbis }
    }
}
