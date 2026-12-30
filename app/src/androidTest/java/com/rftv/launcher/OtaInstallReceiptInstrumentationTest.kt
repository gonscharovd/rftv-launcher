package com.rftv.launcher

import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OtaInstallReceiptInstrumentationTest {
    @Test
    fun isolatedReceiptPersistsAndRejectsStaleInstallerCallbacks() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "ota-receipt-test-" + UUID.randomUUID()
        val store = OtaInstallReceiptStore(context, name)
        val receiver = OtaInstallReceiver()
        val id = Int.MAX_VALUE - 42
        try {
            // No PackageInstaller session is created; a synthetic ID is used only
            // in the isolated receipt and in direct receiver-handler fixtures.
            val receipt = store.begin(id, "v99.0.0")
            fun persisted() = OtaInstallReceiptStore(context, name).read()
            fun deliver(action: String?, session: Int, status: Int?) {
                val callback = Intent().setAction(action)
                    .putExtra(PackageInstaller.EXTRA_SESSION_ID, session)
                if (status != null) callback.putExtra(PackageInstaller.EXTRA_STATUS, status)
                instrumentation.runOnMainSync { receiver.handle(context, callback, store) }
            }
            assertEquals(receipt, persisted())
            deliver("stale", id, PackageInstaller.STATUS_PENDING_USER_ACTION)
            deliver(receipt.callbackAction, id - 1, PackageInstaller.STATUS_FAILURE)
            deliver(receipt.callbackAction, id, null)
            assertEquals(receipt, persisted())
            // No confirmation Intent supplied: exercise error handling without
            // opening any external activity or touching installer permissions.
            deliver(receipt.callbackAction, id, PackageInstaller.STATUS_PENDING_USER_ACTION)
            assertEquals(OtaInstallState.CONFIRMATION_UNAVAILABLE, persisted()!!.state)
            deliver(receipt.callbackAction, id, PackageInstaller.STATUS_FAILURE_ABORTED)
            assertEquals(OtaInstallState.ABORTED, persisted()!!.state)
            deliver(receipt.callbackAction, id, PackageInstaller.STATUS_SUCCESS)
            assertEquals(OtaInstallState.ABORTED, persisted()!!.state)
            val retry = persisted()!!.presentation("0.9.78", OtaSessionPresence.ABSENT)
            assertTrue(retry.canRetry)
            val next = store.begin(id - 1, "v99.0.1")
            assertNotEquals(receipt.callbackAction, next.callbackAction)
            deliver(receipt.callbackAction, id, PackageInstaller.STATUS_SUCCESS)
            assertEquals(next, persisted())
            deliver(next.callbackAction, next.sessionId, PackageInstaller.STATUS_FAILURE_TIMEOUT)
            assertEquals(OtaInstallState.FAILED, persisted()!!.state)
        } finally {
            // Delete only this test's newly created, randomly named preference.
            context.deleteSharedPreferences(name)
        }
    }
}
