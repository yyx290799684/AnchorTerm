package com.yangyx.AnchorTerm.terminal

import kotlin.math.max
import kotlin.math.min

/**
 * A single compiled SecureCRT keyword highlighting rule.
 */
data class KeywordRule(
    val patternText: String,
    val isRegex: Boolean,
    val matchCase: Boolean,
    val argbColor: Int,
    val isBold: Boolean,
    val isReverse: Boolean,
    val regex: Regex?
)

/**
 * Parsed SecureCRT Keyword Highlighting scheme (.ini).
 */
data class KeywordHighlightScheme(
    val id: String,
    val name: String,
    val matchCase: Boolean,
    val regexLineMode: Boolean,
    val rules: List<KeywordRule>,
    val isBuiltIn: Boolean = false,
    val isCustomized: Boolean = false
) {
    /** Distinct preview colors in rule order (up to 8) for UI swatches. */
    val previewColors: List<Int>
        get() = rules.map { it.argbColor }.distinct().take(8)
}

/**
 * Resolved style run for a terminal row, expressed in terminal grid column indices.
 */
data class HighlightSpan(
    val startCol: Int,
    val endCol: Int,
    val argbColor: Int,
    val isBold: Boolean
)

/**
 * Parses and evaluates SecureCRT Keyword Highlighting `.ini` files (`Keyword List V2` / `V3`).
 *
 * Supports:
 * - Windows COLORREF BGR hex colors (`00bbggrr`) -> Android ARGB (`0xFFrrggbb`)
 * - V3 style bitmask (`0x01` color, `0x10` bold, `0x02` reverse)
 * - Quote-aware parsing so regex quantifiers like `{1,}` with commas are preserved
 * - Smart word boundaries for plain literal keywords (`|`-separated) and pure-alpha regex matches
 * - Longest-match-wins (tie-broken by earlier rule) so `disconnect`/`inactive`/`bgp:` beat shorter tokens
 * - Zero-length match guard for optional-only regexes
 * - UTF-8 / UTF-16LE / UTF-16BE decoding for files exported from Windows SecureCRT
 */
object SecureCrtKeywordHighlighter {

    private const val FLAG_COLOR = 0x01L
    private const val FLAG_REVERSE = 0x02L
    private const val FLAG_BOLD = 0x10L

    fun decodeIniBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }
        val offset = if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) 3 else 0
        return String(bytes, offset, bytes.size - offset, Charsets.UTF_8)
    }

    fun parseIni(
        rawText: String,
        id: String,
        fallbackName: String = "Imported",
        isBuiltIn: Boolean = false,
        isCustomized: Boolean = false
    ): Result<KeywordHighlightScheme> = runCatching {
        val cleaned = rawText.removePrefix("\uFEFF")
        val lines = cleaned.lineSequence().map { it.trimEnd('\r') }.toList()
        if (lines.isEmpty()) error("Empty keyword file")

        var matchCase = false
        var regexLineMode = false
        var listName = fallbackName.trim().ifBlank { "Imported" }

        val v2Raw = mutableListOf<String>()
        val v3Raw = mutableListOf<String>()
        var currentSection = ""

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            when {
                trimmed.startsWith("D:\"Match Case\"=", ignoreCase = true) -> {
                    matchCase = parseHexInt(trimmed.substringAfter('=')) != 0
                    currentSection = ""
                }
                trimmed.startsWith("D:\"Regex Line Mode\"=", ignoreCase = true) -> {
                    regexLineMode = parseHexInt(trimmed.substringAfter('=')) != 0
                    currentSection = ""
                }
                trimmed.startsWith("S:\"List Name\"=", ignoreCase = true) -> {
                    val parsedName = trimmed.substringAfter('=').trim()
                    if (parsedName.isNotEmpty()) listName = parsedName
                    currentSection = ""
                }
                trimmed.startsWith("Z:\"Keyword List V3\"=", ignoreCase = true) -> {
                    currentSection = "V3"
                }
                trimmed.startsWith("Z:\"Keyword List V2\"=", ignoreCase = true) -> {
                    currentSection = "V2"
                }
                trimmed.startsWith("D:") || trimmed.startsWith("S:") || trimmed.startsWith("Z:") -> {
                    currentSection = ""
                }
                trimmed.startsWith("\"") -> {
                    when (currentSection) {
                        "V3" -> v3Raw.add(trimmed)
                        "V2" -> v2Raw.add(trimmed)
                    }
                }
            }
        }

        val activeRaw = if (v3Raw.isNotEmpty()) v3Raw else v2Raw
        if (activeRaw.isEmpty()) {
            error("No SecureCRT Keyword List V2/V3 entries found")
        }

        val rules = activeRaw.mapNotNull { entry ->
            parseRuleEntry(entry, matchCase)
        }
        if (rules.isEmpty()) {
            error("No valid highlight rules could be compiled")
        }

        KeywordHighlightScheme(
            id = id,
            name = listName,
            matchCase = matchCase,
            regexLineMode = regexLineMode,
            rules = rules,
            isBuiltIn = isBuiltIn,
            isCustomized = isCustomized
        )
    }

    /**
     * Compiles a single editable rule specification into a [KeywordRule].
     */
    fun compileRule(
        patternText: String,
        isRegex: Boolean,
        matchCase: Boolean,
        argbColor: Int,
        isBold: Boolean = false,
        isReverse: Boolean = false
    ): Result<KeywordRule> = runCatching {
        val pattern = patternText
        require(pattern.isNotBlank()) { "Keyword pattern cannot be empty" }
        val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val compiled = compileRuleRegex(pattern, isRegex, options)
            ?: error("Invalid regex or pattern: $pattern")
        KeywordRule(
            patternText = pattern,
            isRegex = isRegex,
            matchCase = matchCase,
            argbColor = argbColor or (0xFF shl 24),
            isBold = isBold,
            isReverse = isReverse,
            regex = compiled
        )
    }

    /**
     * Serializes a [KeywordHighlightScheme] into a valid SecureCRT `Keyword List V3` `.ini` file.
     */
    fun serializeToIni(scheme: KeywordHighlightScheme): String = buildString {
        appendLine("D:\"Match Case\"=${if (scheme.matchCase) "00000001" else "00000000"}")
        appendLine("D:\"Regex Line Mode\"=${if (scheme.regexLineMode) "00000001" else "00000000"}")
        appendLine("S:\"List Name\"=${scheme.name.replace('\n', ' ').replace('\r', ' ').trim()}")
        val countHex = "%08x".format(scheme.rules.size)
        appendLine("Z:\"Keyword List V3\"=$countHex")
        scheme.rules.forEach { rule ->
            val escapedPattern = rule.patternText.replace("\"", "\\\"")
            val bgrHex = argbToBgrHex(rule.argbColor)
            val regexHex = if (rule.isRegex) "00000001" else "00000000"
            var flags = FLAG_COLOR
            if (rule.isReverse) flags = flags or FLAG_REVERSE
            if (rule.isBold) flags = flags or FLAG_BOLD
            val flagsHex = "%08x".format(flags)
            appendLine("\"$escapedPattern\",$bgrHex,$regexHex,$flagsHex")
        }
    }

    internal fun argbToBgrHex(argb: Int): String {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val bgr = (b shl 16) or (g shl 8) or r
        return "%08x".format(bgr)
    }

    private fun parseHexInt(raw: String): Int =
        raw.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16) ?: 0

    internal fun bgrHexToArgb(colorHex: String): Int? {
        val clean = colorHex.trim().removePrefix("0x").removePrefix("0X")
        val value = clean.toLongOrNull(16) ?: return null
        val r = (value and 0xFFL).toInt()
        val g = ((value shr 8) and 0xFFL).toInt()
        val b = ((value shr 16) and 0xFFL).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun parseRuleEntry(line: String, matchCase: Boolean): KeywordRule? {
        val parsed = parseQuotedEntry(line) ?: return null
        val patternText = parsed.pattern
        if (patternText.isEmpty()) return null
        val colorHex = parsed.fields.getOrNull(0) ?: return null
        val argb = bgrHexToArgb(colorHex) ?: return null
        val isRegex = (parsed.fields.getOrNull(1)?.let(::parseHexInt) ?: 0) != 0
        val flags = parsed.fields.getOrNull(2)?.let {
            it.trim().removePrefix("0x").removePrefix("0X").toLongOrNull(16)
        } ?: FLAG_COLOR
        val isBold = (flags and FLAG_BOLD) != 0L
        val isReverse = (flags and FLAG_REVERSE) != 0L

        val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val compiledRegex = compileRuleRegex(patternText, isRegex, options) ?: return null

        return KeywordRule(
            patternText = patternText,
            isRegex = isRegex,
            matchCase = matchCase,
            argbColor = argb,
            isBold = isBold,
            isReverse = isReverse,
            regex = compiledRegex
        )
    }

    private fun compileRuleRegex(
        patternText: String,
        isRegex: Boolean,
        options: Set<RegexOption>
    ): Regex? {
        return runCatching {
            if (isRegex) {
                val safePattern = sanitizeNullableRegex(patternText, options)
                Regex(safePattern, options)
            } else {
                // In SecureCRT non-regex lists, '|' separates literal keyword alternatives.
                val terms = patternText.split('|')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .sortedByDescending { it.length }
                    .distinct()
                if (terms.isEmpty()) return null
                val escaped = terms.joinToString("|") { Regex.escape(it) }
                Regex("(?:$escaped)", options)
            }
        }.getOrNull()
    }

    /**
     * Rewrites SecureCRT regexes containing top-level branches that match the empty string
     * (e.g. `((shut|admin-|\*)?(down)?)` or `(((passive\-)|(silent\-))?)`) so Java's Regex
     * engine does not emit zero-length matches that shadow real tokens like `shutdown` or `inbound`.
     */
    internal fun sanitizeNullableRegex(pattern: String, options: Set<RegexOption> = emptySet()): String {
        val matchesEmpty = runCatching { Regex(pattern, options).matches("") }.getOrDefault(false)
        if (!matchesEmpty) return pattern
        val branches = splitTopLevelAlternation(pattern)
        val rewritten = branches.mapNotNull { branch ->
            val b = branch.trim()
            if (b.isEmpty()) return@mapNotNull null
            if (!runCatching { Regex(b, options).matches("") }.getOrDefault(false)) {
                b
            } else {
                makeBranchNonEmpty(b, options)
            }
        }
        return if (rewritten.isEmpty()) pattern else rewritten.joinToString("|")
    }

    private fun makeBranchNonEmpty(branch: String, options: Set<RegexOption>): String? {
        val unwrapped = unwrapOuterParens(branch)
        if (unwrapped != branch) {
            return makeBranchNonEmpty(unwrapped, options)
        }
        val atoms = splitTopLevelAtoms(branch)
        if (atoms.size == 1 && atoms[0].endsWith("?")) {
            val base = atoms[0].dropLast(1)
            return base.takeIf { it.isNotEmpty() }
        }
        if (atoms.size >= 2 && atoms.all { atom ->
                runCatching { Regex(atom, options).matches("") }.getOrDefault(false)
            }
        ) {
            // For consecutive optional atoms A? B? -> require at least one: (?:A B?|B)
            val mandatoryForms = atoms.indices.map { i ->
                val required = if (atoms[i].endsWith("?")) atoms[i].dropLast(1) else atoms[i]
                val tail = if (i + 1 < atoms.size) atoms.subList(i + 1, atoms.size).joinToString("") else ""
                required + tail
            }.filter { it.isNotEmpty() }
            if (mandatoryForms.isNotEmpty()) {
                return "(?:" + mandatoryForms.joinToString("|") + ")"
            }
        }
        return null
    }

    private fun unwrapOuterParens(s: String): String {
        if (s.length < 2 || s.first() != '(' || s.last() != ')') return s
        var depth = 0
        var escaped = false
        var inCharClass = false
        for (i in s.indices) {
            val ch = s[i]
            if (escaped) { escaped = false; continue }
            if (ch == '\\') { escaped = true; continue }
            if (ch == '[' && !inCharClass) { inCharClass = true; continue }
            if (ch == ']' && inCharClass) { inCharClass = false; continue }
            if (inCharClass) continue
            if (ch == '(') depth++
            else if (ch == ')') {
                depth--
                if (depth == 0 && i < s.lastIndex) return s
            }
        }
        return if (depth == 0) s.substring(1, s.length - 1) else s
    }

    private fun splitTopLevelAlternation(pattern: String): List<String> {
        val parts = mutableListOf<String>()
        var start = 0
        var depth = 0
        var escaped = false
        var inCharClass = false
        for (i in pattern.indices) {
            val ch = pattern[i]
            if (escaped) { escaped = false; continue }
            if (ch == '\\') { escaped = true; continue }
            if (ch == '[' && !inCharClass) { inCharClass = true; continue }
            if (ch == ']' && inCharClass) { inCharClass = false; continue }
            if (inCharClass) continue
            when (ch) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                '|' -> if (depth == 0) {
                    parts.add(pattern.substring(start, i))
                    start = i + 1
                }
            }
        }
        parts.add(pattern.substring(start))
        return parts
    }

    private fun splitTopLevelAtoms(pattern: String): List<String> {
        val atoms = mutableListOf<String>()
        var i = 0
        while (i < pattern.length) {
            val start = i
            when (pattern[i]) {
                '\\' -> i = (i + 2).coerceAtMost(pattern.length)
                '(' -> {
                    var depth = 1
                    var escaped = false
                    var inCharClass = false
                    i++
                    while (i < pattern.length && depth > 0) {
                        val ch = pattern[i]
                        if (escaped) { escaped = false; i++; continue }
                        if (ch == '\\') { escaped = true; i++; continue }
                        if (ch == '[' && !inCharClass) { inCharClass = true; i++; continue }
                        if (ch == ']' && inCharClass) { inCharClass = false; i++; continue }
                        if (!inCharClass) {
                            if (ch == '(') depth++
                            else if (ch == ')') depth--
                        }
                        i++
                    }
                }
                '[' -> {
                    var escaped = false
                    i++
                    while (i < pattern.length) {
                        val ch = pattern[i]
                        if (escaped) { escaped = false; i++; continue }
                        if (ch == '\\') { escaped = true; i++; continue }
                        i++
                        if (ch == ']') break
                    }
                }
                else -> i++
            }
            // Attach trailing quantifier if present.
            if (i < pattern.length && (pattern[i] == '?' || pattern[i] == '*' || pattern[i] == '+')) {
                i++
                if (i < pattern.length && pattern[i] == '?') i++
            } else if (i < pattern.length && pattern[i] == '{') {
                val close = pattern.indexOf('}', i)
                if (close > i) i = close + 1
            }
            atoms.add(pattern.substring(start, i))
        }
        return atoms
    }

    private data class ParsedEntry(val pattern: String, val fields: List<String>)

    private fun parseQuotedEntry(line: String): ParsedEntry? {
        if (!line.startsWith("\"")) return null
        val sb = StringBuilder()
        var i = 1
        var closed = false
        while (i < line.length) {
            val ch = line[i]
            if (ch == '\\' && i + 1 < line.length && line[i + 1] == '"') {
                sb.append('"')
                i += 2
                continue
            }
            if (ch == '"') {
                closed = true
                i++
                break
            }
            sb.append(ch)
            i++
        }
        if (!closed) return null
        val rest = line.substring(i).trim()
        val fields = rest.trimStart(',')
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return ParsedEntry(sb.toString(), fields)
    }

    private data class CandidateMatch(
        val start: Int,
        val end: Int,
        val ruleIndex: Int,
        val argbColor: Int,
        val isBold: Boolean
    )

    /**
     * Computes non-overlapping highlight spans mapped to terminal cell columns.
     */
    fun highlightRow(
        cells: Array<TermCell>,
        scheme: KeywordHighlightScheme,
        lightBackground: Boolean = false
    ): List<HighlightSpan> {
        if (cells.isEmpty() || scheme.rules.isEmpty()) return emptyList()
        val textBuilder = StringBuilder(cells.size)
        val charToCol = ArrayList<Int>(cells.size)
        val charToColEnd = ArrayList<Int>(cells.size)

        var col = 0
        while (col < cells.size) {
            val cell = cells[col]
            if (cell.width == 0) {
                col++
                continue
            }
            val ch = cell.char.ifEmpty { " " }
            val step = cell.width.coerceAtLeast(1)
            for (k in ch.indices) {
                textBuilder.append(ch[k])
                charToCol.add(col)
                charToColEnd.add(col + step)
            }
            col += step
        }

        val lineText = textBuilder.toString()
        if (lineText.isBlank()) return emptyList()
        val trimmedEnd = min(lineText.trimEnd().length, 2048)
        if (trimmedEnd == 0) return emptyList()
        val target = lineText.substring(0, trimmedEnd)

        val candidates = mutableListOf<CandidateMatch>()
        for ((ruleIdx, rule) in scheme.rules.withIndex()) {
            val regex = rule.regex ?: continue
            var match = regex.find(target, 0)
            var matchCount = 0
            while (match != null && matchCount < 512) {
                val start = match.range.first
                val end = match.range.last + 1
                if (end > start && passesBoundaryCheck(target, start, end, rule.isRegex)) {
                    candidates.add(
                        CandidateMatch(
                            start = start,
                            end = end,
                            ruleIndex = ruleIdx,
                            argbColor = if (lightBackground) adaptForLightBg(rule.argbColor) else rule.argbColor,
                            isBold = rule.isBold
                        )
                    )
                    matchCount++
                }
                val nextPos = if (end > start) end else start + 1
                if (nextPos > target.length) break
                match = regex.find(target, nextPos)
            }
        }
        if (candidates.isEmpty()) return emptyList()

        // Prefer longer matches first (e.g. `disconnect` > `connect`, `inactive` > `active`,
        // `10.0.0.1/24` > `0/24`, `bgp:` > `bgp`), tie-broken by earlier rule order.
        candidates.sortWith(
            compareByDescending<CandidateMatch> { it.end - it.start }
                .thenBy { it.ruleIndex }
                .thenBy { it.start }
        )

        val colorPerChar = IntArray(target.length)
        val boldPerChar = BooleanArray(target.length)
        val claimed = BooleanArray(target.length)

        for (m in candidates) {
            var overlap = false
            for (i in m.start until m.end) {
                if (claimed[i]) {
                    overlap = true
                    break
                }
            }
            if (overlap) continue
            for (i in m.start until m.end) {
                claimed[i] = true
                colorPerChar[i] = m.argbColor
                boldPerChar[i] = m.isBold
            }
        }

        val spans = mutableListOf<HighlightSpan>()
        var i = 0
        while (i < target.length) {
            if (!claimed[i]) {
                i++
                continue
            }
            val color = colorPerChar[i]
            val bold = boldPerChar[i]
            val startCol = charToCol[i]
            var endCol = charToColEnd[i]
            var j = i + 1
            while (j < target.length && claimed[j] && colorPerChar[j] == color && boldPerChar[j] == bold) {
                endCol = charToColEnd[j]
                j++
            }
            spans.add(HighlightSpan(startCol, endCol, color, bold))
            i = j
        }
        return spans
    }

    data class TextHighlightSpan(
        val start: Int,
        val end: Int,
        val argbColor: Int,
        val isBold: Boolean
    )

    /**
     * Computes non-overlapping highlight spans mapped to character offsets in a plain text line.
     * Reuses the same boundary checks, match priority, and light-background adaptation as terminal rows.
     */
    fun highlightText(
        lineText: String,
        scheme: KeywordHighlightScheme,
        lightBackground: Boolean = false
    ): List<TextHighlightSpan> {
        if (lineText.isBlank() || scheme.rules.isEmpty()) return emptyList()
        val trimmedEnd = min(lineText.trimEnd().length, 2048)
        if (trimmedEnd == 0) return emptyList()
        val target = lineText.substring(0, trimmedEnd)

        val candidates = mutableListOf<CandidateMatch>()
        for ((ruleIdx, rule) in scheme.rules.withIndex()) {
            val regex = rule.regex ?: continue
            var match = regex.find(target, 0)
            var matchCount = 0
            while (match != null && matchCount < 256) {
                val start = match.range.first
                val end = match.range.last + 1
                if (end > start && passesBoundaryCheck(target, start, end, rule.isRegex)) {
                    candidates.add(
                        CandidateMatch(
                            start = start,
                            end = end,
                            ruleIndex = ruleIdx,
                            argbColor = if (lightBackground) adaptForLightBg(rule.argbColor) else rule.argbColor,
                            isBold = rule.isBold
                        )
                    )
                    matchCount++
                }
                val nextPos = if (end > start) end else start + 1
                if (nextPos > target.length) break
                match = regex.find(target, nextPos)
            }
        }
        if (candidates.isEmpty()) return emptyList()

        candidates.sortWith(
            compareByDescending<CandidateMatch> { it.end - it.start }
                .thenBy { it.ruleIndex }
                .thenBy { it.start }
        )

        val colorPerChar = IntArray(target.length)
        val boldPerChar = BooleanArray(target.length)
        val claimed = BooleanArray(target.length)

        for (m in candidates) {
            var overlap = false
            for (i in m.start until m.end) {
                if (claimed[i]) {
                    overlap = true
                    break
                }
            }
            if (overlap) continue
            for (i in m.start until m.end) {
                claimed[i] = true
                colorPerChar[i] = m.argbColor
                boldPerChar[i] = m.isBold
            }
        }

        val spans = mutableListOf<TextHighlightSpan>()
        var i = 0
        while (i < target.length) {
            if (!claimed[i]) {
                i++
                continue
            }
            val color = colorPerChar[i]
            val bold = boldPerChar[i]
            var j = i + 1
            while (j < target.length && claimed[j] && colorPerChar[j] == color && boldPerChar[j] == bold) {
                j++
            }
            spans.add(TextHighlightSpan(i, j, color, bold))
            i = j
        }
        return spans
    }

    /**
     * Prevents plain-word keywords (`up`, `in`, `red`, `active`, etc.) from accidentally coloring
     * substrings inside unrelated identifiers (`group`, `interface`, `redistribute`, `inactive`).
     */
    private fun passesBoundaryCheck(text: String, start: Int, end: Int, isRegex: Boolean): Boolean {
        val slice = text.substring(start, end)
        val isPureAlpha = slice.all { it in 'a'..'z' || it in 'A'..'Z' }
        val shouldCheck = !isRegex || isPureAlpha
        if (!shouldCheck) return true

        val prev = if (start > 0) text[start - 1] else ' '
        val next = if (end < text.length) text[end] else ' '
        val prevIsWord = prev.isLetterOrDigit() || prev == '_'
        val nextIsWord = next.isLetterOrDigit() || next == '_'
        return !prevIsWord && !nextIsWord
    }

    /**
     * Slightly darkens bright neon SecureCRT colors when rendered on light terminal themes so text
     * stays legible without altering dark-theme fidelity.
     */
    internal fun adaptForLightBg(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        if (luminance <= 0.55) return argb
        val factor = 0.58
        val nr = min(255, max(0, (r * factor).toInt()))
        val ng = min(255, max(0, (g * factor).toInt()))
        val nb = min(255, max(0, (b * factor).toInt()))
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    /**
     * Utility for computing luminance of a background ARGB color.
     */
    fun isLightColor(argbLong: Long): Boolean {
        val r = ((argbLong shr 16) and 0xFFL).toInt()
        val g = ((argbLong shr 8) and 0xFFL).toInt()
        val b = (argbLong and 0xFFL).toInt()
        return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0 > 0.6
    }
}
