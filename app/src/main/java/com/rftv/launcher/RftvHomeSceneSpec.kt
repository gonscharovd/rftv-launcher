package com.rftv.launcher

/**
 * Five layered photographic scenes adapted from the tvOS Launcher scene asset collection.
 * Background photographs and optional transparent foreground cut-outs are packaged offline.
 */
internal data class SceneAsset(
    val id: String,
    val title: String,
    val backgroundFile: String,
    val foregroundFile: String?
) {
    val backgroundAsset: String get() = "scenes/$id-bg.jpg"
    val foregroundAsset: String? get() = foregroundFile?.let { "scenes/$id-fg.webp" }
}

internal object RftvHomeSceneSpec {
    const val SOURCE_REVISION = "463fa6c2a9b7322c4407f1d00db935ef09d20f4f"

    val ALL = listOf(
        SceneAsset("night", "Ночь", "scene-night.jpg", "scene-night-fg.webp"),
        SceneAsset("golden", "Золотой час", "scene-golden.jpg", "scene-golden-fg.webp"),
        SceneAsset("fog", "Туман", "scene-fog.jpg", "scene-fog-fg.webp"),
        SceneAsset("dawn", "Рассвет", "scene-dawn.jpg", "scene-dawn-fg.webp"),
        SceneAsset("water", "Водная гладь", "scene-water.jpg", null)
    )

    fun find(id: String): SceneAsset? = ALL.firstOrNull { it.id == id }

    fun automaticSceneId(isDark: Boolean): String = if (isDark) "night" else "golden"
}
