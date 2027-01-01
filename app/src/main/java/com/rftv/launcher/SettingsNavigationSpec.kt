package com.rftv.launcher

/** Shared settings navigation model; prevents section/icon index drift. */
internal object SettingsNavigationSpec {
    enum class Section(val title: String, val icon: String) {
        APPEARANCE("Внешний вид", "theme"),
        SCREENSAVER_WEATHER("Заставка и погода", "clock"),
        APPLICATIONS("Приложения и ярлыки", "apps"),
        TV_MANAGER("ТВ-менеджер", "tv"),
        ABOUT("Лаунчер и обновления", "info")
    }

    val sections = Section.entries.toList()
    val SECTION_ICONS = sections.map { it.icon }

    const val RETURN_APP_CATALOG = "settings:return:app-catalog"
    const val RETURN_HIDDEN_APPS = "settings:return:hidden-apps"
    const val RETURN_TV_DEVICE_INFO = "settings:return:tv-device-info"
    const val RETURN_TV_MANAGER_SETTINGS = "settings:return:tv-manager-settings"
    const val RETURN_TV_RECOVERY = "settings:return:tv-recovery"
    const val RETURN_TV_CLEANUP = "settings:return:tv-cleanup"
    const val RETURN_TV_DISABLED = "settings:return:tv-disabled"
    const val RETURN_TV_HELP = "settings:return:tv-help"
    const val RETURN_LAUNCHER_HELP = "settings:return:launcher-help"

    // StarOS resolves standard default-apps actions to this no-op activity.
    // Unknown/unresolved activities are still tried through Android's normal API.
    fun isEmptySettingsStub(className: String?): Boolean = className?.substringAfterLast('.') == "EmptyStubActivity"

    const val homeChoiceWithoutDefault =
        "Нажми «Домой» на пульте и выбери RFTV, если ТВ предлагает выбор."

    fun homeChoiceFallbackMessage(hasCurrentHome: Boolean, currentLabel: String?): String =
        if (hasCurrentHome) {
            val label = currentLabel?.takeIf { it.isNotBlank() } ?: "выбранный лаунчер"
            "Телевизор не открыл системный экран выбора. Сейчас выбран: $label.\n\n" +
                "В карточке лаунчера найди «Открывать по умолчанию» → «Сбросить настройки по умолчанию», если этот пункт есть. " +
                "Затем нажми «Домой» на пульте и выбери нужный лаунчер и «Всегда».\n\n" +
                "Или открой настройки ТВ → Приложения → Приложения по умолчанию."
        } else {
            "Телевизор не открыл системный экран выбора.\n\n" +
                "Нажми «Домой» на пульте. Если появится выбор, выбери RFTV и «Всегда». " +
                "Это может понадобиться после обновления.\n\n" +
                "Если выбора нет, открой настройки ТВ → Приложения → Приложения по умолчанию."
        }

    fun iconFor(sectionIndex: Int): String = SECTION_ICONS.getOrElse(sectionIndex) { "info" }
}
