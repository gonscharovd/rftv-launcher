package com.rftv.launcher

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** Strict bounded binary appearance backup; no preferences, package state, or personal data. */
internal object AppearanceBackupCodec {
    private val MAGIC = byteArrayOf(0x52,0x46,0x54,0x56,0x41,0x42,0x31)
    private const val VERSION = 1
    private const val MAX_BYTES = 64 * 1024
    private const val END = Int.MAX_VALUE
    data class Appearance(val themeMode:Int,val scalePercent:Int,val lightWallpaper:Int,val darkWallpaper:Int,val lightCarousel:Set<Int>,val darkCarousel:Set<Int>,val carouselIntervalMinutes:Int,val dockPackages:List<String>,val inputShortcutEnabled:Boolean,val inputShortcutPosition:Int)
    fun encode(v:Appearance):ByteArray {
        validate(v)
        val out=ByteArrayOutputStream(); DataOutputStream(out).use { d ->
            d.write(MAGIC); d.writeByte(VERSION); d.writeByte(v.themeMode); d.writeByte(v.scalePercent)
            d.writeByte(v.lightWallpaper); d.writeByte(v.darkWallpaper); writeSet(d,v.lightCarousel); writeSet(d,v.darkCarousel)
            d.writeByte(v.carouselIntervalMinutes); d.writeShort(v.dockPackages.size)
            v.dockPackages.forEach { writeAscii(d,it) }; d.writeBoolean(v.inputShortcutEnabled)
            d.writeInt(if(v.inputShortcutPosition==END) END else v.inputShortcutPosition)
        }
        return out.toByteArray().also { require(it.size<=MAX_BYTES) }
    }
    fun decode(bytes:ByteArray):Appearance {
        require(bytes.size<=MAX_BYTES)
        val i=DataInputStream(ByteArrayInputStream(bytes)); val magic=ByteArray(MAGIC.size); i.readFully(magic)
        require(magic.contentEquals(MAGIC) && i.readUnsignedByte()==VERSION)
        val v=Appearance(i.readUnsignedByte(),i.readUnsignedByte(),i.readUnsignedByte(),i.readUnsignedByte(),readSet(i),readSet(i),i.readUnsignedByte(),(i.readUnsignedShort()).let { n -> (0 until n).map { readAscii(i) } },i.readBoolean(),i.readInt())
        require(i.read()==-1); validate(v); return v
    }
    private fun writeSet(d:DataOutputStream,s:Set<Int>){ require(s.isNotEmpty()&&s.size<=10); d.writeByte(s.size); s.forEach { d.writeByte(it) } }
    private fun readSet(i:DataInputStream):Set<Int>{ val n=i.readUnsignedByte(); require(n in 1..10); return (0 until n).map { i.readUnsignedByte() }.toSet().also { require(it.size==n) } }
    private fun writeAscii(d:DataOutputStream,s:String){ require(s.length<=128&&s.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))); d.writeByte(s.length); d.write(s.toByteArray(Charsets.US_ASCII)) }
    private fun readAscii(i:DataInputStream):String{ val n=i.readUnsignedByte(); require(n in 1..128); val b=ByteArray(n); i.readFully(b); val s=String(b,Charsets.US_ASCII); require(s.toByteArray(Charsets.US_ASCII).contentEquals(b)&&s.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))); return s }
    private fun validate(v:Appearance){
        require(v.themeMode in 0..2 && v.scalePercent in setOf(50,75,100,125) && v.carouselIntervalMinutes in setOf(1,5,10,30,60))
        require(v.lightWallpaper in 0..9 && v.darkWallpaper in 0..9 && v.lightCarousel.all { it in 0..9 } && v.darkCarousel.all { it in 0..9 })
        require(v.dockPackages.size<=32 && v.dockPackages.distinct().size==v.dockPackages.size && (v.inputShortcutPosition==END || v.inputShortcutPosition in 0..32))
    }
}
