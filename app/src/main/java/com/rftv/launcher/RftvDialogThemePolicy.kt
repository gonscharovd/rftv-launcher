package com.rftv.launcher

import android.app.AlertDialog
import android.content.Context
import android.view.ContextThemeWrapper

/**
 * Keeps RFTV-owned AlertDialogs aligned with the active manual/automatic theme.
 * The light variant uses an explicit theme so Android cannot select a dark overlay.
 * External Android/system dialogs remain untouched.
 */
internal object RftvDialogThemePolicy {
    fun styleFor(dark: Boolean): Int =
        if (dark) R.style.RftvDialogTheme else R.style.RftvDialogThemeLight

    fun builder(context: Context, dark: Boolean): AlertDialog.Builder =
        if (dark) {
            // Retain the established dark launcher's original native dialog path.
            AlertDialog.Builder(ContextThemeWrapper(context, styleFor(true)))
        } else {
            AlertDialog.Builder(context, styleFor(false))
        }
}
