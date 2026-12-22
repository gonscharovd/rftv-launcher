package com.rftv.launcher

import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey

/** HMAC helper kept separate so tamper detection can be tested without Android Keystore. */
internal object TvManagerStoreMac {
    private const val ALGORITHM = "HmacSHA256"

    fun sign(payload: String, key: SecretKey): String {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(key)
        return Base64.encodeToString(mac.doFinal(payload.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun verify(payload: String, expected: String, key: SecretKey): Boolean =
        runCatching {
            val actual = Base64.decode(sign(payload, key), Base64.NO_WRAP)
            val supplied = Base64.decode(expected, Base64.NO_WRAP)
            MessageDigest.isEqual(actual, supplied)
        }.getOrDefault(false)
}
