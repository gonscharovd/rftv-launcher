package com.rftv.launcher

/** Precomputed lookup tables for read-only CleanYourTV reference data. */
internal object TvManagerReferenceIndex {
    fun profilesByPackage(
        profiles: List<CleanYourTvReferenceDatabase.ProfileReference>
    ): Map<String, List<CleanYourTvReferenceDatabase.ProfileReference>> {
        val index = LinkedHashMap<String, MutableList<CleanYourTvReferenceDatabase.ProfileReference>>()
        profiles.forEach { profile ->
            val packageIds = profile.packages.mapTo(mutableSetOf()) { it.packageName } + profile.keepPackages
            packageIds.forEach { id ->
                index.getOrPut(id) { mutableListOf() }.add(profile)
            }
        }
        return index.mapValues { (_, matches) -> matches.toList() }
    }

    fun packageNames(
        profiles: List<CleanYourTvReferenceDatabase.ProfileReference>
    ): Set<String> = profiles.asSequence()
        .flatMap { it.packages.asSequence() }
        .mapTo(LinkedHashSet()) { it.packageName }
}
