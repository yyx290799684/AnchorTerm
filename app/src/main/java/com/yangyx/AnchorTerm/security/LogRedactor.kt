package com.yangyx.AnchorTerm.security

import java.util.regex.Pattern

/**
 * Redacts credentials, tokens, passphrases, and private key material before writing session logs
 * or exporting diagnostic reports (FR-037, FR-054, NFR-003).
 */
object LogRedactor {

    private val SENSITIVE_LINE_PATTERNS = listOf(
        Pattern.compile("(?i)(password|passwd|pwd|passphrase|secret|api[_-]?key|token|pin)\\s*[:=]\\s*\\S+"),
        Pattern.compile("(?i)bearer\\s+[a-zA-Z0-9\\-._~+/]+=*"),
        Pattern.compile("-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z0-9 ]*PRIVATE KEY-----"),
        Pattern.compile("(?i)(authorization:\\s*basic\\s+)\\S+")
    )

    private val PROMPT_PASSWORD_HINT = Pattern.compile("(?i)(password\\s*:|enter passphrase|verification code|otp\\s*:|\\[sudo\\] password)")

    fun isPasswordPrompt(line: String): Boolean = PROMPT_PASSWORD_HINT.matcher(line).find()

    fun redact(input: String, extraSecrets: Collection<String> = emptyList()): String {
        var result = input
        for (pattern in SENSITIVE_LINE_PATTERNS) {
            result = pattern.matcher(result).replaceAll { match ->
                val raw = match.group()
                when {
                    raw.contains("PRIVATE KEY", ignoreCase = true) -> "[REDACTED PRIVATE KEY]"
                    raw.contains("bearer", ignoreCase = true) -> "Bearer [REDACTED]"
                    raw.contains("=") -> raw.substringBefore("=") + "=[REDACTED]"
                    raw.contains(":") -> raw.substringBefore(":") + ": [REDACTED]"
                    else -> "[REDACTED]"
                }
            }
        }
        if (extraSecrets.isNotEmpty() && result.isNotEmpty()) {
            val filtered = extraSecrets
                .asSequence()
                .filter { it.length >= 2 }
                .distinct()
                .sortedByDescending { it.length }
            for (secret in filtered) {
                if (result.contains(secret)) {
                    result = result.replace(secret, "[REDACTED]")
                }
            }
        }
        return result
    }

    fun redactTerminalLine(
        previousLine: String,
        currentLine: String,
        extraSecrets: Collection<String> = emptyList()
    ): String {
        if (isPasswordPrompt(previousLine) && currentLine.isNotBlank()) {
            return "[REDACTED INPUT]"
        }
        return redact(currentLine, extraSecrets)
    }
}
