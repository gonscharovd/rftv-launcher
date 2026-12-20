package com.rftv.launcher

/** Compares numeric release tags such as v0.9.17 with the installed versionName. */
internal object ReleaseVersionPolicy {
    fun compare(latestTag: String, installedVersion: String): Int {
        val latest = parse(latestTag)
        val installed = parse(installedVersion)
        val count = maxOf(latest.size, installed.size)
        for (index in 0 until count) {
            val left = latest.getOrElse(index) { 0L }
            val right = installed.getOrElse(index) { 0L }
            if (left != right) return left.compareTo(right)
        }
        return 0
    }

    private fun parse(value: String): List<Long> {
        val normalized = value.trim().removePrefix("v").removePrefix("V")
        val numbers = Regex("\\d+").findAll(normalized).mapNotNull { it.value.toLongOrNull() }.toList()
        require(numbers.isNotEmpty()) { "Invalid release version: $value" }
        return numbers
    }
}
