package com.rftv.launcher

/** User-confirmed HOME preference transaction; never changes package state.
 * Exact readback, not shell stdout, establishes success. A pending journal
 * is preserved when a disconnect or third-party HOME change makes it ambiguous.
 */
internal object HomeAssignmentPolicy {
    enum class Outcome { APPLIED, RESTORED, ALREADY_SELECTED, UNCHANGED, UNVERIFIED, EXTERNAL_CHANGE, NO_RECORD, BLOCKED }
    interface Backend {
        fun current(): String?
        fun eligible(component: String): Boolean
        fun previous(): String?
        fun savePrevious(component: String): Boolean
        fun clearPrevious(): Boolean
        fun set(expected: String, target: String): Boolean
    }

    fun assign(backend: Backend, expected: String, own: String): Outcome {
        val before = backend.current() ?: return Outcome.UNVERIFIED
        if (before != expected) return Outcome.EXTERNAL_CHANGE
        if (before == own) return Outcome.ALREADY_SELECTED
        if (backend.previous() != null || !backend.eligible(before) || !backend.eligible(own))
            return Outcome.BLOCKED
        if (!backend.savePrevious(before)) return Outcome.BLOCKED
        backend.set(before, own)
        return when (backend.current()) {
            own -> if (backend.eligible(before) && backend.eligible(own)) Outcome.APPLIED else Outcome.UNVERIFIED
            before -> if (backend.eligible(before) && backend.eligible(own) && backend.clearPrevious()) Outcome.UNCHANGED else Outcome.UNVERIFIED
            null -> Outcome.UNVERIFIED
            else -> Outcome.EXTERNAL_CHANGE
        }
    }

    fun restore(backend: Backend, expectedPrevious: String, own: String): Outcome {
        val previous = backend.previous() ?: return Outcome.NO_RECORD
        if (previous != expectedPrevious) return Outcome.EXTERNAL_CHANGE
        val before = backend.current() ?: return Outcome.UNVERIFIED
        if (before == previous) return if (backend.eligible(previous) && backend.clearPrevious()) Outcome.RESTORED else Outcome.UNVERIFIED
        if (before != own) return Outcome.EXTERNAL_CHANGE
        if (!backend.eligible(previous) || !backend.eligible(own)) return Outcome.BLOCKED
        backend.set(own, previous)
        return when (backend.current()) {
            previous -> if (backend.eligible(previous) && backend.eligible(own) && backend.clearPrevious()) Outcome.RESTORED else Outcome.UNVERIFIED
            own -> Outcome.UNCHANGED
            null -> Outcome.UNVERIFIED
            else -> Outcome.EXTERNAL_CHANGE
        }
    }
    /** Consent to leave RFTV can restore an exact stock component without a
     * historical ADB assignment (e.g. RFTV selected using the Android chooser).
     * Caller must establish that target is a real enabled system HOME.
     */
    fun returnWithoutRecord(backend: Backend, expectedStock: String, own: String): Outcome {
        if (backend.previous() != null || expectedStock == own ||
            !backend.eligible(expectedStock) || !backend.eligible(own)) return Outcome.BLOCKED
        val before = backend.current() ?: return Outcome.UNVERIFIED
        if (before == expectedStock) return Outcome.RESTORED
        if (before != own) return Outcome.EXTERNAL_CHANGE
        backend.set(own, expectedStock)
        return when (backend.current()) {
            expectedStock -> if (backend.eligible(expectedStock) && backend.eligible(own)) Outcome.RESTORED else Outcome.UNVERIFIED
            own -> Outcome.UNCHANGED
            null -> Outcome.UNVERIFIED
            else -> Outcome.EXTERNAL_CHANGE
        }
    }

}
