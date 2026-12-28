package com.rftv.launcher

/** A report from another build is never an exact device profile or an automatic grant. */
internal object ManualPackageEvidence {
    data class Device(val manufacturer: String, val model: String, val board: String, val firmware: List<String>, val installedPackages: Set<String> = emptySet(),
                      val deviceCode: String = "", val sdk: Int = 0, val buildId: String = "", val incremental: String = "",
                      val brand: String = "", val fingerprint: String = "", val product: String = "")
    data class Observation(val model: String, val firmware: String, val compatibility: String = "", val rebootChecked: Boolean = true, val ownerRunConfirmed: Boolean = true,
                           val profileId: String = "", val basis: DecisionTrace.MatchBasis = DecisionTrace.MatchBasis.UNSPECIFIED,
                           val overlap: Int = 0, val total: Int = 0, val vendorMatches: Int? = null,
                           val firmwareKey: String = firmware)
    data class Assessment(
        val purpose: String? = null,
        val observations: List<Observation> = emptyList(),
        val conflict: Boolean = false,
        val exactConflict: Boolean = conflict,
        val riskProfile: String? = null,
        val keepProfile: String? = null,
        val keepIfUsed: Boolean = false,
        val variantRejected: Boolean = false
    ) {
        val eligible get() = !conflict && observations.isNotEmpty()
        val sparsePrimary get() = observations.any {
            it.basis == DecisionTrace.MatchBasis.PRODUCT_REBOOT || it.basis == DecisionTrace.MatchBasis.OEM_REBOOT ||
                it.basis == DecisionTrace.MatchBasis.PREFIX_REBOOT || it.basis == DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT
        }
        val onlyOwnerRun get() = observations.isNotEmpty() && observations.none { it.rebootChecked }
        val variantEvidence get() = observations.any { it.basis == DecisionTrace.MatchBasis.VARIANT_REBOOT }
        val independentApp get() = observations.any { it.basis == DecisionTrace.MatchBasis.INDEPENDENT_APP }
        val strictManual get() = sparsePrimary || keepIfUsed || variantEvidence || independentApp
        val platformFeature get() = observations.any { it.basis == DecisionTrace.MatchBasis.PLATFORM_FEATURE_REBOOT }
        // Unqualified list entries do NOT provide independent corroboration for
        // dependencies on protected consumers, even if hundreds of lists mention them.
        val capabilityFirmwares get() = if (strictManual || platformFeature) emptySet() else observations.filter { it.ownerRunConfirmed || it.rebootChecked }
            // Retail siblings can have different display labels for the same
            // recorded fingerprint. Count a proven firmware once, not once per SKU.
            .map { it.firmwareKey.trim() }.filter { it.isNotBlank() }.toSet()
            .ifEmpty { if (eligible) setOf("owner-list-only") else emptySet() }
        val examples get() = observations.take(2).joinToString("\n") { "• ${it.model} · ${it.firmware} (${it.compatibility}; ${if (it.rebootChecked) "с перезагрузкой" else if (it.ownerRunConfirmed) "проверка владельцем" else "список владельца"})" }
    }

    // Importer-generated category hints can come solely from a substring of an ID.
    // Only use reviewed descriptions. These two roles were checked against the
    // primary lists for tcl-43s434 and sony-kd-43x8000g. Neither grants access.
    private val reviewedPurposes = mapOf(
        "com.android.printspooler" to "Системная очередь печати и сохранение через диалог печати в PDF.",
        "com.google.android.feedback" to "Отправка отзывов и отчётов о сбоях в Google.",
        "com.google.android.tv.bugreportsender" to "Отправка отчётов об ошибках Android TV.",
        // Pinned upstream primary-list comments: common functional descriptions,
        // not an assessment of whether disabling these features is safe.
        "com.google.android.play.games" to "Google Play Игры: игровой профиль, достижения и вход в некоторые игры.",
        "com.google.android.partnersetup" to "Компонент Google для учёта партнёрских приложений и их источников установки.",
        "com.google.android.videos" to "Google TV / Play Фильмы: каталог фильмов и покупок Google.",
        "com.google.android.youtube.tvmusic" to "YouTube Music для ТВ: музыка, отдельный экран или ярлык музыкального сервиса YouTube.",
        "com.google.android.tvrecommendations" to "Рекомендации и подборки контента на штатном главном экране Android TV.",
        "com.google.android.tungsten.setupwraith" to "Первоначальная настройка Google TV и восстановление главного экрана. Может владеть сохранённой сетью Wi-Fi или данными трансляции; важный системный компонент.",
        "com.google.android.syncadapters.calendar" to "Синхронизация календаря Google с учётной записью.",
        "com.google.android.katniss" to "Google Ассистент и голосовой поиск с пульта; связан с кнопкой микрофона.",
        "com.android.tv.feedbackconsent" to "Диалог согласия на отправку отзывов и диагностических данных Android TV.",
        "com.google.android.backdrop" to "Заставка Google с фотографиями и фоновыми изображениями.",
        "com.android.adservices.api" to "Системные API Android Privacy Sandbox для рекламных тем и атрибуции.",
        "com.google.android.marvin.talkback" to "TalkBack: озвучивание интерфейса для людей с нарушениями зрения. Может быть необходим пользователю.",
        "fusion.android.tv.demo" to "На части ТВ — магазинный демонстрационный режим. На отдельных моделях связан с кнопкой выбора входа; назначение зависит от прошивки.",
        "com.google.android.onetimeinitializer" to "Компонент первоначальной инициализации сервисов Google.",
        "com.android.ondevicepersonalization.services" to "Системная служба персонализации на устройстве, в том числе рекламной.",
        "com.android.federatedcompute.services" to "Системная служба распределённых вычислений для функций персонализации и обучения на устройствах.",
        "com.tcl.esticker" to "Электронные магазинные наклейки и демонстрационные баннеры TCL.",
        "com.google.android.apps.tv.dreamx" to "Режим Ambient / фотозаставка Google TV. Может быть связан с текущей заставкой.",
        "com.google.android.apps.tv.launcherx" to "Штатный главный экран Google TV. Системная оболочка, не обычное фоновое приложение.",
        "com.amazon.amazonvideo.livingroom" to "Клиент Amazon Prime Video для телевизора.",
        "com.tcl.messagebox" to "Сообщения и рекламные уведомления TCL.",
        "android.autoinstalls.config.google.gtvpai" to "Конфигурация предложений и автоматической установки партнёрских приложений Google TV.",
        "com.tcl.waterfall.overseas" to "Портал веб-видео и рекомендаций фильмов TCL.",
        "com.mstar.android.tv.disclaimercustomization" to "Экран юридических условий и уведомлений при первоначальной настройке ТВ.",
        "com.tcl.usercenter" to "Учётная запись TCL и напоминания о входе в неё.",
        "com.tcl.partnercustomizer" to "Настройка партнёрских рядов и рекомендаций на штатном экране TCL; на отдельных ТВ связана с фирменной кнопкой пульта.",
        "com.google.android.apps.mediashell" to "Встроенный Chromecast: принимает трансляции с телефона и других устройств.",
        "com.tcl.guard" to "TGuard: обслуживание, управление приложениями и диагностическая информация TCL. Набор функций меняется между прошивками.",
        "com.google.android.tvlauncher" to "Штатный главный экран Android TV.",
        "com.tcl.tv.tclhome_passive" to "Компонент размещения рекомендаций и фирменного контента TCL на главном экране при запуске.",
        "com.google.android.leanbacklauncher.recommendations" to "Сервис рекомендаций для прежнего главного экрана Android TV.",
        "com.android.providers.calendar" to "Системное хранилище событий календаря, доступное другим приложениям.",
        "com.qterics.da.product" to "Агент Qterics для управления устройством и диагностики. В отдельных прошивках используется для поддержки и телеметрии.",
        "com.sony.dtv.da.service" to "Фирменная служба диагностики и удалённой поддержки Sony.",
        "com.tcl.bi" to "Сбор аналитических и диагностических данных TCL.",
        "com.android.dreams.basic" to "Стандартная заставка Android, включая простую цветную анимацию.",
        "com.miui.tv.analytics" to "Аналитика использования телевизора Xiaomi и диагностическая статистика.",
        "com.tcl.smartalexa" to "Интеграция голосового помощника Amazon Alexa на TCL.",
        "com.google.android.tts" to "Преобразование текста в речь Google. Используется озвучиванием, TalkBack и другими функциями доступности.",
        "com.android.wallpaperbackup" to "Системное резервное копирование и восстановление обоев.",
        "com.tcl.logkit" to "Сбор и отправка технических журналов TCL.",
        "com.sony.dtv.sonyselect" to "Sony Select: фирменный каталог и витрина рекомендаций приложений Sony.",
        "ru.sberdevices.starcleaner" to "Экран очистки памяти Sber TV.",
        // Reviewed against the primary at30a6/pb766 lists and their README, not
        // importer name heuristics which mislabel music as an updater.
        "ru.sberdevices.music" to "Музыка Звук. Отключение убирает музыкальное приложение.",
        "ru.sberdevices.videos" to "Каталог видео Sber. Отключение убирает этот каталог.",
        "ru.sberdevices.sberplay" to "Игровой сервис SberPlay. Игры сервиса станут недоступны.",
        "ru.sberdevices.starbrowser" to "Браузер Salute. Веб-страницы через него перестанут открываться.",
        "ru.sberdevices.starlivetv" to "Онлайн-каналы Sber. Отключение убирает сервис онлайн-ТВ.",
        "com.salute.star" to "Приложение умного дома Sber. Управление устройствами через него будет недоступно.",
        // CleanYourTV primary debloat.txt at d91ee8b08864e39164218bc880ddebe323ac41c1.
        // AT30A6 / T5D / PB766. Device-specific effects are attributed to the observed unit.
        "ru.sberdevices.survey" to "Опросы на Sber TV.",
        "ru.sberdevices.openbeta" to "Программа бета-тестирования Sber TV.",
        "ru.sberdevices.gamepad.service" to "Заглушка службы геймпада в списках AT30A6 и T5D. На тестовом T5D геймпад не использовали. Отключение может повлиять на управление геймпадом.",
        "ru.sberdevices.smarthome.promo" to "Промо-блок умного дома Sber. Само управление устройствами доступно через отдельное приложение.",
        "ru.sberdevices.subscriptions" to "Подписки SberPrime. На PB766 пакет снова включился при загрузке.",
        "ru.sberdevices.huaweicast" to "Huawei Cast Plus: трансляция экрана на телевизор.",
        // TCL 43C645 and FFalcon 65S585C Pro.
        "com.tcl.channelplus" to "TCL Live: бесплатные интернет-каналы FAST IPTV с рекламой. На TCL 43C645 использует собственный ТВ-вход.",
        "com.tcl.ocean.instructions" to "Экранная инструкция TCL.",
        "com.tcl.ui_mediaCenter" to "Медиаплеер TCL для воспроизведения файлов с USB-накопителя.",
        "com.google.android.tv.assistant" to "На TCL 43C645 это служба светодиода ассистента. На других моделях назначение может отличаться.",
        "com.tcl.repairguide" to "Справочник по ремонту и обслуживанию.",
        "com.tcl.useragreement" to "Всплывающее окно пользовательского соглашения TCL.",
        "android.autoinstalls.config.tcl.device" to "Конфигурация автоустановки предустановленных приложений при первом запуске TCL.",
        // Sony BRAVIA VH1, Karbonn SWTV-20AE and Redmi ANTL0.
        "tv.samba.ssm" to "Samba TV: распознавание контента на экране телевизора.",
        "com.sony.dtv.customersupport" to "Плитка справки и поддержки Sony.",
        "com.Smartdevice.emanual" to "Экранная инструкция телевизора.",
        "com.netflix.ninja" to "Netflix для телевизора: просмотр фильмов и сериалов.",
        "com.xm.webcontent" to "Контейнер WebView и React Native для промо. На Redmi ANTL0 загружает в том числе рекламу заставки.",
        // Pinned primary lists, d91ee8b08864e39164218bc880ddebe323ac41c1:
        // Sber AT30A6/PB766/T5D and Artel 43D1200B. Descriptions only, not safety grants.
        "ru.sberdevices.bugreporter" to "StarBugReporter: отправка технических отчётов об ошибках Sber TV.",
        "ru.sberdevices.starprofile" to "Профили пользователей Sber TV. Системные службы могут зависеть от них.",
        "ru.sberdevices.starscreensaver" to "Штатная заставка Sber TV и её изображения. Может быть выбранной системной заставкой.",
        "ru.sberdevices.startube" to "Клиент YouTube от Sber, в отдельных прошивках доступен только из штатной оболочки.",
        "ru.sberdevices.starkidsroom.prod" to "Детская комната Sber TV: отдельный экран с детским контентом.",
        "ru.sberdevices.parentcontrol" to "Родительский контроль Sber TV и ограничения для детей.",
        "ru.sberdevices.starmarket" to "Фирменный каталог приложений Sber. На отдельных ТВ необходим для установки и обновления приложений.",
        "ru.sberdevices.tv" to "Настройка провайдеров телеканалов и программы передач Sber. Не следует считать обычным видеосервисом.",
        "ru.sberdevices.rcfupdater" to "Обновление прошивки пульта Sber. Может быть важно для работы и поддержки пульта.",
        "ru.sberdevices.services" to "Платформенная служба Sber, в том числе голосовой помощник Салют и обязательные компоненты.",
        "ru.sberdevices.services.core" to "Ядро платформенной службы Sber и механизм обновления.",
        "ru.sberdevices.assistant" to "Голосовой помощник Салют на телевизоре.",
        "ru.sberdevices.tvinputs" to "Системный компонент Sber для HDMI и AV, в том числе меню источников сигнала.",
        "ru.sberdevices.app.starkeyboard" to "Штатная экранная клавиатура Sber TV.",
        "ru.sberdevices.webview" to "Поставщик WebView Sber: отображение веб-страниц внутри других приложений.",
        "ru.sberdevices.updater" to "Механизм обновления прошивки Sber TV по сети.",
        "com.yandex.browser.tv" to "Яндекс Браузер для телевизора. Может содержать механизм входа в аккаунт.",
        "com.yandex.android.advid" to "Компонент рекламного идентификатора Яндекса.",
        "com.yandex.tv.bugreportsender" to "Отправка отчётов об ошибках Яндекс ТВ.",
        "com.yandex.tv.daydream" to "Видеозаставка Яндекс ТВ. Может быть выбрана в системных настройках.",
        "com.yandex.tv.webplayer" to "Веб-плеер Яндекс ТВ для воспроизведения содержимого.",
        "com.yandex.tv.alice" to "Голосовой помощник Алиса на телевизоре.",
        "com.yandex.tv.music" to "Яндекс Музыка для телевизора.",
        "com.yandex.tv.videoplayer" to "Видеоплеер Яндекс ТВ, на Artel 43D1200B также для потоков камер умного дома.",
        "com.yandex.tv.input.efir" to "Интернет-каналы Эфир Яндекс и программа передач. Роль источника ТВ зависит от прошивки.",
        "com.cultraview.newfilemanager" to "На Artel 43D1200B — файловый менеджер и воспроизведение медиа с USB.",
        "com.mediatek.androidbox" to "На Artel 43D1200B и Sber PB766 — приёмник Miracast (WFDSinkTest), трансляция экрана.",
        // Pinned upstream eb7624: actual Telia DV8919X and TCL C1 reports plus
        // explicit Sony/Sharp/Vidda KEEP comments. These are descriptions only.
        "com.ref.devicedataexport" to "На Telia DV8919X — экспорт данных устройства. Назначение на других моделях не подтверждено.",
        "com.sdmc.bugtracker" to "На Telia DV8919X — компонент сбора данных об ошибках и диагностике.",
        "com.sdmc.leakbackcustomer" to "На Telia DV8919X — настройка партнёрского содержимого штатного лаунчера.",
        "android.autoinstalls.config.sdmc" to "Конфигурация предложений и автоматической установки приложений SDMC через Google Play.",
        "com.sdmc.autorunapp" to "На Telia DV8919X запускает приложение оператора при включении ТВ-приставки.",
        "com.sdmc.hwinfo" to "На Telia DV8919X — заводская диагностика и сведения об оборудовании; содержит FactoryReceiver. Не открывай заводские меню.",
        "com.sdmc.GlobalKey" to "На приставках SDMC обрабатывает фирменные кнопки приложений на пульте. Их работа может зависеть от установленного приложения.",
        "com.sdmc.tms" to "На Telia DV8919X — системное управление приставкой и сетевые/сервисные операции, включая обновления.",
        "com.sdmc.tms.daemon" to "На Telia DV8919X — фоновая часть системного управления оборудованием и обновлениями.",
        "com.sdmc.kt" to "На TCL C1 — управление проекцией: фокус, автофокус, коррекция трапеции, зум и защита глаз.",
        "com.sdmc.service" to "На TCL C1 — обработка глобальных кнопок пульта и событий питания.",
        "com.sdmc.btservice" to "На TCL C1 — сопряжение Bluetooth-пульта.",
        "com.sdmc.remotecontrolservice" to "На TCL C1 — системная служба ввода с пульта.",
        "com.google.android.tv.remote.service" to "На Google TV 14 — связь с физическим пультом, микрофоном и средствами ввода. Важная системная функция.",
        "com.mediatek.agent" to "На проверенных Sony синхронизирует часовой пояс Android с эфирным ТВ. На других моделях назначение может отличаться.",
        "com.mediatek.android.leanbacklauncher.partnercustomizer" to "На Sharp 2K EU связан с иконками источников сигнала и Wi-Fi штатного главного экрана.",
        "com.hisense.usbupgrade" to "На Vidda MT9653 — компонент обновления прошивки; в отчёте владельца оставлен включённым."
    )

    fun reviewedPurpose(packageId: String): String? = reviewedPurposes[packageId]

    internal data class Nearby(val rank: Int, val reason: String, val basis: DecisionTrace.MatchBasis,
                              val overlap: Int, val total: Int, val vendorMatches: Int? = null)
    // An ordinary Android/Google, SoC, or streaming app can be present on unrelated TVs.
    // These packages contribute to total overlap, not to the evidence of a shared OEM.
    private val platformPrefixes = listOf("android.", "com.android.", "fusion.android.",
        "com.mediatek.", "com.mstar.", "com.mtk.", "mediatek.", "com.qualcomm.", "com.qti.",
        "com.realtek.", "com.rtk.", "com.amlogic.", "com.droidlogic.", "com.meson.")
    private val genericPrefixes = platformPrefixes + listOf("com.google.", "org.chromium.", "com.amazon.", "com.netflix.", "com.disney.", "com.spotify.",
        "com.apple.", "tv.pluto.", "com.tubitv.", "com.wbd.", "com.hbo.", "com.peacock.",
        "com.fubo.", "com.hulu.", "com.tencent.", "com.iqiyi.", "com.facebook.",
        "com.rakuten.", "com.plexapp.", "com.deezer.", "com.dazn.", "com.crunchyroll.",
        "com.cbs.", "com.espn.", "org.videolan.", "org.smarttube.", "org.xbmc.",
        "com.microsoft.", "com.yandex.")
    private fun isGeneric(id: String): Boolean {
        val normalized = id.lowercase(java.util.Locale.ROOT)
        return normalized == "android" || genericPrefixes.any { normalized.startsWith(it) }
    }
    private fun family(id: String): String = id.lowercase(java.util.Locale.ROOT).split('.').take(2).joinToString(".")
    private fun comparable(a: String?, b: String): Boolean =
        !a.isNullOrBlank() && b.isNotBlank() && a.trim().equals(b.trim(), true)
    private fun sameMaker(profile: CleanYourTvReferenceDatabase.ProfileReference, device: Device): Boolean =
        comparable(profile.manufacturer, device.manufacturer) || comparable(profile.manufacturer, device.brand)

    private fun nearby(profile: CleanYourTvReferenceDatabase.ProfileReference, device: Device): Nearby? {
        // Match the source list as a whole; additional variants are positive evidence
        // but must not inflate or dilute the primary hardware footprint.
        val primary = profile.primaryPackages.ifEmpty { profile.ownerListedPackages }
            .ifEmpty { profile.rebootCheckedPackages + profile.ownerTestedPackages }
        if (primary.isEmpty() || device.installedPackages.isEmpty()) return null
        val overlap = primary.intersect(device.installedPackages)
        if (overlap.isEmpty()) return null
        val maker = sameMaker(profile, device)
        // Android product properties can differ from the marketing name and OEM label.
        // Match all three, and require a meaningful actual footprint: no single generic
        // model string or shared SoC is sufficient. This remains manual evidence only.
        if (sameProduct(profile, device) && overlap.size >= 2 && overlap.size * 4 >= primary.size)
            return Nearby(11000 + overlap.size, "совпадают системные данные модели и устройства; ${overlap.size}/${primary.size}",
                DecisionTrace.MatchBasis.IDENTITY, overlap.size, primary.size)
        val sameBoard = comparable(profile.board, device.board)
        val sameModel = comparable(profile.model, device.model) ||
            (device.model.length >= 5 && device.model.any { it.isDigit() } &&
                profile.model?.let {
                    Regex("(?<![A-Za-z0-9_-])${Regex.escape(device.model.trim())}(?![A-Za-z0-9_-])",
                        RegexOption.IGNORE_CASE).containsMatchIn(it)
                } == true)
        val sameDevice = device.deviceCode.length >= 4 && comparable(profile.device, device.deviceCode)
        if (maker && (sameBoard || sameModel || sameDevice))
            return Nearby(10000 + overlap.size, "совпадают производитель и плата/модель; ${overlap.size}/${primary.size}",
                DecisionTrace.MatchBasis.IDENTITY, overlap.size, primary.size)

        // Similarity follows the useful principle of TestOS: count actual vendor
        // package IDs across the source list, not just model name or one namespace.
        // Require independent evidence from related packages; never match a foreign
        // TV from generic Android packages or one shared streaming application.
        val specific = primary.filterNot(::isGeneric)
        val specificMatches = specific.filter { it in device.installedPackages }
        val families = specific.groupBy(::family)
        val matchingFamilies = families.mapNotNull { (name, ids) ->
            val count = ids.count { it in device.installedPackages }
            if (count >= 2 && count * 2 >= ids.size) Triple(name, count, ids.size) else null
        }
        val familyMatchCount = matchingFamilies.sumOf { it.second }
        val vendorCoverage = specificMatches.size * 100 / specific.size.coerceAtLeast(1)
        val totalCoverage = overlap.size * 100 / primary.size
        val strongSingleFamily = matchingFamilies.any { it.second >= 3 && it.third * 3 >= primary.size }
        val strongCombined = specificMatches.size >= 4 && familyMatchCount >= 4 &&
            vendorCoverage >= 40 && totalCoverage >= 25
        val manufacturerWithFootprint = maker && specificMatches.size >= 2 &&
            overlap.size >= 3 && totalCoverage >= 25
        if (!strongSingleFamily && !strongCombined && !manufacturerWithFootprint) return null
        val score = specificMatches.size * 85 + vendorCoverage * 2 +
            (if (maker) 140 else 0) + totalCoverage / 2 -
            (specific.size - specificMatches.size) * 12
        val detail = matchingFamilies.sortedByDescending { it.second }.take(3)
            .joinToString(", ") { "${it.first}: ${it.second}/${it.third}" }
        return Nearby(1000 + score.coerceAtLeast(0),
            "совпадают ${overlap.size}/${primary.size} пакетов, из них ${specificMatches.size} фирменных" +
                if (detail.isEmpty()) "" else " ($detail)",
            when {
                strongSingleFamily -> DecisionTrace.MatchBasis.SINGLE_FAMILY
                strongCombined -> DecisionTrace.MatchBasis.COMBINED
                else -> DecisionTrace.MatchBasis.MAKER_FOOTPRINT
            }, overlap.size, primary.size, specificMatches.size)
    }

    private fun sameProduct(profile: CleanYourTvReferenceDatabase.ProfileReference, device: Device): Boolean {
        val product = profile.primaryProductIdentity ?: return false
        return comparable(product.manufacturer, device.manufacturer) &&
            comparable(product.model, device.model) && comparable(product.device, device.deviceCode)
    }

    // Only used if the regular route found no donor. The target cannot corroborate
    // itself and generic Android, SoC and streaming IDs never establish an OEM.
    private fun primaryEvidence(id: String, profile: CleanYourTvReferenceDatabase.ProfileReference,
                                device: Device): Nearby? {
        if (id !in profile.primaryPackages || id !in profile.rebootCheckedPackages ||
            id in profile.keepPackages || id in profile.conditionalBatchPackages || profile.firmware?.any(Char::isDigit) != true ||
            device.sdk <= 0 || !ExactCatalogueProfilePolicy.androidMatches(profile.android, device.sdk)) return null
        // A sparse list cannot establish the function of a framework/SoC component.
        val normalized = id.lowercase()
        if (normalized == "android" || platformPrefixes.any(normalized::startsWith)) return null
        val primary = profile.primaryPackages
        val product = profile.primaryProductIdentity
        if (product != null && sameProduct(profile, device) &&
            product.model.length >= 5 && product.model.any(Char::isDigit) && product.model.any(Char::isLetter) &&
            product.device.length >= 4 && !comparable(product.model, product.device)) {
            val count = primary.count { it in device.installedPackages }
            return Nearby(900 + count, "совпали производитель, модель и код устройства, проверено после перезагрузки",
                DecisionTrace.MatchBasis.PRODUCT_REBOOT, count, primary.size)
        }
        if (!sameMaker(profile, device)) return null
        val maker = profile.manufacturer?.trim()?.lowercase() ?: return null
        if (maker.length < 3 || maker.any { !it.isLetterOrDigit() } ||
            maker in setOf("unknown", "generic", "android", "google", "smart", "oem")) return null
        val anchors = primary.count { other ->
            other != id && other in device.installedPackages && other in profile.rebootCheckedPackages &&
                other !in profile.keepPackages && other !in profile.conditionalBatchPackages && !isGeneric(other) &&
                (other.startsWith("com.$maker.") || other.startsWith("org.$maker."))
        }
        if (anchors < 2) return null
        val count = primary.count { it in device.installedPackages }
        return Nearby(500 + anchors, "совпали производитель и версия Android, других фирменных совпадений — $anchors",
            DecisionTrace.MatchBasis.OEM_REBOOT, count, primary.size, anchors)
    }

    /** A truncated source fingerprint identifies a build, not a retail model.
     * Even with the exact current prefix, use it only as strict manual evidence. */
    private fun matchesRecordedPrefix(profile: CleanYourTvReferenceDatabase.ProfileReference, device: Device): Boolean {
        val prefix = profile.primaryFingerprintPrefix ?: return false
        if (!ExactCatalogueProfilePolicy.androidMatches(profile.android, device.sdk)) return false
        val parts = prefix.split('/')
        if (parts.size != 5 || parts[2].substringBefore(':') != device.deviceCode ||
            parts[3] != device.buildId || parts[4] != device.incremental ||
            !ExactCatalogueProfilePolicy.androidMatches("Android " + parts[2].substringAfter(':'), device.sdk) ||
            profile.device.isNullOrBlank() || profile.device != device.deviceCode ||
            (!profile.board.isNullOrBlank() && !comparable(profile.board, device.board))) return false
        if (profile.primaryProductIdentity != null && !sameProduct(profile, device)) return false
        return Regex(Regex.escape(prefix) + ":(?:user|userdebug|eng)/(?:release-keys|test-keys|dev-keys)")
            .matches(device.fingerprint)
    }

    private fun recordedPrefixEvidence(id: String, profile: CleanYourTvReferenceDatabase.ProfileReference,
                                       device: Device, scan: Scan?): Nearby? {
        if (id !in profile.primaryPackages || id !in profile.rebootCheckedPackages ||
            id in profile.conditionalBatchPackages || profile.provisional ||
            id !in device.installedPackages || !(scan?.prefix(profile) ?: matchesRecordedPrefix(profile, device)) ||
            id == "android" || platformPrefixes.any { id.lowercase(java.util.Locale.ROOT).startsWith(it) }) return null
        return Nearby(11500, "совпадают записанные данные сборки; модель не подтверждена отдельно",
            DecisionTrace.MatchBasis.PREFIX_REBOOT, profile.primaryPackages.count { it in device.installedPackages },
            profile.primaryPackages.size)
    }

    /** Identical recorded product and device codes bridge retail/ODM aliases.
     * Ambiguous generic product codes and conflicting explicit device facts fail closed. */
    private fun matchesRecordedProduct(profile: CleanYourTvReferenceDatabase.ProfileReference, device: Device): Boolean {
        val product = profile.primaryProductCode ?: return false
        if (product != device.product || product.length < 6 || !product.any(Char::isLetter) ||
            !(product.any(Char::isDigit) || product.any { it == '_' || it == '-' }) ||
            !Regex("[A-Za-z0-9][A-Za-z0-9._-]{5,79}").matches(product) ||
            product.equals(device.deviceCode, true) ||
            product.lowercase(java.util.Locale.ROOT).replace(Regex("[^a-z0-9]"), "") in
                setOf("androidtv", "googletv", "smarttv", "smarttvpro", "generictv", "genericandroid", "unknown", "defaulttv") ||
            profile.device.isNullOrBlank() || profile.device != device.deviceCode ||
            device.deviceCode.length < 4 ||
            (!profile.board.isNullOrBlank() && !comparable(profile.board, device.board)) ||
            !ExactCatalogueProfilePolicy.androidMatches(profile.android, device.sdk)) return false
        if (profile.primaryProductIdentity != null && !sameProduct(profile, device)) return false
        return true
    }

    private fun matchesIdentityScopedKeep(profile: CleanYourTvReferenceDatabase.ProfileReference, device: Device,
                                          scan: Scan? = null): Boolean {
        if (!ExactCatalogueProfilePolicy.androidMatches(profile.android, device.sdk)) return false
        val fw = profile.primaryFirmwareIdentity
        val exact = fw?.fingerprint?.let { fp ->
            fp == device.fingerprint && fw.buildId == device.buildId && fw.incremental == device.incremental &&
                !profile.device.isNullOrBlank() && profile.device == device.deviceCode &&
                (profile.board.isNullOrBlank() || comparable(profile.board, device.board))
        } == true
        // The G07 primary owner documented a mismatched fingerprint and
        // incremental property. Match that literal negative-evidence case
        // only; never relax the product-code positive route (G07 is short).
        if (ReviewedPrimaryKeepReports.matchesG07ReportedIdentity(profile, device)) return true
        // A proven product/device pair can share a newer vendor build; the
        // recorded contraindication is conservative for that same family.
        return exact || (scan?.product(profile) ?: matchesRecordedProduct(profile, device))
    }

    /**
     * A reviewed, explicitly reported Android model can disambiguate a short
     * device code (e.g. G08). Only a literal full firmware and product match,
     * and individually reviewed reboot rows, may use this strict manual route.
     * It never changes ExactCatalogueProfilePolicy or corroborates a dependency.
     */
    private fun recordedModelEvidence(id: String, profile: CleanYourTvReferenceDatabase.ProfileReference,
                                      device: Device): Nearby? {
        val model = profile.reviewedAndroidModel ?: return null
        val fw = profile.primaryFirmwareIdentity ?: return null
        val fingerprint = fw.fingerprint ?: return null
        val parts = fingerprint.split('/')
        if (id !in profile.reviewedModelPackages || id !in profile.primaryPackages ||
            id !in profile.rebootCheckedPackages || id in profile.conditionalBatchPackages ||
            profile.provisional || id !in device.installedPackages || model != device.model ||
            !comparable(profile.manufacturer, device.manufacturer) ||
            fingerprint != device.fingerprint || fw.buildId != device.buildId ||
            fw.incremental != device.incremental || parts.size != 6 ||
            device.product.isBlank() || device.product != profile.primaryProductCode || parts[1] != device.product ||
            device.deviceCode.isBlank() || device.deviceCode != profile.device ||
            parts[2].substringBefore(':') != device.deviceCode || parts[3] != device.buildId ||
            parts[4].substringBefore(':') != device.incremental ||
            !ExactCatalogueProfilePolicy.androidMatches(profile.android, device.sdk) ||
            !ExactCatalogueProfilePolicy.androidMatches("Android " + parts[2].substringAfter(':'), device.sdk) ||
            (!profile.board.isNullOrBlank() && !comparable(profile.board, device.board)) ||
            (profile.primaryProductIdentity != null && !sameProduct(profile, device)) ||
            id == "android" || platformPrefixes.any { id.lowercase(java.util.Locale.ROOT).startsWith(it) }) return null
        return Nearby(11300, "совпадают системная модель, код продукта и полная проверенная сборка",
            DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, profile.primaryPackages.count { it in device.installedPackages },
            profile.primaryPackages.size)
    }

    private fun recordedProductEvidence(id: String, profile: CleanYourTvReferenceDatabase.ProfileReference,
                                        device: Device, scan: Scan?): Nearby? {
        if (id !in profile.primaryPackages || id !in profile.rebootCheckedPackages ||
            id in profile.conditionalBatchPackages || profile.provisional || id !in device.installedPackages ||
            !(scan?.product(profile) ?: matchesRecordedProduct(profile, device)) || id == "android" ||
            platformPrefixes.any { id.lowercase(java.util.Locale.ROOT).startsWith(it) }) return null
        // Product/codename alone can describe multiple regional builds. Require
        // full actual firmware identity or two other reboot-checked OEM anchors.
        val exactBuild = profile.primaryFirmwareIdentity?.let {
            it.buildId == device.buildId && it.incremental == device.incremental &&
                (it.fingerprint == null || it.fingerprint == device.fingerprint)
        } == true
        val anchors = profile.primaryPackages.count { it != id && it in device.installedPackages &&
            it in profile.rebootCheckedPackages && it !in profile.keepPackages &&
            it !in profile.conditionalBatchPackages && !isGeneric(it) }
        if (!exactBuild && anchors < 2) return null
        return Nearby(11250, "совпадают код продукта и устройство, версия Android подтверждена",
            DecisionTrace.MatchBasis.PRODUCT_CODE_REBOOT, profile.primaryPackages.count { it in device.installedPackages },
            profile.primaryPackages.size, anchors)
    }

    /**
     * Per-read-only inventory scan; never stored on a controller or reused by a
     * package mutation. A device mismatch falls back to fresh evaluation.
     * Identity keys avoid repeatedly hashing every package in the source profile.
     */
    internal class Scan(device: Device) {
        private val device = device.copy(installedPackages = device.installedPackages.toSet(), firmware = device.firmware.toList())
        private val projections = java.util.IdentityHashMap<CleanYourTvReferenceDatabase.ProfileReference, CleanYourTvReferenceDatabase.ProfileReference>()
        private val proximity = java.util.IdentityHashMap<CleanYourTvReferenceDatabase.ProfileReference, Nearby?>()
        private val prefixes = java.util.IdentityHashMap<CleanYourTvReferenceDatabase.ProfileReference, Boolean>()
        private val products = java.util.IdentityHashMap<CleanYourTvReferenceDatabase.ProfileReference, Boolean>()
        private val scopedKeeps = java.util.IdentityHashMap<CleanYourTvReferenceDatabase.ProfileReference, Boolean>()
        private val variantMatches = java.util.IdentityHashMap<CleanYourTvReferenceDatabase.ProfileReference, List<CleanYourTvReferenceDatabase.VariantManualReport>>()

        // Null means "not nearby"; remember that result as well as a positive match.
        internal fun project(profile: CleanYourTvReferenceDatabase.ProfileReference) =
            if (profile.primaryProjection == null) profile else projections.getOrPut(profile) { profile.forDevice(device) }
        internal fun nearby(profile: CleanYourTvReferenceDatabase.ProfileReference): Nearby? {
            if (!proximity.containsKey(profile)) proximity[profile] = ManualPackageEvidence.nearby(profile, device)
            return proximity[profile]
        }
        internal fun prefix(profile: CleanYourTvReferenceDatabase.ProfileReference) =
            profile.primaryFingerprintPrefix != null && prefixes.getOrPut(profile) { matchesRecordedPrefix(profile, device) }
        // Product parsing and exact scoped KEEP identification depend on the same
        // immutable device and profile identity, not the package being considered.
        internal fun product(profile: CleanYourTvReferenceDatabase.ProfileReference) =
            profile.primaryProductCode != null && products.getOrPut(profile) { matchesRecordedProduct(profile, device) }
        internal fun scopedKeep(profile: CleanYourTvReferenceDatabase.ProfileReference) =
            scopedKeeps.getOrPut(profile) { matchesIdentityScopedKeep(profile, device, this) }
        internal fun variants(profile: CleanYourTvReferenceDatabase.ProfileReference) =
            if (profile.variantManualReports.isEmpty()) emptyList() else
                variantMatches.getOrPut(profile) { profile.variantManualReports.filter { it.matches(device) } }


        fun assess(packageId: String, profiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
                   currentDevice: Device = device, standalonePreload: Boolean = false): Assessment =
            assessInternal(packageId, profiles, currentDevice, if (currentDevice == device) this else null, standalonePreload)
    }

    fun assess(
        packageId: String,
        rawProfiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
        device: Device, standalonePreload: Boolean = false
    ): Assessment = assessInternal(packageId, rawProfiles, device, null, standalonePreload)

    private fun assessInternal(packageId: String, rawProfiles: List<CleanYourTvReferenceDatabase.ProfileReference>,
                               device: Device, scan: Scan?, standalonePreload: Boolean): Assessment {
        val profiles = rawProfiles.map { if (scan != null) scan.project(it) else it.forDevice(device) }
        val matchedVariants = profiles.flatMap { profile -> (if (scan != null) scan.variants(profile) else profile.variantManualReports.filter { it.matches(device) }).map { profile to it } }
        val variantVeto = matchedVariants.firstOrNull { (_, variant) -> packageId in variant.negative }?.second
        val reports = profiles.mapNotNull { profile ->
            profile.packages.firstOrNull { it.packageName == packageId }?.let { profile to it }
        }
        // HIGH/critical ratings come from curated records. Generated labels and
        // category guesses do not establish either a conflict or a safe purpose.
        val risk = reports.firstOrNull { it.second.observedRisk in setOf("Критический", "Высокий") }?.first
        val relatedKeeps = if (risk != null) emptyList() else profiles.filter { profile -> packageId in profile.keepPackages &&
                // A related KEEP is negative evidence; an unrelated OEM preference
                // does not veto an otherwise compatible owner observation. Unknown
                // identity remains conservative, and explicit high risk always vetoes.
                (if (packageId in profile.identityScopedKeepPackages) (scan?.scopedKeep(profile) ?: matchesIdentityScopedKeep(profile, device))
                else (profile.manufacturer.isNullOrBlank() || sameMaker(profile, device) || sameProduct(profile, device) ||
                    (if (scan != null) scan.prefix(profile) else matchesRecordedPrefix(profile, device)) ||
                    (scan?.product(profile) ?: matchesRecordedProduct(profile, device)) ||
                    (if (scan != null) scan.nearby(profile) else nearby(profile, device)) != null))
            }
        // An unconditional KEEP wins regardless of source order. A usage caveat
        // still vetoes automatic cleanup and cannot supply positive evidence.
        val hardKeep = relatedKeeps.firstOrNull { packageId !in it.keepIfUsedPackages }
        val conflict = risk != null || hardKeep != null || variantVeto != null
        val usage = !conflict && relatedKeeps.isNotEmpty()
        val keep = hardKeep ?: relatedKeeps.firstOrNull() ?: if (conflict) null else profiles.firstOrNull {
            packageId in it.keepPackages && packageId !in it.identityScopedKeepPackages
        }
        val purpose = reviewedPurpose(packageId) ?: reports.firstOrNull {
            it.second.observedRisk == "Низкий" && it.second.description.isNotBlank()
        }?.second?.description
        val positives = reports.map { it.first }.filter { profile ->
            // A separate same-maker, same-Android reboot report is mandatory
            // when the owner explicitly says to keep the feature if used.
            // An independently identified variant on this device cannot inherit the primary list.
            matchedVariants.none { (parent, _) -> parent.id == profile.id } &&
                packageId in device.installedPackages && packageId !in profile.keepPackages &&
                packageId !in profile.conditionalBatchPackages &&
                (!usage || (sameMaker(profile, device) && relatedKeeps.none { it.id == profile.id } &&
                    packageId in profile.primaryPackages &&
                    packageId in profile.rebootCheckedPackages && profile.firmware?.any(Char::isDigit) == true &&
                    ExactCatalogueProfilePolicy.androidMatches(profile.android, device.sdk))) &&
                (packageId in profile.ownerListedPackages || (!profile.firmware.isNullOrBlank() && (packageId in profile.rebootCheckedPackages || packageId in profile.ownerTestedPackages)))
        }
        val featureReports = if (!conflict && !usage && packageId in device.installedPackages)
            OptionalPlatformFeaturePolicy.independentReports(packageId, profiles, device.sdk) else emptyList()
        val variantObservations = if (conflict || usage || packageId !in device.installedPackages) emptyList() else
            matchedVariants.filter { (_, variant) -> packageId in variant.positive }.map { (_, variant) ->
                Observation(variant.model, variant.combinedFirmware, "отдельный список для этой версии Android и прошивки; проверен после перезагрузки",
                    true, true, variant.id, DecisionTrace.MatchBasis.VARIANT_REBOOT,
                    variant.positive.count { it in device.installedPackages }, variant.positive.size)
            }.distinctBy { it.profileId }
        if (featureReports.isEmpty() && variantObservations.isNotEmpty())
            return Assessment(purpose, variantObservations, exactConflict = keep != null, keepProfile = keep?.id)
        val matching = featureReports.map { profile ->
            profile to Nearby(12000, "совпадает версия Android; независимая проверка после перезагрузки",
                DecisionTrace.MatchBasis.PLATFORM_FEATURE_REBOOT, profile.primaryPackages.count { it in device.installedPackages },
                profile.primaryPackages.size)
        }.ifEmpty { positives.mapNotNull { profile -> (if (scan != null) scan.nearby(profile) else nearby(profile, device))?.let { profile to it } } }
            .ifEmpty {
                if (conflict) emptyList() else positives.mapNotNull { profile ->
                    (recordedPrefixEvidence(packageId, profile, device, scan) ?: recordedModelEvidence(packageId, profile, device) ?: recordedProductEvidence(packageId, profile, device, scan) ?: primaryEvidence(packageId, profile, device))?.let { profile to it }
                }
            }
            .ifEmpty {
                // Only a locally identified, non-privileged media/game preload may use
                // independent package evidence instead of a device-level match. Never
                // use this fallback to corroborate a dependency exception or automatic cleanup.
                if (!standalonePreload || conflict || usage || device.sdk < 26 ||
                    packageId !in device.installedPackages || packageId == "android" ||
                    platformPrefixes.any { packageId.startsWith(it, true) } || (packageId.startsWith("com.google.", true) && !StandaloneMediaPreloadPolicy.isReviewedGoogleMedia(packageId))) emptyList()
                else {
                    val sdkProfiles = profiles.filter { ExactCatalogueProfilePolicy.androidMatches(it.android, device.sdk) }
                    if (sdkProfiles.any { packageId in it.keepPackages && packageId !in it.identityScopedKeepPackages }) emptyList()
                    else {
                        val confirmed = (positives.filter { profile ->
                            profile in sdkProfiles && !profile.provisional && packageId in profile.primaryPackages &&
                                profile.manufacturer?.isNotBlank() == true && profile.firmware?.any(Char::isDigit) == true &&
                                profile.primaryPackages.size >= 2
                        } + ReviewedStandaloneMediaReports.reports(packageId, device.sdk)).sortedByDescending { packageId in it.rebootCheckedPackages }
                            .distinctBy { it.primaryFirmwareIdentity?.fingerprint ?: it.firmware!!.trim().lowercase(java.util.Locale.ROOT) }
                            .distinctBy { it.primaryPackages }
                            .distinctBy { it.manufacturer!!.trim().lowercase(java.util.Locale.ROOT) }
                        if (confirmed.size < 3 || confirmed.none { packageId in it.rebootCheckedPackages &&
                                it.primaryFirmwareIdentity?.fingerprint?.isNotBlank() == true }) emptyList()
                        else confirmed.map { profile -> profile to Nearby(300,
                            "независимые отчёты разных производителей с той же версией Android; отдельное приложение",
                            DecisionTrace.MatchBasis.INDEPENDENT_APP, profile.primaryPackages.count { it in device.installedPackages },
                            profile.primaryPackages.size) }
                    }
                }
            }
            .sortedByDescending { it.second.rank }
            .distinctBy { (profile, _) ->
                if (profile.manufacturer.isNullOrBlank() || profile.model.isNullOrBlank() || profile.firmware.isNullOrBlank())
                    listOf(profile.id) else listOf(profile.manufacturer, profile.model, profile.firmware).map { it?.trim()?.lowercase() }
            }
        return Assessment(purpose, matching.map { (profile, match) ->
            Observation(profile.title, profile.firmware?.takeIf { it.any(Char::isDigit) } ?: "прошивка не уточнена",
                match.reason, !profile.firmware.isNullOrBlank() && packageId in profile.rebootCheckedPackages,
                !profile.firmware.isNullOrBlank() && (packageId in profile.rebootCheckedPackages || packageId in profile.ownerTestedPackages),
                profile.id, match.basis, match.overlap, match.total, match.vendorMatches,
                profile.primaryFirmwareIdentity?.fingerprint?.takeIf { it.isNotBlank() }
                    ?: profile.firmware.orEmpty())
        }, conflict, conflict || keep != null, risk?.id, keep?.id ?: variantVeto?.id, usage, variantVeto != null)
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

    // Pinned KD-55XF7596 primary unit: its six-batch report explicitly checked
    // Home/Netflix/HDMI/DVB-T and reboot. The second-unit note is not a negative
    // result for the primary, but is also not a second confirmation. Review just
    // the two ordinary Discover rows; not the two already-off entries, later
    // unit additions, prerequisite-dependent or owner-choice functions.
    fun reviewedSonyPrimaryPackages(id: String, fingerprint: String?): Set<String> =
        if (id == "sony-kd-55xf7596" && fingerprint ==
            "Sony/BRAVIA_ATV3_4K_EU/BRAVIA_ATV3_4K:9/PTT1.190515.001.S54/672201:user/release-keys")
            setOf("com.sony.dtv.discovery", "com.sony.dtv.bivlinfo") else emptySet()

    // The pinned Toshiba 55M550 India report explicitly read back every
    // active package after 2+ months and reboots (2026-12-26). Review only
    // ordinary feedback/partner/print/calendar-sync/store-demo rows. Do not
    // corroborate setupwraith, factory UI, system providers or launcher swaps.
    fun reviewedToshibaPrimaryPackages(id: String, fingerprint: String?): Set<String> =
        if (id == "toshiba-55m550" && fingerprint ==
            "Toshiba/songshan_emT_FFM/songshan:11/RTT2.220118.001/01.03.05.04:user/release-keys")
            setOf("com.google.android.feedback", "com.google.android.partnersetup",
                "com.android.printspooler", "com.google.android.syncadapters.calendar",
                "com.hisense.storemode") else emptySet()

    private val checked = Regex("(^|[;,.]\\s*)reboot-checked([;,.]|$)", RegexOption.IGNORE_CASE)
    private val positiveOwnerRun = Regex("\\b(?:tested the day of the debloat|tested after debloat|tested and working|debloat (?:works|working|was tested)|debloat and (?:the )?launcher work|confirmed working after debloat)\\b", RegexOption.IGNORE_CASE)
    private val adverse = Regex("untested|not tested|re-enabled|bootloop|boot loop|breaks? |failed|unsafe|do not disable", RegexOption.IGNORE_CASE)

    // The pinned upstream examples README defines active debloat lines as an owner's
    // tested list. Missing "reboot-checked" prose is not proof of no evidence.
    // These records stay individual/manual unless stronger exact evidence exists.
    fun acceptsOwnerList(id: String, source: String, type: String, notes: String,
                         primaryRebootObserved: Boolean = false): Boolean {
        // A primary report explicitly applied and checked after reboot can contain
        // a separate unapplied block of comments; this is not a negative observation
        // about the active list. No exact/automatic authority is created by this rule.
        val scopedNotes = if (primaryRebootObserved)
            notes.replace(Regex("\\blisted as comments, not applied\\b", RegexOption.IGNORE_CASE), "listed as comments")
            else notes
        return id.matches(Regex("[a-zA-Z0-9_-]+")) &&
            source == "https://github.com/Gathin23/cleanyourtv/tree/main/examples/$id" &&
            type == "upstream_owner_debloat_record" &&
            !Regex("\\b(?:untested list|not tested on (?:this|the) (?:tv|device)|proposed list|not applied)\\b",
                RegexOption.IGNORE_CASE).containsMatchIn(scopedNotes)
    }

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

