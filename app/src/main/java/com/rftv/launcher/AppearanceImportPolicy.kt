package com.rftv.launcher

/** Pure preview projection. The caller must pass a verified, current launchable app inventory. */
internal object AppearanceImportPolicy {
    data class Plan(
        val value: AppearanceBackupCodec.Appearance,
        val dock: List<String>,
        val inputSupported: Boolean,
        val inputEnabled: Boolean,
        val inputPosition: Int
    )

    fun plan(value: AppearanceBackupCodec.Appearance, available: Set<String>, inputSupported: Boolean,
             currentInputEnabled: Boolean, currentInputPosition: Int): Plan {
        val dock = value.dockPackages.filter { it in available }
        val position = if (!inputSupported) currentInputPosition
            else if (value.inputShortcutPosition == Int.MAX_VALUE) Int.MAX_VALUE
            else value.dockPackages.take(value.inputShortcutPosition).count { it in available }
        return Plan(value, dock, inputSupported,
            if (inputSupported) value.inputShortcutEnabled else currentInputEnabled, position)
    }
}
