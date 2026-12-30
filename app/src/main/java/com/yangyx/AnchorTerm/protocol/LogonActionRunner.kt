package com.yangyx.AnchorTerm.protocol

import com.yangyx.AnchorTerm.model.LogonActionRule
import com.yangyx.AnchorTerm.model.MacroEngine

data class MacroSnapshot(
    val values: Map<String, String> = emptyMap(),
    val secretNames: Set<String> = emptySet()
)

data class LogonActionTrigger(
    val rule: LogonActionRule,
    val resolvedText: String,
    val appendEnter: Boolean,
    val hideInLog: Boolean,
    val missingMacros: List<String>,
    val resolvedSecrets: List<String>
) {
    fun payloadBytes(): ByteArray {
        val raw = if (appendEnter) "$resolvedText\r" else resolvedText
        return raw.toByteArray(Charsets.UTF_8)
    }
}

/**
 * Pure-Kotlin sequential Expect/Send runner inspired by SecureCRT Logon Actions.
 * Strips ANSI escape sequences before matching against a rolling buffer.
 */
class LogonActionRunner(
    rules: List<LogonActionRule>,
    private val macroValues: Map<String, String> = emptyMap(),
    private val secretMacroNames: Set<String> = emptySet()
) {
    private val activeRules: List<LogonActionRule> =
        rules.filter { it.enabled && it.expect.isNotEmpty() }

    private val normalizedValues: Map<String, String> =
        macroValues.entries.associate { it.key.uppercase() to it.value }

    private val normalizedSecretNames: Set<String> =
        secretMacroNames.map { it.uppercase() }.toSet()

    private val compiledRegexes: Map<String, Regex?> =
        activeRules.associate { rule ->
            rule.id to if (rule.isRegex) runCatching { Regex(rule.expect) }.getOrNull() else null
        }

    private var currentIndex: Int = 0
    private val buffer = StringBuilder()

    val isDone: Boolean
        get() = currentIndex >= activeRules.size

    fun currentRule(): LogonActionRule? = activeRules.getOrNull(currentIndex)

    fun onOutput(chunk: String): List<LogonActionTrigger> {
        if (isDone || chunk.isEmpty()) return emptyList()
        val cleaned = stripAnsi(chunk)
        if (cleaned.isEmpty()) return emptyList()
        buffer.append(cleaned)
        if (buffer.length > MAX_BUFFER_CHARS) {
            buffer.delete(0, buffer.length - MAX_BUFFER_CHARS)
        }

        val triggered = mutableListOf<LogonActionTrigger>()
        while (!isDone) {
            val rule = activeRules[currentIndex]
            val matchEnd = findMatchEnd(rule, buffer.toString()) ?: break
            val resolution = MacroEngine.resolve(rule.send, normalizedValues)
            val usedSecrets = resolution.usedNames
                .filter { it in normalizedSecretNames }
                .mapNotNull { normalizedValues[it] }
                .filter { it.length >= 2 }
            val hide = rule.hideInLog || resolution.usedNames.any { it in normalizedSecretNames }
            val resolvedSecrets = buildList {
                addAll(usedSecrets)
                if (rule.hideInLog && resolution.text.length >= 2) {
                    add(resolution.text)
                }
            }.distinct()

            triggered.add(
                LogonActionTrigger(
                    rule = rule,
                    resolvedText = resolution.text,
                    appendEnter = rule.appendEnter,
                    hideInLog = hide,
                    missingMacros = resolution.missingNames,
                    resolvedSecrets = resolvedSecrets
                )
            )
            // Advance past matched text and move to the next sequential rule.
            buffer.delete(0, matchEnd.coerceAtMost(buffer.length))
            currentIndex++
        }
        return triggered
    }

    private fun findMatchEnd(rule: LogonActionRule, text: String): Int? {
        return if (rule.isRegex) {
            val regex = compiledRegexes[rule.id] ?: return null
            regex.find(text)?.let { it.range.last + 1 }
        } else {
            val idx = text.indexOf(rule.expect)
            if (idx >= 0) idx + rule.expect.length else null
        }
    }

    companion object {
        private const val MAX_BUFFER_CHARS = 4096
        private val ANSI_CSI_REGEX = Regex("""\u001B\[[0-?]*[ -/]*[@-~]""")
        private val ANSI_OSC_REGEX = Regex("""\u001B\][^\u0007\u001B]*(?:\u0007|\u001B\\)""")
        private val ANSI_SINGLE_REGEX = Regex("""\u001B[@-Z\\-_]""")

        fun stripAnsi(input: String): String {
            if (!input.contains('\u001B')) return input
            return input
                .replace(ANSI_OSC_REGEX, "")
                .replace(ANSI_CSI_REGEX, "")
                .replace(ANSI_SINGLE_REGEX, "")
        }
    }
}
