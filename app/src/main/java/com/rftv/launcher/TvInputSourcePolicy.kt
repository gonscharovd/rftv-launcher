package com.rftv.launcher

import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/** Physical HDMI/AV and verified built-in TV tuner inputs with an available handler. */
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
    val parentId: String?,
    val builtInTuner: Boolean = false,
    // A documented native TV viewer shortcut, not a physical input ID or signal reading.
    val nativeViewer: Boolean = false
)

/** One visible source row, retaining every genuinely distinct tuner route. */
internal data class TvInputSourceRow(val title: String, val routes: List<TvInputSourceCandidate>) {
    val connected: Boolean get() = routes.any { it.connected }
    val accessibleLabel: String get() = if (routes.size == 1) {
        TvInputSourcePolicy.accessibleLabel(routes.first())
    } else "$title. Выбор режима телевидения"
}

internal object TvInputSourcePolicy {
    // Capability fallback only when this exact, documented system viewer is
    // actually installed, enabled and launchable. No model-name matching.
    // https://github.com/Gathin23/cleanyourtv/blob/main/docs/devices/xiaomi-mitv-mosr1.md
    val knownNativeViewers = listOf("com.mitv.livetv")

    fun nativeFallbackCandidate(packageId: String): TvInputSourceCandidate? =
        if (packageId in knownNativeViewers) TvInputSourceCandidate(
            "native:$packageId", "ТВ", "штатное приложение ТВ · сигнал не определён",
            "", "", packageId, false, TvInputInfo.TYPE_TUNER, false, null,
            nativeViewer = true
        ) else null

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

    fun physicalKind(inputType: Int, passthrough: Boolean, parentId: String?, builtInTuner: Boolean = false): String? {
        // A logical HDMI-CEC device is not an additional physical socket.
        if (!parentId.isNullOrBlank()) return null
        if (inputType == TvInputInfo.TYPE_TUNER) return if (!passthrough && builtInTuner) "ТВ" else null
        if (!passthrough) return null
        return when (inputType) {
            TvInputInfo.TYPE_HDMI -> "HDMI"
            TvInputInfo.TYPE_COMPOSITE, TvInputInfo.TYPE_COMPONENT,
            TvInputInfo.TYPE_SVIDEO, TvInputInfo.TYPE_SCART -> "AV"
            else -> null
        }
    }

    /** Android hardware input IDs end in /HW<number>; ordinary app tuners can also report TYPE_TUNER. */
    fun hasBuiltInTunerEvidence(systemProvider: Boolean, inputId: String, hardwarePermission: Boolean): Boolean =
        systemProvider && (hardwarePermission || Regex("/HW[0-9]+$").containsMatchIn(inputId))

    /** Do not display a service/app name as if it were the socket name. */
    fun portTitle(kind: String, reportedLabel: String?): String {
        val label = reportedLabel?.trim().orEmpty()
        if (kind == "ТВ") return when (label.uppercase(java.util.Locale.ROOT)) {
            "ATV", "ANALOG", "ANALOG TV" -> "ТВ (аналоговое)"
            "DTV", "DIGITAL", "DIGITAL TV" -> "ТВ (цифровое)"
            else -> "ТВ"
        }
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

    // Multiple OEM tuner services can represent the same TV source. Group them
    // without conflating different physical HDMI/AV sockets or losing usable routes.
    fun displayRows(candidates: List<TvInputSourceCandidate>): List<TvInputSourceRow> {
        val sources = selectable(candidates)
        val tuners = sources.filter { it.inputType == TvInputInfo.TYPE_TUNER }
            .distinctBy { Triple(it.handlerPackage, it.uri, it.mimeType) }
        var shownTv = false
        return sources.mapNotNull { source ->
            if (source.inputType != TvInputInfo.TYPE_TUNER) {
                // Canonicalize at the final presentation boundary too. An OEM
                // physical port can be named "ТВ", but only a verified tuner
                // may use that label. Retain the actual distinct input route.
                val kind = physicalKind(source.inputType, source.passthrough, source.parentId)
                    ?: return@mapNotNull null
                val normalized = source.copy(title = portTitle(kind, source.title))
                TvInputSourceRow(normalized.title, listOf(normalized))
            } else if (shownTv) {
                null
            } else {
                shownTv = true
                TvInputSourceRow("ТВ", tuners)
            }
        }
    }

    /**
     * Multiple unlabelled hardware tuner routes can share one television viewer.
     * This is only a candidate for opening its complete native entry, not proof
     * of identical channels. Never remove the original routes from displayRows.
     */
    fun commonUnlabelledTunerViewer(routes: List<TvInputSourceCandidate>): String? {
        if (routes.size < 2 || routes.any {
                !it.builtInTuner || it.nativeViewer || it.title != "ТВ" ||
                    it.inputType != TvInputInfo.TYPE_TUNER || it.passthrough ||
                    it.mimeType != "vnd.android.cursor.dir/channel" || it.uri.isBlank()
            } || selectable(routes).size != routes.size) return null
        return routes.map { it.handlerPackage }.distinct().singleOrNull()
    }

    /** Label alternatives without guessing analogue/digital from an OEM service name. */
    fun tunerChoiceLabels(routes: List<TvInputSourceCandidate>): List<String> {
        val labels = routes.map {
            when (it.title) {
                "ТВ (аналоговое)" -> "Аналоговое ТВ"
                "ТВ (цифровое)" -> "Цифровое ТВ"
                else -> if (it.nativeViewer) "Штатное ТВ" else "ТВ"
            }
        }
        return labels.mapIndexed { index, label ->
            if (labels.count { it == label } > 1) "$label — вариант ${index + 1}" else label
        }
    }

    fun selectable(candidates: List<TvInputSourceCandidate>): List<TvInputSourceCandidate> =
        candidates
            .filter {
                if (it.nativeViewer) {
                    it == nativeFallbackCandidate(it.handlerPackage)
                } else physicalKind(it.inputType, it.passthrough, it.parentId, it.builtInTuner) != null &&
                    it.inputId.isNotBlank() &&
                    it.title.isNotBlank() &&
                    it.uri.isNotBlank() &&
                    it.mimeType == (if (it.builtInTuner && it.inputType == TvInputInfo.TYPE_TUNER) {
                        "vnd.android.cursor.dir/channel"
                    } else "vnd.android.cursor.item/channel") &&
                    it.handlerPackage.isNotBlank()
            }
            .distinctBy { it.inputId }
            .sortedWith(
                compareByDescending<TvInputSourceCandidate> { it.connected }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.inputId }
            )
}
