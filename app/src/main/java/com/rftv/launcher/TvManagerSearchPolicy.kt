package com.rftv.launcher

/** Display-only matching; never participates in packet authorization. */
internal object TvManagerSearchPolicy {
    const val MAX_QUERY_LENGTH = 128
    fun normalize(query: String): String = query.trim().take(MAX_QUERY_LENGTH)
    fun matches(label: String, packageId: String, query: String): Boolean {
        val value = normalize(query)
        return value.isEmpty() || label.contains(value, ignoreCase = true) || packageId.contains(value, ignoreCase = true)
    }
}
