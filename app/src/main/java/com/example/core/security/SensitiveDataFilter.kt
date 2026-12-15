package com.example.core.security

/**
 * Filters out sensitive credentials, OTPs, PINs, and secrets so they are never persisted
 * in conversation memory, automation audit logs, or crash/debug output.
 */
object SensitiveDataFilter {
    private val otpPattern = Regex(
        """\b(?:otp|verification\s*code|passcode|pin|cvv|secret|password|bearer)\b[:\s=-]*[A-Za-z0-9._-]{3,}""",
        RegexOption.IGNORE_CASE,
    )
    private val bearerPattern = Regex(
        """(Bearer\s+)[A-Za-z0-9._\-+/=]{6,}""",
        RegexOption.IGNORE_CASE,
    )
    private val sixDigitOtpContextPattern = Regex(
        """\b(?:\d{4,8})\b(?=.*\b(?:otp|code|pin|password|verify|login)\b)|\b(?:otp|code|pin|password|verify|login)\b.*\b(?:\d{4,8})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val apiKeyPattern = Regex("""\b(?:sk|bm|nvapi|ghp)_[A-Za-z0-9_-]{8,}\b|\bAIza[0-9A-Za-z_-]{20,}\b""")

    fun containsSensitiveCredential(text: String): Boolean {
        if (text.isBlank()) return false
        return otpPattern.containsMatchIn(text) ||
            sixDigitOtpContextPattern.containsMatchIn(text) ||
            apiKeyPattern.containsMatchIn(text) ||
            bearerPattern.containsMatchIn(text)
    }

    fun redact(text: String): String {
        if (text.isBlank()) return text
        var sanitized = text
        sanitized = bearerPattern.replace(sanitized) { "${it.groupValues[1]}[REDACTED]" }
        sanitized = apiKeyPattern.replace(sanitized, "[REDACTED_KEY]")
        sanitized = otpPattern.replace(sanitized, "[REDACTED_CREDENTIAL]")
        return sanitized
    }
}
