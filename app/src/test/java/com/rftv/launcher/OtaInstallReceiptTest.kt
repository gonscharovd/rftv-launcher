package com.rftv.launcher

import org.junit.Assert.*
import org.junit.Test

class OtaInstallReceiptTest {
    private val submitted = OtaInstallReceipt(42, "unique", "v0.9.80", OtaInstallState.SUBMITTED)

    @Test fun staleOrReplayedCallbacksAreIgnored() {
        assertNull(submitted.transition(41, submitted.callbackAction, OtaInstallState.CONFIRMATION))
        assertNull(submitted.transition(42, "old", OtaInstallState.FAILED))
        assertNull(submitted.transition(42, null, OtaInstallState.FAILED))
        assertNull(submitted.transition(42, submitted.callbackAction, OtaInstallState.SUBMITTED))
        val pending = submitted.transition(42, submitted.callbackAction, OtaInstallState.CONFIRMATION)!!
        assertNull(pending.transition(42, pending.callbackAction, OtaInstallState.CONFIRMATION))
        val aborted = pending.transition(42, pending.callbackAction, OtaInstallState.ABORTED)!!
        assertNull(aborted.transition(42, pending.callbackAction, OtaInstallState.SUCCEEDED))
        assertNull(aborted.transition(42, pending.callbackAction, OtaInstallState.CONFIRMATION))
    }

    @Test fun missingConfirmationAndUnknownSessionDoNotAllowDuplicateInstall() {
        val pending = submitted.transition(42, submitted.callbackAction, OtaInstallState.CONFIRMATION)!!
        val unavailable = pending.transition(42, pending.callbackAction, OtaInstallState.CONFIRMATION_UNAVAILABLE)!!
        for (presence in listOf(OtaSessionPresence.PRESENT, OtaSessionPresence.UNKNOWN)) {
            val result = unavailable.presentation("0.9.78", presence)
            assertTrue(result.blocksRetry)
            assertFalse(result.canRetry)
            assertTrue(result.message.contains("Не удалось открыть"))
        }
        val retry = unavailable.presentation("0.9.78", OtaSessionPresence.ABSENT)
        assertFalse(retry.blocksRetry)
        assertTrue(retry.canRetry)
    }

    @Test fun receiptDoesNotClaimSuccessWithoutInstalledVersion() {
        val successful = submitted.transition(42, submitted.callbackAction, OtaInstallState.SUCCEEDED)!!
        assertTrue(successful.presentation("0.9.78", OtaSessionPresence.ABSENT).message.contains("не подтверждён"))
        val confirmed = successful.presentation("0.9.80", OtaSessionPresence.ABSENT)
        assertEquals("Установлена версия 0.9.80", confirmed.message)
        assertFalse(confirmed.canRetry)
        assertTrue(successful.presentation("0.9.80", OtaSessionPresence.PRESENT).blocksRetry)
        assertTrue(submitted.presentation("0.9.78", OtaSessionPresence.ABSENT).canRetry)
    }

    @Test fun failureAndAbortRemainDistinctUntilVersionConfirmed() {
        val failed = submitted.transition(42, submitted.callbackAction, OtaInstallState.FAILED)!!
        val aborted = submitted.transition(42, submitted.callbackAction, OtaInstallState.ABORTED)!!
        assertTrue(failed.presentation("0.9.78", OtaSessionPresence.ABSENT).message.contains("не завершил"))
        assertTrue(aborted.presentation("0.9.78", OtaSessionPresence.ABSENT).message.contains("прервана"))
        assertEquals("Установлена версия 0.9.81", failed.presentation("0.9.81", OtaSessionPresence.ABSENT).message)
    }
}
