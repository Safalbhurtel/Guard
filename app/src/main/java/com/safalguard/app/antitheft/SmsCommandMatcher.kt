package com.safalguard.app.antitheft

enum class SmsCommand {
    NONE,
    LOCATION,
    SIREN
}

/**
 * Pure Kotlin matching for trusted phone numbers and secret SMS trigger keywords.
 * Ignores non-matching SMS immediately without triggering location, audio, or wakeups.
 */
object SmsCommandMatcher {

    fun isTrustedSender(sender: String?, trustedNumbers: List<String>): Boolean {
        val senderDigits = digitsOnly(sender)
        if (senderDigits.length < 6 || trustedNumbers.isEmpty()) return false

        for (trusted in trustedNumbers) {
            val trustedDigits = digitsOnly(trusted)
            if (trustedDigits.length < 6) continue

            if (senderDigits == trustedDigits) return true

            // Handle international prefix differences (e.g. +9779800000000 vs 9800000000)
            val compareLen = minOf(senderDigits.length, trustedDigits.length, 10)
            if (compareLen >= 7 &&
                senderDigits.takeLast(compareLen) == trustedDigits.takeLast(compareLen)
            ) {
                return true
            }
        }
        return false
    }

    fun matchCommand(
        body: String?,
        locationKeyword: String,
        sirenKeyword: String
    ): SmsCommand {
        val text = body?.trim().orEmpty()
        if (text.isEmpty() || text.length > 160) return SmsCommand.NONE

        val loc = locationKeyword.trim()
        val siren = sirenKeyword.trim()

        if (loc.isNotEmpty() && matchesKeywordToken(text, loc)) {
            return SmsCommand.LOCATION
        }
        if (siren.isNotEmpty() && matchesKeywordToken(text, siren)) {
            return SmsCommand.SIREN
        }
        return SmsCommand.NONE
    }

    private fun matchesKeywordToken(message: String, keyword: String): Boolean {
        if (message.equals(keyword, ignoreCase = true)) return true
        if (message.length <= keyword.length) return false
        if (!message.startsWith(keyword, ignoreCase = true)) return false
        val nextChar = message[keyword.length]
        return nextChar.isWhitespace() || nextChar in charArrayOf('!', '.', ':', ',')
    }

    internal fun digitsOnly(input: String?): String {
        if (input.isNullOrBlank()) return ""
        return buildString(input.length) {
            for (ch in input) {
                if (ch.isDigit()) append(ch)
            }
        }
    }
}
