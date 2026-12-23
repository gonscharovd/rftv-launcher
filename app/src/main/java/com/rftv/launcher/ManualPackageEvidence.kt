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
        "com.android.printspooler" to "Системная очередь печати и сохранение через диалог печати в PDF.",
        "com.google.android.feedback" to "Отправка отзывов и отчётов о сбоях в Google.",
        "com.google.android.tv.bugreportsender" to "Отправка отчётов об ошибках Android TV.",
        "ru.sberdevices.starcleaner" to "Экран очистки памяти Sber TV.",
        // Reviewed against the primary at30a6/pb766 lists and their README, not
        // importer name heuristics which mislabel music as an updater.
        "ru.sberdevices.music" to "Музыка Звук. Отключение убирает музыкальное приложение.",
        "ru.sberdevices.videos" to "Каталог видео Sber. Отключение убирает этот каталог.",
        "ru.sberdevices.sberplay" to "Игровой сервис SberPlay. Игры сервиса станут недоступны.",
        "ru.sberdevices.starbrowser" to "Браузер Salute. Веб-страницы через него перестанут открываться.",
        "ru.sberdevices.starlivetv" to "Онлайн-каналы Sber. Отключение убирает сервис онлайн-ТВ.",
        "com.salute.star" to "Приложение умного дома Sber. Управление устройствами через него будет недоступно."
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
            maker.isNotEmpty() &&
                !profile.model.isNullOrBlank() && !profile.firmware.isNullOrBlank() &&
                packageId in profile.rebootCheckedPackages
        }.distinctBy { it.id }.distinctBy { Triple(it.manufacturer?.lowercase(), it.model?.lowercase(), it.firmware) }
        // A shared hardware identity on the same maker is relevant across builds.
        // Otherwise require independent configurations, including across manufacturers.
        if (matching.size < 2 && matching.none { profile ->
                listOf(device.manufacturer, device.brand).any {
                    !it.isBlank() && profile.manufacturer.equals(it.trim(), true)
                } && (profile.model.equals(device.model, true) ||
                    (!profile.device.isNullOrBlank() && profile.device.equals(device.device, true)))
            }) return Assessment(purpose)
        return Assessment(purpose, matching.map { Observation(it.title, it.firmware.orEmpty()) })
    }

    // Reviewed against both README and top-level debloat.txt in the pinned catalogue
    // revision. The author identifies specific packages re-enabled by the firmware.
    // Do not treat that board-wide note as disproving other entries or trust the rest.
    fun reviewedReportPackages(id: String, firmware: String?, notes: String): Set<String> =
        if (id == "sber-salute-tv-pb766" && firmware == "RP1A.200720.011 (2026-06-11)" &&
            checked.containsMatchIn(notes)) {
            // The upstream README names five packages re-enabled on reboot,
            // and four installed during the run. None is added here. Only
            // reviewed primary entries affected by neither observation count.
            setOf(
                "ru.sberdevices.survey", "ru.sberdevices.bugreporter", "ru.sberdevices.starcleaner",
                "ru.sberdevices.music", "ru.sberdevices.videos", "ru.sberdevices.starlivetv",
                "ru.sberdevices.sberplay", "ru.sberdevices.starbrowser", "com.salute.star"
            )
        } else emptySet()

    private val checked = Regex("(^|[;,.]\\s*)reboot-checked([;,.]|$)", RegexOption.IGNORE_CASE)
    private val adverse = Regex("untested|not tested|re-enabled|bootloop|boot loop|breaks? |failed|unsafe|do not disable", RegexOption.IGNORE_CASE)

    fun acceptsReport(id: String, source: String, type: String, firmware: String?, notes: String): Boolean =
        id.matches(Regex("[a-zA-Z0-9_-]+")) &&
            source == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/$id" &&
            type == "upstream_owner_debloat_record" && firmware != null &&
            firmware.firstOrNull()?.isLetterOrDigit() == true && firmware.any { it.isDigit() } &&
            checked.containsMatchIn(notes) && !adverse.containsMatchIn(notes)
}
