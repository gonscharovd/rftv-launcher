package com.rftv.launcher

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.util.zip.CRC32

/** Bounded, checksummed transport envelope for a future explicit SAF flow. */
internal object AppearanceBackupTransfer {
    private val MAGIC = "RFTV-APPEARANCE-1".toByteArray(Charsets.US_ASCII)
    private const val MAX_BYTES = 64 * 1024
    fun encode(value: AppearanceBackupCodec.Appearance): ByteArray {
        val payload = AppearanceBackupCodec.encode(value)
        val crc = CRC32().also { it.update(payload) }.value
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d -> d.write(MAGIC); d.writeInt(payload.size); d.write(payload); d.writeLong(crc) }
        return out.toByteArray()
    }
    fun decode(input: InputStream): AppearanceBackupCodec.Appearance {
        val bytes = input.readBounded(MAX_BYTES + 1)
        require(bytes.size <= MAX_BYTES) { "backup too large" }
        val d = DataInputStream(ByteArrayInputStream(bytes)); val magic = ByteArray(MAGIC.size); d.readFully(magic)
        require(magic.contentEquals(MAGIC))
        val length = d.readInt(); require(length in 1..MAX_BYTES)
        val payload = ByteArray(length); d.readFully(payload)
        val expected = d.readLong(); require(d.read() == -1)
        val crc = CRC32().also { it.update(payload) }.value; require(expected == crc)
        return AppearanceBackupCodec.decode(payload)
    }
    private fun InputStream.readBounded(limit:Int):ByteArray {
        val out=ByteArrayOutputStream(); val buffer=ByteArray(4096)
        while(true){ val n=read(buffer); if(n<0) break; out.write(buffer,0,n); require(out.size()<=limit) }
        return out.toByteArray()
    }
}
