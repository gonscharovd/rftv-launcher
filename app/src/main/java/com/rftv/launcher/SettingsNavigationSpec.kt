package com.rftv.launcher

/** Shared settings navigation model; prevents section/icon index drift. */
internal object SettingsNavigationSpec {
    val SECTION_ICONS = listOf("theme", "apps", "tv", "info", "settings")

    const val RETURN_APP_CATALOG = "settings:return:app-catalog"
    const val RETURN_HIDDEN_APPS = "settings:return:hidden-apps"
    const val RETURN_TV_DEVICE_INFO = "settings:return:tv-device-info"
    const val RETURN_TV_MANAGER_SETTINGS = "settings:return:tv-manager-settings"
    const val RETURN_TV_CLEANUP = "settings:return:tv-cleanup"
    const val RETURN_TV_DISABLED = "settings:return:tv-disabled"

    // StarOS resolves standard default-apps actions to this no-op activity.
    // Unknown/unresolved activities are still tried through Android's normal API.
    fun isEmptySettingsStub(className: String?): Boolean = className?.substringAfterLast('.') == "EmptyStubActivity"

    fun iconFor(sectionIndex: Int): String = SECTION_ICONS.getOrElse(sectionIndex) { "info" }
}
