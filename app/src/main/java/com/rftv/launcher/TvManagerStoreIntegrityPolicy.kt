package com.rftv.launcher

/** Package mutations require both the ownership snapshot and audit journal to be readable. */
internal object TvManagerStoreIntegrityPolicy {
    fun canMutate(snapshotsValid: () -> Boolean, journalValid: () -> Boolean): Boolean =
        snapshotsValid() && journalValid()
}
