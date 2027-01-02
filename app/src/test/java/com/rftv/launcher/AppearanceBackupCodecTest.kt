package com.rftv.launcher
import org.junit.Assert.*
import org.junit.Test
class AppearanceBackupCodecTest {
 private val sample=AppearanceBackupCodec.Appearance(2,100,1,3,true,false,5,listOf("com.example.tv"),true,0)
 @Test fun roundTripPreservesAllowlistedAppearance(){ assertEquals(sample,AppearanceBackupCodec.decode(AppearanceBackupCodec.encode(sample))) }
 @Test fun unknownFieldsAndInvalidVersionsFailClosed(){ val raw=AppearanceBackupCodec.encode(sample); assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.decode(raw.replace(""version":1",""version":2"))}; assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.decode(raw.replace("}",","adb":"x"}"))} }
 @Test fun invalidPackageAndOversizedInputDoNotDecode(){ assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.encode(sample.copy(dockPackages=listOf("not a package")))}; assertThrows(IllegalArgumentException::class.java){AppearanceBackupCodec.decode("x".repeat(65537))} }
}
