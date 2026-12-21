package com.rftv.launcher

import android.content.Context
import org.json.JSONObject

/** Read-only CleanYourTV reference data. Malformed or missing data yields no trusted entries. */
internal object CleanYourTvReferenceDatabase {
    data class PackageReference(
        val packageName: String,
        val label: String,
        val group: String,
        val description: String,
        val observedRisk: String
    )

    data class ProfileReference(
        val id: String,
        val title: String,
        val android: String,
        val source: String,
        val packages: List<PackageReference>
    )

    fun load(context: Context): List<ProfileReference> {
        return try {
        val raw = context.applicationContext.assets.open("tv_manager/cleanyourtv-reference.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(raw)
        if (root.optInt("schemaVersion") != 1 ||
            root.optString("license") != "MIT" ||
            !root.optString("source").startsWith("https://github.com/Gathin23/cleanyourtv")
        ) return emptyList()
        val profiles = root.optJSONArray("profiles") ?: return emptyList()
        buildList {
            for (index in 0 until profiles.length()) {
                val profile = profiles.optJSONObject(index) ?: continue
                val packages = profile.optJSONArray("packages") ?: continue
                val entries = buildList {
                    for (packageIndex in 0 until packages.length()) {
                        val item = packages.optJSONObject(packageIndex) ?: continue
                        val packageName = item.optString("packageName")
                        if (!PACKAGE_NAME.matches(packageName)) continue
                        add(PackageReference(
                            packageName = packageName,
                            label = item.optString("label", packageName),
                            group = item.optString("group"),
                            description = item.optString("description"),
                            observedRisk = item.optString("risk", "Проверить")
                        ))
                    }
                }
                add(ProfileReference(
                    id = profile.optString("id"),
                    title = profile.optString("title"),
                    android = profile.optString("android"),
                    source = profile.optString("source"),
                    packages = entries
                ))
            }
        }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private val PACKAGE_NAME = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")
}
