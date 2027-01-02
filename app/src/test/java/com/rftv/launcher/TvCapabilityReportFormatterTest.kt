package com.rftv.launcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class TvCapabilityReportFormatterTest {
 @Test fun reportContainsAllowlistedIdentityOnly() {
  val report=TvCapabilityReportFormatter.format(TvCapabilityReportFormatter.Input("0.9.87","Acme","Model","product-x","device-x",28,"build-1","Штатный","Служба: да\nserial=bad\nMAC aa:bb\nПакетов: 123"))
  assertTrue(report.contains("Model")); assertTrue(report.contains("Android SDK: 28")); assertFalse(report.contains("serial=bad")); assertFalse(report.contains("MAC aa:bb")); assertFalse(report.contains("Пакетов: 123")); assertFalse(report.contains("account"))
 }
 @Test fun valuesAreSingleLineAndBounded() { val report=TvCapabilityReportFormatter.format(TvCapabilityReportFormatter.Input("x\ny","A","B","C","D",24,"F","H","ok")); assertFalse(report.contains("x\ny")) }
}
