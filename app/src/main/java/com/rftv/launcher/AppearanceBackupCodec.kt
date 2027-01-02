package com.rftv.launcher

import org.json.JSONArray
import org.json.JSONObject

/** Strict local appearance-only backup format. No preferences, package state, or personal data. */
internal object AppearanceBackupCodec {
    private const val FORMAT = "rftv.appearance"
    private const val VERSION = 1
    private const val MAX_BYTES = 64 * 1024
    data class Appearance(val themeMode:Int,val scalePercent:Int,val lightWallpaper:Int,val darkWallpaper:Int,val lightCarousel:Boolean,val darkCarousel:Boolean,val carouselIntervalMinutes:Int,val dockPackages:List<String>,val inputShortcutEnabled:Boolean,val inputShortcutPosition:Int)
    fun encode(value:Appearance):String {
        validate(value)
        return JSONObject().put("format",FORMAT).put("version",VERSION)
            .put("themeMode",value.themeMode).put("scalePercent",value.scalePercent)
            .put("lightWallpaper",value.lightWallpaper).put("darkWallpaper",value.darkWallpaper)
            .put("lightCarousel",value.lightCarousel).put("darkCarousel",value.darkCarousel)
            .put("carouselIntervalMinutes",value.carouselIntervalMinutes)
            .put("dockPackages",JSONArray(value.dockPackages))
            .put("inputShortcutEnabled",value.inputShortcutEnabled)
            .put("inputShortcutPosition",value.inputShortcutPosition).toString()
    }
    fun decode(text:String):Appearance {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "backup too large" }
        val root=JSONObject(text)
        require(root.length()==11 && root.optString("format")==FORMAT && root.optInt("version",-1)==VERSION) { "unsupported backup format" }
        val keys=setOf("format","version","themeMode","scalePercent","lightWallpaper","darkWallpaper","lightCarousel","darkCarousel","carouselIntervalMinutes","dockPackages","inputShortcutEnabled","inputShortcutPosition")
        require(root.keySet()==keys) { "unknown backup fields" }
        val arr=root.getJSONArray("dockPackages")
        val packages=(0 until arr.length()).map { arr.getString(it) }
        val value=Appearance(root.getInt("themeMode"),root.getInt("scalePercent"),root.getInt("lightWallpaper"),root.getInt("darkWallpaper"),root.getBoolean("lightCarousel"),root.getBoolean("darkCarousel"),root.getInt("carouselIntervalMinutes"),packages,root.getBoolean("inputShortcutEnabled"),root.getInt("inputShortcutPosition"))
        validate(value); return value
    }
    private fun validate(v:Appearance) {
        require(v.themeMode in 0..2 && v.scalePercent in 50..125 && v.carouselIntervalMinutes in 1..60)
        require(v.lightWallpaper in 0..9 && v.darkWallpaper in 0..9 && v.inputShortcutPosition >= 0)
        require(v.dockPackages.size <= 32 && v.dockPackages.all { it.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) })
    }
}
