package com.rftv.launcher

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Stream boundary for the single checksummed appearance format. Caller owns the stream. */
internal object AppearanceBackupTransfer {
    fun encode(value: AppearanceBackupCodec.Appearance): ByteArray = AppearanceBackupCodec.encode(value)

    fun decode(input: InputStream): AppearanceBackupCodec.Appearance {
        val max = AppearanceBackupCodec.MAX_BYTES
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            // Read no more than one byte past the maximum, including malicious oversized sources.
            val remaining = max + 1 - out.size()
            require(remaining > 0) { "Backup too large" }
            val count = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (count < 0) break
            if (count == 0) {
                val next = input.read()
                if (next < 0) break
                out.write(next)
            } else {
                out.write(buffer, 0, count)
            }
            require(out.size() <= max) { "Backup too large" }
        }
        return AppearanceBackupCodec.decode(out.toByteArray())
    }
}
