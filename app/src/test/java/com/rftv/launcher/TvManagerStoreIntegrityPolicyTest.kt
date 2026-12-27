package com.rftv.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvManagerStoreIntegrityPolicyTest {
    @Test
    fun allPackageMutationsAndRestoresRequireReadableSnapshotsAndJournal() {
        assertTrue(TvManagerStoreIntegrityPolicy.canMutate({ true }, { true }))
        assertFalse(TvManagerStoreIntegrityPolicy.canMutate({ false }, { true }))
        assertFalse(TvManagerStoreIntegrityPolicy.canMutate({ true }, { false }))
        assertFalse(TvManagerStoreIntegrityPolicy.canMutate({ false }, { false }))
        assertFalse(TvManagerStoreIntegrityPolicy.canMutate({ false }, { error("Do not read a second MAC after first failure") }))
    }
}
