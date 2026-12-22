package com.rftv.launcher

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey

/** HMAC helper kept separate so tamper detection can be tested without Android Keystore. */
internal object TvManagerStoreMac {
    private const val ALGORITHM = "HmacSHA256"
    private val HEX = Regex("[0-9a-f]{64}")

    fun sign(payload: String, key: SecretKey): String {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(key)
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    fun verify(payload: String, expected: String, key: SecretKey): Boolean =
        runCatching {
            if (!HEX.matches(expected)) return@runCatching false
            val mac = Mac.getInstance(ALGORITHM)
            mac.init(key)
            val actual = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
            val supplied = ByteArray(expected.length / 2) { index ->
                expected.substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
            MessageDigest.isEqual(actual, supplied)
        }.getOrDefault(false)
}
