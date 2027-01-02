package com.rftv.launcher

import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppearanceBackupTransferTest {
    private val value = AppearanceBackupCodec.Appearance(2, 100, 1, 3,
        setOf(0, 2), setOf(1), 5, listOf("com.example.tv"), true, Int.MAX_VALUE)

    @Test fun usesExactlyOneFormat() {
        val raw = AppearanceBackupTransfer.encode(value)
        assertArrayEquals(AppearanceBackupCodec.encode(value), raw)
        assertEquals(value, AppearanceBackupTransfer.decode(ByteArrayInputStream(raw)))
    }

    @Test fun truncationExtraAndCorruptionFailClosed() {
        val raw = AppearanceBackupTransfer.encode(value)
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupTransfer.decode(ByteArrayInputStream(raw.copyOf(raw.size - 1)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupTransfer.decode(ByteArrayInputStream(raw + byteArrayOf(1)))
        }
        val bad = raw.copyOf().apply { this[lastIndex - 2] = (this[lastIndex - 2].toInt() xor 1).toByte() }
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupTransfer.decode(ByteArrayInputStream(bad))
        }
    }

    @Test fun oversizedStreamReadsAtMostOneByteOverLimit() {
        var count = 0
        val infinite = object : InputStream() {
            override fun read(): Int { count++; return 0 }
        }
        assertThrows(IllegalArgumentException::class.java) { AppearanceBackupTransfer.decode(infinite) }
        assertEquals(AppearanceBackupCodec.MAX_BYTES + 1, count)
    }

    @Test fun zeroLengthReadMakesProgressInsteadOfSpinning() {
        val raw = AppearanceBackupTransfer.encode(value)
        val input = object : InputStream() {
            private val delegate = ByteArrayInputStream(raw)
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
            override fun read(): Int = delegate.read()
        }
        assertEquals(value, AppearanceBackupTransfer.decode(input))
    }
}
