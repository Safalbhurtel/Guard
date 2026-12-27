package com.safalguard.app.security

import android.os.SystemClock
import java.util.concurrent.atomic.AtomicLong

/**
 * Tracks temporary verified authorization windows granted after the user
 * authenticates with their phone's existing screen lock (PIN/Pattern/Password/Biometric).
 *
 * Revoked immediately on screen-off so locking the phone always re-arms protection.
 */
class ProtectionSessionManager(
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val authorizedUntilElapsedMs = AtomicLong(0L)
    private val authInProgressUntilElapsedMs = AtomicLong(0L)

    fun grantTemporaryAccess(durationSeconds: Int) {
        val durationMs = durationSeconds.coerceAtLeast(1) * 1000L
        authInProgressUntilElapsedMs.set(0L)
        authorizedUntilElapsedMs.set(clockMs() + durationMs)
    }

    fun beginAuthFlow(timeoutSeconds: Int = 30) {
        val durationMs = timeoutSeconds.coerceAtLeast(1) * 1000L
        authInProgressUntilElapsedMs.set(clockMs() + durationMs)
    }

    fun endAuthFlow() {
        authInProgressUntilElapsedMs.set(0L)
    }

    fun isAuthFlowActive(): Boolean {
        val until = authInProgressUntilElapsedMs.get()
        if (until <= 0L) return false
        val now = clockMs()
        if (now < until) return true
        authInProgressUntilElapsedMs.compareAndSet(until, 0L)
        return false
    }

    fun revokeImmediately() {
        authInProgressUntilElapsedMs.set(0L)
        authorizedUntilElapsedMs.set(0L)
    }

    fun isTemporarilyAuthorized(): Boolean {
        val until = authorizedUntilElapsedMs.get()
        if (until <= 0L) return false
        val now = clockMs()
        if (now < until) return true
        authorizedUntilElapsedMs.compareAndSet(until, 0L)
        return false
    }

    fun remainingSeconds(): Int {
        val until = authorizedUntilElapsedMs.get()
        if (until <= 0L) return 0
        val diff = until - clockMs()
        return if (diff > 0L) ((diff + 999L) / 1000L).toInt() else 0
    }
}
