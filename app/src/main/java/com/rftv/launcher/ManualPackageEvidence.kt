package com.rftv.launcher

/** A report from another build is never an exact device profile or an automatic grant. */
internal object ManualPackageEvidence {
    data class Device(val manufacturer: String, val model: String, val board: String, val firmware: List<String>, val installedPackages: Set<String> = emptySet(),
                      val deviceCode: String = "", val sdk: Int = 0, val buildId: String = "", val incremental: String = "")
    data class Observation(val model: String, val firmware: String, val compatibility: String = "", val rebootChecked: Boolean = true, val ownerRunConfirmed: Boolean = true)
    data class Assessment(
        val purpose: String? = null,
        val observations: List<Observation> = emptyList(),
        val conflict: Boolean = false
    ) {
        val eligible get() = !conflict && observations.isNotEmpty()
        val onlyOwnerRun get() = observations.isNotEmpty() && observations.none { it.rebootChecked }
        // Unqualified list entries do NOT provide independent corroboration for
        // dependencies on protected consumers, even if hundreds of lists mention them.
        val capabilityFirmwares get() = observations.filter { it.ownerRunConfirmed || it.rebootChecked }
            .map { it.firmware }.toSet().ifEmpty { if (eligible) setOf("owner-list-only") else emptySet() }
        val examples get() = observations.take(2).joinToString("\n") { "• ${it.model} · ${it.firmware} (${it.compatibility}; ${if (it.rebootChecked) "с перезагрузкой" else if (it.ownerRunConfirmed) "проверка владельцем" else "список владельца"})" }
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

    private data class Nearby(val rank: Int, val reason: String)
    private val commonNamespaces = setOf("com.android", "com.google", "android.ext", "com.mediatek",
        "com.qualcomm", "org.chromium", "com.amazon", "com.netflix", "com.microsoft")
    private fun family(id: String): String = id.split('.').take(2).joinToString(".")
    private fun comparable(a: String?, b: String): Boolean =
        !a.isNullOrBlank() && b.isNotBlank() && a.trim().equals(b.trim(), true)

    private fun nearby(profile: CleanYourTvReferenceDatabase.ProfileReference, device: Device): Nearby? {
        val primary = (profile.primaryPackages + profile.ownerListedPackages).ifEmpty { profile.rebootCheckedPackages + profile.ownerTestedPackages }
        if (primary.isEmpty() || device.installedPackages.isEmpty()) return null
        val overlap = primary.intersect(device.installedPackages)
        val sameMaker = comparable(profile.manufacturer, device.manufacturer)
        val sameBoard = comparable(profile.board, device.board)
        val sameModel = comparable(profile.model, device.model) ||
            (device.model.length >= 5 && device.model.any { it.isDigit() } &&
                profile.model?.let {
                    Regex("(?<![A-Za-z0-9_-])${Regex.escape(device.model.trim())}(?![A-Za-z0-9_-])",
                        RegexOption.IGNORE_CASE).containsMatchIn(it)
                } == true)
        val sameDevice = device.deviceCode.length >= 4 && comparable(profile.device, device.deviceCode)
        if (sameMaker && (sameBoard || sameModel || sameDevice) && overlap.isNotEmpty())
            return Nearby(10000 + overlap.size, "общий производитель и плата/модель; ${overlap.size}/${primary.size}")
        // A generic OEM string from a SoC is common on rebranded TVs. Require a substantial
        // exact package-family footprint, not a lone shared app or ordinary Android packages.
        val dominant = primary.groupBy(::family).entries
            .filter { (name, ids) -> name !in commonNamespaces && ids.size >= 3 && ids.size * 3 >= primary.size }
            .mapNotNull { (name, ids) ->
                val matches = ids.count { it in device.installedPackages }
                if (matches >= 3 && matches * 2 >= ids.size) Triple(name, matches, ids.size) else null
            }.maxByOrNull { it.second }
        if (dominant != null) return Nearby(1000 + dominant.second * 10 + overlap.size,
            "${dominant.first}: ${dominant.second}/${dominant.third}; ${overlap.size}/${primary.size}")
        if (sameMaker && overlap.size >= 3 && overlap.size * 3 >= primary.size)
            return Nearby(100 + overlap.size, "общий производитель; ${overlap.size}/${primary.size}")
        return null
    }
    fun assess(
        packageId: String,
        profiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
        device: Device
    ): Assessment {
        val reports = profiles.mapNotNull { profile ->
            profile.packages.firstOrNull { it.packageName == packageId }?.let { profile to it }
        }
        // HIGH/critical ratings come from curated records. Generated labels and
        // category guesses do not establish either a conflict or a safe purpose.
        val conflict = reports.any { it.second.observedRisk in setOf("Критический", "Высокий") } ||
            profiles.any { packageId in it.keepPackages }
        val purpose = reviewedPurposes[packageId] ?: reports.firstOrNull {
            it.second.observedRisk == "Низкий" && it.second.description.isNotBlank()
        }?.second?.description
        val matching = reports.map { it.first }.filter { profile ->
            !profile.manufacturer.isNullOrBlank() && !profile.model.isNullOrBlank() &&
                (packageId in profile.ownerListedPackages || (!profile.firmware.isNullOrBlank() && packageId in (profile.rebootCheckedPackages + profile.ownerTestedPackages)))
        }.mapNotNull { profile -> nearby(profile, device)?.let { profile to it } }
            .sortedByDescending { it.second.rank }
            .distinctBy { (profile, _) -> listOf(profile.manufacturer, profile.model, profile.firmware).map { it?.trim()?.lowercase() } }
        return Assessment(purpose, matching.map { (profile, match) -> Observation(profile.title, profile.firmware?.takeIf { it.any(Char::isDigit) } ?: "прошивка не уточнена", match.reason, !profile.firmware.isNullOrBlank() && packageId in profile.rebootCheckedPackages, !profile.firmware.isNullOrBlank() && packageId in (profile.rebootCheckedPackages + profile.ownerTestedPackages)) }, conflict)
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
    private val positiveOwnerRun = Regex("\\b(?:tested the day of the debloat|tested after debloat|tested and working|debloat (?:works|working|was tested)|debloat and (?:the )?launcher work|confirmed working after debloat)\\b", RegexOption.IGNORE_CASE)
    private val adverse = Regex("untested|not tested|re-enabled|bootloop|boot loop|breaks? |failed|unsafe|do not disable", RegexOption.IGNORE_CASE)

    // The pinned upstream examples README defines active debloat lines as an owner's
    // tested list. Missing "reboot-checked" prose is not proof of no evidence.
    // These records stay individual/manual unless stronger exact evidence exists.
    fun acceptsOwnerList(id: String, source: String, type: String, notes: String): Boolean =
        id.matches(Regex("[a-zA-Z0-9_-]+")) &&
            source == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/$id" &&
            type == "upstream_owner_debloat_record" &&
            !Regex("\\b(?:untested list|not tested on (?:this|the) (?:tv|device)|proposed list|not applied)\\b",
                RegexOption.IGNORE_CASE).containsMatchIn(notes)

    fun acceptsExactReport(id: String, source: String, type: String, firmware: String?, notes: String): Boolean =
        acceptsReport(id, source, type, firmware, notes) &&
            !Regex("\\b(?:provisional|one.session|single.session|one day|two hours|not.*soak|by choice|owner.s choice)\\b",
                RegexOption.IGNORE_CASE).containsMatchIn(notes)

    fun acceptsReport(id: String, source: String, type: String, firmware: String?, notes: String): Boolean =
        id.matches(Regex("[a-zA-Z0-9_-]+")) &&
            source == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/$id" &&
            type == "upstream_owner_debloat_record" && firmware != null &&
            firmware.firstOrNull()?.isLetterOrDigit() == true && firmware.any { it.isDigit() } &&
            checked.containsMatchIn(notes) && !adverse.containsMatchIn(notes) && !Regex("\\b(?:not|never) reboot-checked\\b", RegexOption.IGNORE_CASE).containsMatchIn(notes)

    fun acceptsOwnerRun(id: String, source: String, type: String, firmware: String?, notes: String): Boolean =
        id.matches(Regex("[a-zA-Z0-9_-]+")) &&
            source == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/$id" &&
            type == "upstream_owner_debloat_record" && firmware != null &&
            firmware.firstOrNull()?.isLetterOrDigit() == true && firmware.any { it.isDigit() } &&
            positiveOwnerRun.containsMatchIn(notes) && !adverse.containsMatchIn(notes)
}
