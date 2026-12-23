package com.rftv.launcher

import android.widget.Switch

/** Display only the last observed PackageManager state, including while confirming or awaiting read-back. */
internal fun Switch.bindPackageRequest(
    enabledState: Boolean,
    editable: Boolean,
    onRequest: (Switch) -> Unit
) {
    setOnCheckedChangeListener(null)
    isChecked = enabledState
    isEnabled = editable
    if (!editable) return
    setOnCheckedChangeListener { _, proposed ->
        if (proposed == enabledState) return@setOnCheckedChangeListener
        isChecked = enabledState
        if (!isEnabled) return@setOnCheckedChangeListener
        isEnabled = false
        onRequest(this)
    }
}
