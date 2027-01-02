package com.rftv.launcher
import org.junit.Assert.assertEquals
import org.junit.Test
class WeatherHomeTextPolicyTest {
 @Test fun compactKnownCodesAndConfiguredFallbacks() {
  assertEquals("1° · Почти ясно", WeatherHomeTextPolicy.present("Челябинск",true,false,1,1,"Ясно").status)
  assertEquals("Погода временно недоступна", WeatherHomeTextPolicy.present("Челябинск",true,false,null,null,null).status)
  assertEquals("Получаем погоду…", WeatherHomeTextPolicy.present("Челябинск",true,true,null,null,null).status)
 }
 @Test fun unconfiguredAndLongCityRemainSafe() {
  val p=WeatherHomeTextPolicy.present("  , область  ",false,false,-5,3,"Дождь")
  assertEquals("область",p.city); assertEquals("Выбрать город",p.status)
  assertEquals("Погода. Город не выбран. OK — выбрать город",p.contentDescription)
 }
}
