package com.safalguard.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionSessionManagerTest {

    @Test
    fun `temporary access expires after grace period and revokes immediately`() {
        var nowMs = 1_000L
        val manager = ProtectionSessionManager(clockMs = { nowMs })

        assertFalse(manager.isTemporarilyAuthorized())
        assertEquals(0, manager.remainingSeconds())

        manager.grantTemporaryAccess(15)
        assertTrue(manager.isTemporarilyAuthorized())
        assertEquals(15, manager.remainingSeconds())

        nowMs += 10_000L
        assertTrue(manager.isTemporarilyAuthorized())
        assertEquals(5, manager.remainingSeconds())

        nowMs += 5_000L
        assertFalse(manager.isTemporarilyAuthorized())
        assertEquals(0, manager.remainingSeconds())

        manager.grantTemporaryAccess(15)
        assertTrue(manager.isTemporarilyAuthorized())
        manager.revokeImmediately()
        assertFalse(manager.isTemporarilyAuthorized())

        manager.beginAuthFlow(8)
        assertTrue(manager.isAuthFlowActive())
        manager.endAuthFlow()
        assertFalse(manager.isAuthFlowActive())
    }
}
