package com.rftv.launcher

/** Existing installations and restored preferences are never interrupted by an update. */
internal object FirstRunSetupPolicy {
    const val KEY = "first_run_setup_state"
    const val PENDING = "pending"
    const val DONE = "done"
    const val TITLE = "Добро пожаловать в RFTV"

    fun shouldShow(state: String?, hasExistingPreferences: Boolean, firstInstall: Long, lastUpdate: Long): Boolean =
        when (state) {
            PENDING -> true
            null -> !hasExistingPreferences && firstInstall > 0L && firstInstall == lastUpdate
            else -> false
        }
}
