package com.rftv.launcher

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppearanceBackupCodecTest {
    private val sample = AppearanceBackupCodec.Appearance(2, 100, 1, 3,
        setOf(0, 2, 5), setOf(1, 4), 5, listOf("com.example.tv", "org.demo.app"), true, Int.MAX_VALUE)

    @Test fun roundTripBothCarouselsAndEndPosition() {
        val raw = AppearanceBackupCodec.encode(sample)
        assertEquals(sample, AppearanceBackupCodec.decode(raw))
        assertArrayEquals(raw, AppearanceBackupCodec.encode(sample.copy(lightCarousel = linkedSetOf(5, 0, 2))))
        val emptyDock = sample.copy(dockPackages = emptyList(), inputShortcutEnabled = false, inputShortcutPosition = 0)
        assertEquals(emptyDock, AppearanceBackupCodec.decode(AppearanceBackupCodec.encode(emptyDock)))
    }

    @Test fun strictRangesAndDuplicatesFail() {
        listOf(sample.copy(scalePercent = 90), sample.copy(carouselIntervalMinutes = 2),
            sample.copy(themeMode = 3), sample.copy(lightWallpaper = 10),
            sample.copy(lightCarousel = emptySet()), sample.copy(darkCarousel = setOf(10)),
            sample.copy(dockPackages = listOf("com.a", "com.a")), sample.copy(dockPackages = listOf("https://x")),
            sample.copy(dockPackages = listOf("com.é")), sample.copy(inputShortcutPosition = 33)
        ).forEach { invalid -> assertThrows(IllegalArgumentException::class.java) { AppearanceBackupCodec.encode(invalid) } }
    }

    @Test fun corruptionTruncationExtraAndUnknownVersionFail() {
        val raw = AppearanceBackupCodec.encode(sample)
        assertThrows(IllegalArgumentException::class.java) { AppearanceBackupCodec.decode(raw.copyOf(raw.size - 1)) }
        assertThrows(IllegalArgumentException::class.java) { AppearanceBackupCodec.decode(raw + byteArrayOf(1)) }
        val corrupted = raw.copyOf().apply { this[8] = 1 }
        assertThrows(IllegalArgumentException::class.java) { AppearanceBackupCodec.decode(corrupted) }
        val payload = raw.copyOf(raw.size - 4)
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupCodec.decode(withChecksum(payload.copyOf().apply { this[7] = 2 }))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupCodec.decode(withChecksum(payload.copyOf().apply { this[0] = 0 }))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupCodec.decode(withChecksum(payload + byteArrayOf(1)))
        }
    }

    @Test fun malformedBooleanDuplicateSetAndOversizedInputFail() {
        val raw = AppearanceBackupCodec.encode(sample)
        val payload = raw.copyOf(raw.size - 4)
        // The final five payload bytes are the input-enabled byte and position.
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupCodec.decode(withChecksum(payload.copyOf().apply { this[size - 5] = 2 }))
        }
        // First carousel count at 12 and first member at 13; duplicate the first member.
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupCodec.decode(withChecksum(payload.copyOf().apply { this[14] = this[13] }))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AppearanceBackupCodec.decode(ByteArray(AppearanceBackupCodec.MAX_BYTES + 1))
        }
    }

    private fun withChecksum(payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.write(payload)
            data.writeInt(CRC32().apply { update(payload) }.value.toInt())
        }
        return out.toByteArray()
    }
}
