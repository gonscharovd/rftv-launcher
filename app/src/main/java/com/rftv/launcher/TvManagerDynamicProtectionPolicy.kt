package com.rftv.launcher

/** Unknown dynamic protection state is protected, never interpreted as an empty set. */
internal object TvManagerDynamicProtectionPolicy {
    fun isProtected(packageName: String, resolvedPackages: Set<String>?): Boolean =
        resolvedPackages == null || packageName in resolvedPackages
}
