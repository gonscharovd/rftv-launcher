package com.rftv.launcher

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.CRC32

/** Local appearance-only format. CRC detects accidental damage; it is not authentication. */
internal object AppearanceBackupCodec {
    private val MAGIC = byteArrayOf(0x52, 0x46, 0x54, 0x56, 0x41, 0x42, 0x31)
    private const val VERSION = 1
    const val MAX_BYTES = 64 * 1024
    private const val MAX_DOCK = 32
    private const val MAX_PACKAGE_LENGTH = 128
    private const val CHECKSUM_SIZE = 4
    private val packagePattern = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    data class Appearance(
        val themeMode: Int,
        val scalePercent: Int,
        val lightWallpaper: Int,
        val darkWallpaper: Int,
        val lightCarousel: Set<Int>,
        val darkCarousel: Set<Int>,
        val carouselIntervalMinutes: Int,
        val dockPackages: List<String>,
        val inputShortcutEnabled: Boolean,
        val inputShortcutPosition: Int
    )

    fun encode(value: Appearance): ByteArray {
        validate(value)
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.write(MAGIC)
            data.writeByte(VERSION)
            data.writeByte(value.themeMode)
            data.writeByte(value.scalePercent)
            data.writeByte(value.lightWallpaper)
            data.writeByte(value.darkWallpaper)
            writeSet(data, value.lightCarousel)
            writeSet(data, value.darkCarousel)
            data.writeByte(value.carouselIntervalMinutes)
            data.writeShort(value.dockPackages.size)
            value.dockPackages.forEach { packageId ->
                data.writeByte(packageId.length)
                data.write(packageId.toByteArray(Charsets.US_ASCII))
            }
            data.writeByte(if (value.inputShortcutEnabled) 1 else 0)
            data.writeInt(value.inputShortcutPosition)
            data.writeInt(checksum(out.toByteArray()))
        }
        return out.toByteArray().also { require(it.size <= MAX_BYTES) }
    }

    fun decode(bytes: ByteArray): Appearance {
        require(bytes.size in (MAGIC.size + 1 + CHECKSUM_SIZE)..MAX_BYTES)
        val payload = bytes.copyOfRange(0, bytes.size - CHECKSUM_SIZE)
        val expected = DataInputStream(ByteArrayInputStream(bytes, payload.size, CHECKSUM_SIZE)).use { it.readInt() }
        require(checksum(payload) == expected) { "Damaged backup" }
        return DataInputStream(ByteArrayInputStream(payload)).use { data ->
            val magic = ByteArray(MAGIC.size)
            data.readFully(magic)
            require(magic.contentEquals(MAGIC) && data.readUnsignedByte() == VERSION)
            val theme = data.readUnsignedByte()
            val scale = data.readUnsignedByte()
            val light = data.readUnsignedByte()
            val dark = data.readUnsignedByte()
            val lightCarousel = readSet(data)
            val darkCarousel = readSet(data)
            val interval = data.readUnsignedByte()
            val dockSize = data.readUnsignedShort()
            require(dockSize <= MAX_DOCK)
            val dock = List(dockSize) { readPackage(data) }
            val enabled = data.readUnsignedByte()
            require(enabled in 0..1)
            val position = data.readInt()
            require(data.read() == -1)
            Appearance(theme, scale, light, dark, lightCarousel, darkCarousel, interval, dock,
                enabled == 1, position).also(::validate)
        }
    }

    private fun checksum(bytes: ByteArray): Int = CRC32().apply { update(bytes) }.value.toInt()

    private fun writeSet(data: DataOutputStream, values: Set<Int>) {
        data.writeByte(values.size)
        values.sorted().forEach { data.writeByte(it) }
    }

    private fun readSet(data: DataInputStream): Set<Int> {
        val count = data.readUnsignedByte()
        require(count in 1..10)
        return List(count) { data.readUnsignedByte() }.toSet().also { require(it.size == count) }
    }

    private fun readPackage(data: DataInputStream): String {
        val length = data.readUnsignedByte()
        require(length in 1..MAX_PACKAGE_LENGTH)
        val bytes = ByteArray(length)
        data.readFully(bytes)
        val id = String(bytes, Charsets.US_ASCII)
        require(id.toByteArray(Charsets.US_ASCII).contentEquals(bytes))
        require(validPackage(id))
        return id
    }

    private fun validPackage(id: String): Boolean =
        id.length in 1..MAX_PACKAGE_LENGTH && packagePattern.matches(id)

    private fun validate(value: Appearance) {
        require(value.themeMode in 0..2 && value.scalePercent in setOf(50, 75, 100, 125))
        require(value.carouselIntervalMinutes in setOf(1, 5, 10, 30, 60))
        require(value.lightWallpaper in 0..9 && value.darkWallpaper in 0..9)
        // The displayed wallpaper may be outside its carousel after the user removes it.
        require(value.lightCarousel.isNotEmpty() && value.lightCarousel.all { it in 0..9 })
        require(value.darkCarousel.isNotEmpty() && value.darkCarousel.all { it in 0..9 })
        require(value.dockPackages.size <= MAX_DOCK && value.dockPackages.all(::validPackage))
        require(value.dockPackages.distinct().size == value.dockPackages.size)
        require(value.inputShortcutPosition == Int.MAX_VALUE || value.inputShortcutPosition in 0..MAX_DOCK)
    }
}
