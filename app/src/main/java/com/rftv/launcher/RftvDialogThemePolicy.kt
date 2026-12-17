package com.rftv.launcher

/**
 * Keeps the app-action AlertDialog aligned with the launcher's active manual/automatic theme.
 * This policy is intentionally scoped to showAppActions; Android/system dialogs are untouched.
 */
internal object RftvDialogThemePolicy {
    fun styleFor(dark: Boolean): Int =
        if (dark) R.style.RftvDialogTheme else R.style.RftvDialogThemeLight
}
