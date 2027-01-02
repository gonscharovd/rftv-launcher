package com.rftv.launcher
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
class AppearanceBackupTransferTest {
 private val value=AppearanceBackupCodec.Appearance(2,100,1,3,setOf(0,2),setOf(1),5,listOf("com.example.tv"),true,Int.MAX_VALUE)
 @Test fun envelopeRoundTripsAndChecksCrc(){assertEquals(value,AppearanceBackupTransfer.decode(ByteArrayInputStream(AppearanceBackupTransfer.encode(value))))}
 @Test fun truncationExtraAndCorruptionFailClosed(){val raw=AppearanceBackupTransfer.encode(value);assertThrows(Exception::class.java){AppearanceBackupTransfer.decode(ByteArrayInputStream(raw.copyOf(raw.size-1)))};assertThrows(Exception::class.java){AppearanceBackupTransfer.decode(ByteArrayInputStream(raw+byteArrayOf(1)))};val bad=raw.copyOf();bad[bad.lastIndex-2]=(bad[bad.lastIndex-2].toInt() xor 1).toByte();assertThrows(Exception::class.java){AppearanceBackupTransfer.decode(ByteArrayInputStream(bad))}}
 @Test fun oversizedStreamIsRejectedBeforeFullAllocation(){assertThrows(IllegalArgumentException::class.java){AppearanceBackupTransfer.decode(ByteArrayInputStream(ByteArray(65537)))}}
}
