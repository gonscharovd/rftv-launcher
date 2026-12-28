package com.rftv.launcher

import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/** Only physical HDMI/analogue video inputs, with an available handler for the exact URI. */
internal data class TvInputSourceCandidate(
    val inputId: String,
    val title: String,
    val subtitle: String,
    val uri: String,
    val mimeType: String,
    val handlerPackage: String,
    val connected: Boolean,
    val inputType: Int,
    val passthrough: Boolean,
    val parentId: String?
)

internal object TvInputSourcePolicy {
    /** A broken OEM input must not hide otherwise usable physical sockets. */
    fun <T> readIndependently(inputs: List<T>, onError: (Exception) -> Unit,
        read: (T) -> TvInputSourceCandidate?): List<TvInputSourceCandidate> = inputs.mapNotNull { input ->
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        try {
            read(input)
        } catch (error: InterruptedException) {
            throw error
        } catch (error: Exception) {
            onError(error)
            null
        }
    }

    fun physicalKind(inputType: Int, passthrough: Boolean, parentId: String?): String? {
        // A logical HDMI-CEC device is not an additional physical socket.
        if (!passthrough || !parentId.isNullOrBlank()) return null
        return when (inputType) {
            TvInputInfo.TYPE_HDMI -> "HDMI"
            TvInputInfo.TYPE_COMPOSITE, TvInputInfo.TYPE_COMPONENT,
            TvInputInfo.TYPE_SVIDEO, TvInputInfo.TYPE_SCART -> "AV"
            else -> null
        }
    }

    /** Do not display a service/app name as if it were the socket name. */
    fun portTitle(kind: String, reportedLabel: String?): String {
        val label = reportedLabel?.trim().orEmpty()
        val knownLabel = Regex("^" + Regex.escape(kind) + """\s*[-:#]?\s*(\d{1,2})?(?:\s*\((?:e?ARC|CEC)\))?$""", RegexOption.IGNORE_CASE)
            .matchEntire(label)
        val number = knownLabel?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
        // Never derive a socket number from a hardware ID or invent a port.
        return if (number != null) "$kind $number" else kind
    }

    fun connectionLabel(state: Int?): String = when (state) {
        TvInputManager.INPUT_STATE_CONNECTED -> "подключён"
        TvInputManager.INPUT_STATE_CONNECTED_STANDBY -> "в ожидании"
        TvInputManager.INPUT_STATE_DISCONNECTED -> "не подключён"
        else -> "состояние неизвестно"
    }

    // Android reports connection state, not actual decoded video. Standby and
    // unknown are deliberately never marked active.
    fun hasActiveConnection(state: Int?): Boolean = state == TvInputManager.INPUT_STATE_CONNECTED

    fun indicatorColor(active: Boolean): Int = if (active) 0xFF22C55E.toInt() else 0xFF9CA3AF.toInt()

    fun dialogLabel(source: TvInputSourceCandidate): String = source.title

    fun accessibleLabel(source: TvInputSourceCandidate): String =
        if (source.subtitle.isBlank()) source.title else "${source.title}. ${source.subtitle}"

    fun selectable(candidates: List<TvInputSourceCandidate>): List<TvInputSourceCandidate> =
        candidates
            .filter {
                physicalKind(it.inputType, it.passthrough, it.parentId) != null &&
                    it.inputId.isNotBlank() &&
                    it.title.isNotBlank() &&
                    it.uri.isNotBlank() &&
                    it.mimeType == "vnd.android.cursor.item/channel" &&
                    it.handlerPackage.isNotBlank()
            }
            .distinctBy { it.inputId }
            .sortedWith(
                compareByDescending<TvInputSourceCandidate> { it.connected }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.inputId }
            )
}
