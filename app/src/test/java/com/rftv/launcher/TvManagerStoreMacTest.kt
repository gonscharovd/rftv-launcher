package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class TvManagerStoreMacTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "HmacSHA256")

    @Test
    fun verifiesExactStoredPayload() {
        val payload = """{"package":"com.example.app","state":3}"""
        val signature = TvManagerStoreMac.sign(payload, key)
        assertTrue(TvManagerStoreMac.verify(payload, signature, key))
        assertFalse(TvManagerStoreMac.verify(payload + " ", signature, key))
    }

    @Test
    fun rejectsMacFromAnotherKey() {
        val payload = "authenticated snapshot"
        val signature = TvManagerStoreMac.sign(payload, key)
        val otherKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "HmacSHA256")
        assertFalse(TvManagerStoreMac.verify(payload, signature, otherKey))
    }
}
