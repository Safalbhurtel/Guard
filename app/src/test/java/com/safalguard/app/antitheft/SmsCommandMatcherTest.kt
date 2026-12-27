package com.safalguard.app.antitheft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsCommandMatcherTest {

    @Test
    fun `matches trusted sender across international and local formats`() {
        val trusted = listOf("+977 980-123-4567", "5550192834")

        assertTrue(SmsCommandMatcher.isTrustedSender("9801234567", trusted))
        assertTrue(SmsCommandMatcher.isTrustedSender("+9779801234567", trusted))
        assertTrue(SmsCommandMatcher.isTrustedSender("+15550192834", trusted))
        assertFalse(SmsCommandMatcher.isTrustedSender("+9779800000000", trusted))
        assertFalse(SmsCommandMatcher.isTrustedSender("123", trusted))
    }

    @Test
    fun `matches location and siren keywords case-insensitively without false positives`() {
        assertEquals(
            SmsCommand.LOCATION,
            SmsCommandMatcher.matchCommand("loc", "LOC", "RING")
        )
        assertEquals(
            SmsCommand.LOCATION,
            SmsCommandMatcher.matchCommand("LOC!", "LOC", "RING")
        )
        assertEquals(
            SmsCommand.SIREN,
            SmsCommandMatcher.matchCommand("  ring  ", "LOC", "RING")
        )
        assertEquals(
            SmsCommand.LOCATION,
            SmsCommandMatcher.matchCommand("LoCk", "lock", "RING")
        )
        assertEquals(
            SmsCommand.SIREN,
            SmsCommandMatcher.matchCommand("rInG", "LOC", "RiNg")
        )
        assertEquals(
            SmsCommand.NONE,
            SmsCommandMatcher.matchCommand("Location please", "LOC", "RING")
        )
        assertEquals(
            SmsCommand.NONE,
            SmsCommandMatcher.matchCommand("Bring my ring", "LOC", "RING")
        )
    }

    @Test
    fun `formats offline maps SMS with last known tag and battery`() {
        val fresh = OfflineLocationFix(
            latitude = 27.717245,
            longitude = 85.323960,
            accuracyMeters = 12.4f,
            isLastKnown = false,
            provider = "gps"
        )
        val freshSms = SmsResponder.formatLocationSms(fresh, batteryPercent = 82)
        assertTrue(freshSms.contains("https://maps.google.com/?q=27.717245,85.323960"))
        assertTrue(freshSms.contains("Acc: 12m | Bat: 82%"))
        assertFalse(freshSms.contains("last known"))

        val fallback = fresh.copy(isLastKnown = true)
        val fallbackSms = SmsResponder.formatLocationSms(fallback, batteryPercent = 14)
        assertTrue(fallbackSms.contains("(last known)"))
        assertTrue(fallbackSms.contains("Bat: 14%"))
    }
}
