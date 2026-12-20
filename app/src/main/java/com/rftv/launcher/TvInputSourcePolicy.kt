package com.rftv.launcher

/** A TV input is exposed only when Android resolves a real handler for its source URI. */
internal data class TvInputSourceCandidate(
    val inputId: String,
    val title: String,
    val subtitle: String,
    val uri: String,
    val mimeType: String,
    val handlerPackage: String,
    val connected: Boolean
)

internal object TvInputSourcePolicy {
    fun selectable(candidates: List<TvInputSourceCandidate>): List<TvInputSourceCandidate> =
        candidates
            .filter {
                it.inputId.isNotBlank() &&
                    it.title.isNotBlank() &&
                    it.uri.isNotBlank() &&
                    it.mimeType.isNotBlank() &&
                    it.handlerPackage.isNotBlank()
            }
            .distinctBy { it.inputId }
            .sortedWith(
                compareByDescending<TvInputSourceCandidate> { it.connected }
                    .thenBy { it.title.lowercase() }
            )
}
