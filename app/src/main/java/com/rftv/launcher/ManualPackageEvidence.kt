package com.rftv.launcher

/** A report from another build is never an exact device profile or an automatic grant. */
internal object ManualPackageEvidence {
    data class Device(val manufacturer: String, val brand: String, val model: String, val device: String)
    data class Observation(val model: String, val firmware: String)
    data class Assessment(
        val purpose: String? = null,
        val observations: List<Observation> = emptyList(),
        val conflict: Boolean = false
    ) {
        val eligible get() = !conflict && purpose != null && observations.isNotEmpty()
        val examples get() = observations.take(2).joinToString("\n") { "• ${it.model} · ${it.firmware}" }
    }

    // Importer-generated category hints can come solely from a substring of an ID.
    // Only use reviewed descriptions. These two roles were checked against the
    // primary lists for tcl-43s434 and sony-kd-43x8000g. Neither grants access.
    private val reviewedPurposes = mapOf(
        "com.google.android.feedback" to "Отправка отзывов и отчётов о сбоях в Google.",
        "com.google.android.tv.bugreportsender" to "Отправка отчётов об ошибках Android TV."
    )

    fun assess(
        packageId: String,
        profiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
        device: Device
    ): Assessment {
        val reports = profiles.mapNotNull { profile ->
            profile.packages.firstOrNull { it.packageName == packageId }?.let { profile to it }
        }
        if (reports.any { it.second.observedRisk in setOf("Критический", "Высокий") }) {
            return Assessment(conflict = true)
        }
        val purpose = reports.firstOrNull {
            it.second.observedRisk == "Низкий" && it.second.description.isNotBlank()
        }?.second?.description ?: reviewedPurposes[packageId] ?: return Assessment()
        val matching = reports.map { it.first }.filter { profile ->
            val maker = profile.manufacturer?.trim().orEmpty()
            maker.isNotEmpty() && listOf(device.manufacturer, device.brand).any { maker.equals(it.trim(), true) } &&
                !profile.model.isNullOrBlank() && !profile.firmware.isNullOrBlank() &&
                packageId in profile.rebootCheckedPackages
        }.distinctBy { it.id }.distinctBy { it.model to it.firmware }
        // A report for the same model is relevant even when the build differs.
        // For related models require corroboration on a second configuration.
        if (matching.size < 2 && matching.none {
                it.model.equals(device.model, true) ||
                    (!it.device.isNullOrBlank() && it.device.equals(device.device, true))
            }) return Assessment(purpose)
        return Assessment(purpose, matching.map { Observation(it.title, it.firmware.orEmpty()) })
    }

    private val checked = Regex("(^|[;,.]\\s*)reboot-checked([;,.]|$)", RegexOption.IGNORE_CASE)
    private val adverse = Regex("untested|not tested|re-enabled|bootloop|boot loop|breaks? |failed|unsafe|do not disable", RegexOption.IGNORE_CASE)

    fun acceptsReport(id: String, source: String, type: String, firmware: String?, notes: String): Boolean =
        id.matches(Regex("[a-zA-Z0-9_-]+")) &&
            source == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/$id" &&
            type == "upstream_owner_debloat_record" && firmware != null &&
            firmware.firstOrNull()?.isLetterOrDigit() == true && firmware.any { it.isDigit() } &&
            checked.containsMatchIn(notes) && !adverse.containsMatchIn(notes)
}
