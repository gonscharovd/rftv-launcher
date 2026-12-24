package com.rftv.launcher

/** One attempt per Activity; a remembered authorization is only a hint, never proof of access. */
internal class TvManagerReconnectPolicy {
    private var attempted = false

    fun claim(previouslyAuthorized: Boolean, hasIdentity: Boolean,
              connected: Boolean, inFlight: Boolean): Boolean {
        if (attempted || !previouslyAuthorized || !hasIdentity || connected || inFlight) return false
        attempted = true
        return true
    }

    fun markExplicitAttempt() { attempted = true }
}