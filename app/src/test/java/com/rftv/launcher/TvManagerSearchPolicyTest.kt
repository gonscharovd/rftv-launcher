package com.rftv.launcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class TvManagerSearchPolicyTest {
 @Test fun matchesLabelAndIdCaseInsensitive(){assertTrue(TvManagerSearchPolicy.matches("YouTube","Com.Example.Video","video"));assertTrue(TvManagerSearchPolicy.matches("YouTube","com.example.video","YOUTUBE"));assertFalse(TvManagerSearchPolicy.matches("YouTube","com.example.video","launcher"))}
 @Test fun blankQueryKeepsRows(){assertTrue(TvManagerSearchPolicy.matches("x","y",""))}
}
