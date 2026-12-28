package com.rftv.launcher

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TvManagerOwnedRestoreEvidenceTest {
    @Test
    fun activeMacAndVerifiedDisableRequiredAndSuccessfulRollbackRevokesProof() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "owned_restore_test_" + UUID.randomUUID()
        val isolated = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                target.getSharedPreferences(fixture, mode)
        }
        try {
            val store = TvManagerOperationStore(isolated)
            val snapshot = TvManagerOperationStore.Snapshot(
                "test-operation", "com.example.optional", 0, 0, true, false,
                "Local ADB", "fixture-firmware", System.currentTimeMillis(), 100L, "a".repeat(64)
            )
            assertTrue(store.integrityVerified())
            assertTrue(store.saveSnapshotBeforeChange(snapshot))
            assertFalse(store.hasVerifiedDisableEvidence(snapshot))
            assertTrue(store.recordApplied(snapshot, 3, true))
            assertTrue(store.hasVerifiedDisableEvidence(snapshot))
            assertFalse(store.hasVerifiedDisableEvidence(snapshot.copy(deviceFingerprint = "different")))
            assertTrue(store.recordRollback(snapshot, true, "fixture only"))
            assertFalse(store.hasVerifiedDisableEvidence(snapshot))
            assertTrue(store.recordApplied(snapshot, 3, true))
            assertTrue(store.hasVerifiedDisableEvidence(snapshot))
            assertTrue(isolated.getSharedPreferences(fixture, Context.MODE_PRIVATE).edit()
                .putString("operation_journal_hmac", "tampered").commit())
            assertFalse(store.hasVerifiedDisableEvidence(snapshot))
        } finally {
            target.deleteSharedPreferences(fixture)
        }
    }

    @Test
    fun failedEnableAlreadyRestoredCanCloseOnlyWithAuthenticatedVerification() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "enable_reconcile_test_" + UUID.randomUUID()
        val isolated = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                target.getSharedPreferences(fixture, mode)
        }
        try {
            val store = TvManagerOperationStore(isolated)
            val snapshot = TvManagerOperationStore.Snapshot(
                "test-enable", "com.example.optional", 0, 3, false, false,
                "Local ADB", "fixture-firmware", System.currentTimeMillis(), 100L, "a".repeat(64),
                enableRollback = true
            )
            assertTrue(store.saveSnapshotBeforeChange(snapshot))
            assertFalse(store.reconcileRestored(snapshot.copy(operationId = "other")) {
                fail("A different operation must not verify")
                false
            })
            assertFalse(store.reconcileRestored(snapshot) { false })
            assertEquals(snapshot, store.activeSnapshot(snapshot.packageName))
            val prefs = isolated.getSharedPreferences(fixture, Context.MODE_PRIVATE)
            val mac = prefs.getString("active_snapshots_hmac", null)
            assertTrue(prefs.edit().putString("active_snapshots_hmac", "tampered").commit())
            assertFalse(store.reconcileRestored(snapshot) {
                fail("Unauthenticated record must not verify")
                false
            })
            assertTrue(prefs.edit().putString("active_snapshots_hmac", mac).commit())
            assertTrue(store.reconcileRestored(snapshot) { true })
            assertNull(store.activeSnapshot(snapshot.packageName))
            assertEquals(1, store.journal().count { it.operationId == snapshot.operationId &&
                it.action == "ENABLE_ROLLED_BACK" && it.afterState == 3 })
            assertFalse(store.reconcileRestored(snapshot) { true })
            assertEquals(0, store.journal().count { it.operationId == snapshot.operationId && it.action == "ENABLED" })
        } finally {
            target.deleteSharedPreferences(fixture)
        }
    }
}
