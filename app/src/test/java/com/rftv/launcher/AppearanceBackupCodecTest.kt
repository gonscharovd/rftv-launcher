package com.rftv.launcher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
class AppearanceBackupCodecTest {
 private val sample=AppearanceBackupCodec.Appearance(2,100,1,3,setOf(0,2,5),setOf(1,4),5,listOf("com.example.tv","org.demo.app"),true,Int.MAX_VALUE)
 @Test fun roundTripBothCarouselsAndEndPosition(){assertEquals(sample,AppearanceBackupCodec.decode(AppearanceBackupCodec.encode(sample)))}
 @Test fun strictRangesAndDuplicatesFail(){assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.encode(sample.copy(scalePercent=90))};assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.encode(sample.copy(carouselIntervalMinutes=2))};assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.encode(sample.copy(dockPackages=listOf("com.a","com.a")))};assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.encode(sample.copy(dockPackages=listOf("https://x")))}}
 @Test fun corruptionTruncationExtraAndUnknownVersionFail(){val raw=AppearanceBackupCodec.encode(sample);assertThrows(Exception::class.java){AppearanceBackupCodec.decode(raw.copyOf(raw.size-1))};assertThrows(Exception::class.java){AppearanceBackupCodec.decode(raw+byteArrayOf(1))};val bad=raw.copyOf();bad[7]=2;assertThrows(Exception::class.java){AppearanceBackupCodec.decode(bad)};bad[0]=0;assertThrows(Exception::class.java){AppearanceBackupCodec.decode(bad)}}
 @Test fun oversizedAndUnsafePositionFail(){assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.decode(ByteArray(65537))};assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.encode(sample.copy(inputShortcutPosition=33))}}
}
