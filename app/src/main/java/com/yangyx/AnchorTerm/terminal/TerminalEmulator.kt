package com.yangyx.AnchorTerm.terminal

import androidx.compose.runtime.Immutable
import java.io.ByteArrayOutputStream

/**
 * Compact terminal cell representation.
 * Color values:
 * -1 = default foreground/background
 * 0..255 = xterm 256-color palette index
 * >= 0x1000000 (0x01RRGGBB) = 24-bit TrueColor
 */
@Immutable
data class TermStyle(
    val fg: Int = DEFAULT_COLOR,
    val bg: Int = DEFAULT_COLOR,
    val attrs: Int = 0
) {
    val isBold: Boolean get() = (attrs and ATTR_BOLD) != 0
    val isDim: Boolean get() = (attrs and ATTR_DIM) != 0
    val isItalic: Boolean get() = (attrs and ATTR_ITALIC) != 0
    val isUnderline: Boolean get() = (attrs and ATTR_UNDERLINE) != 0
    val isInverse: Boolean get() = (attrs and ATTR_INVERSE) != 0
    val isStrikethrough: Boolean get() = (attrs and ATTR_STRIKE) != 0

    companion object {
        const val DEFAULT_COLOR = -1
        const val TRUE_COLOR_FLAG = 0x01000000
        const val ATTR_BOLD = 1 shl 0
        const val ATTR_DIM = 1 shl 1
        const val ATTR_ITALIC = 1 shl 2
        const val ATTR_UNDERLINE = 1 shl 3
        const val ATTR_INVERSE = 1 shl 4
        const val ATTR_STRIKE = 1 shl 5
        val DEFAULT = TermStyle()
    }
}

class TermCell(
    var char: String = " ",
    var width: Int = 1, // 0 = continuation cell of wide char, 1 = normal, 2 = wide (CJK)
    var style: TermStyle = TermStyle.DEFAULT
) {
    fun reset(style: TermStyle = TermStyle.DEFAULT) {
        char = " "
        width = 1
        this.style = style
    }

    fun copyFrom(other: TermCell) {
        char = other.char
        width = other.width
        style = other.style
    }
}

data class SearchMatch(val lineIndex: Int, val colStart: Int, val length: Int)

data class TerminalSnapshot(
    val version: Int,
    val cols: Int,
    val rows: Int,
    val cursorRow: Int,
    val cursorCol: Int,
    val cursorVisible: Boolean,
    val title: String,
    val totalLines: Int,
    val scrollbackCount: Int,
    val lines: List<Array<TermCell>>,
    val maxCols: Int = cols,
    val wrapMode: Boolean = true
)

/**
 * Full VT100 / ANSI / xterm-256color terminal emulator with UTF-8 streaming decoder, CJK wide
 * character layout, 10,000+ line scrollback buffer, alternate screen buffer, and search.
 */
class TerminalEmulator(
    initialCols: Int = 80,
    initialRows: Int = 24,
    private var maxScrollback: Int = 10_000,
    private val onLineCommitted: ((String) -> Unit)? = null
) {
    private val lock = Any()

    var cols: Int = initialCols.coerceAtLeast(20)
        private set
    var rows: Int = initialRows.coerceAtLeast(8)
        private set

    private var primaryScreen: Array<Array<TermCell>> = createScreen(rows, cols)
    private var primaryWrapped: BooleanArray = BooleanArray(rows)
    private var altScreen: Array<Array<TermCell>> = createScreen(rows, cols)
    private var altWrapped: BooleanArray = BooleanArray(rows)
    private var activeScreen: Array<Array<TermCell>> = primaryScreen
    private var activeWrapped: BooleanArray = primaryWrapped
    private var usingAltScreen: Boolean = false

    private val scrollback = ArrayDeque<Array<TermCell>>()
    private val scrollbackWrapped = ArrayDeque<Boolean>()

    private var cursorRow = 0
    private var cursorCol = 0
    private var savedRow = 0
    private var savedCol = 0
    private var savedStyle = TermStyle.DEFAULT

    private var scrollTop = 0
    private var scrollBottom = rows - 1
    private var currentStyle = TermStyle.DEFAULT

    private var cursorVisible = true
    var bracketedPasteMode = false
        private set
    var windowTitle = ""
        private set

    private var version = 0
    private val pendingLogLine = StringBuilder()
    private var unloggedStartRow = 0

    // Parser state
    private enum class ParseState { GROUND, ESC, ESC_INTERMEDIATE, CSI, OSC, OSC_ESC }
    private var state = ParseState.GROUND
    private val csiBuffer = StringBuilder()
    private val oscBuffer = StringBuilder()

    // Streaming UTF-8 decoder state
    private val utf8Buf = ByteArrayOutputStream()
    private var utf8Expected = 0

    fun setMaxScrollback(lines: Int) {
        synchronized(lock) {
            maxScrollback = lines.coerceIn(1_000, 20_000)
            while (scrollback.size > maxScrollback) {
                scrollback.removeFirst()
                if (scrollbackWrapped.isNotEmpty()) scrollbackWrapped.removeFirst()
            }
            version++
        }
    }

    fun write(bytes: ByteArray, length: Int = bytes.size) {
        synchronized(lock) {
            for (i in 0 until length.coerceAtMost(bytes.size)) {
                val b = bytes[i].toInt() and 0xFF
                decodeUtf8Byte(b)
            }
            version++
        }
    }

    fun writeText(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        write(bytes, bytes.size)
    }

    fun clearAll() {
        synchronized(lock) {
            pendingLogLine.setLength(0)
            unloggedStartRow = 0
            scrollback.clear()
            scrollbackWrapped.clear()
            activeScreen = createScreen(rows, cols)
            activeWrapped = BooleanArray(rows)
            if (usingAltScreen) {
                altScreen = activeScreen
                altWrapped = activeWrapped
            } else {
                primaryScreen = activeScreen
                primaryWrapped = activeWrapped
            }
            cursorRow = 0
            cursorCol = 0
            version++
        }
    }

    fun resize(newCols: Int, newRows: Int) {
        synchronized(lock) {
            val safeCols = newCols.coerceAtLeast(20)
            val safeRows = newRows.coerceAtLeast(8)
            if (safeCols == cols && safeRows == rows) return

            if (safeCols == cols) {
                val primaryResized = resizeScreen(primaryScreen, primaryWrapped, rows, cols, safeRows, safeCols, cursorRow)
                if (!usingAltScreen) {
                    for ((line, wrapped) in primaryResized.evicted) {
                        scrollback.addLast(line)
                        scrollbackWrapped.addLast(wrapped)
                        if (scrollback.size > maxScrollback) {
                            scrollback.removeFirst()
                            if (scrollbackWrapped.isNotEmpty()) scrollbackWrapped.removeFirst()
                        }
                        if (unloggedStartRow > 0) {
                            unloggedStartRow--
                        } else {
                            emitLogRow(line, wrapped)
                        }
                    }
                }
                primaryScreen = primaryResized.screen
                primaryWrapped = primaryResized.wrapped
                val rowShift = primaryResized.evicted.size
                cursorRow = (cursorRow - rowShift).coerceIn(0, safeRows - 1)
                cursorCol = cursorCol.coerceIn(0, safeCols - 1)
            } else {
                if (!usingAltScreen && pendingLogLine.isNotEmpty()) {
                    flushPendingLogLineOnlyLocked()
                }
                val reflowed = reflowPrimaryAndScrollback(safeRows, safeCols)
                scrollback.clear()
                scrollbackWrapped.clear()
                for ((line, wrapped) in reflowed.scrollbackRows) {
                    scrollback.addLast(line)
                    scrollbackWrapped.addLast(wrapped)
                }
                primaryScreen = reflowed.screen
                primaryWrapped = reflowed.wrapped
                if (!usingAltScreen) {
                    for ((line, wrapped) in reflowed.newlyEvictedUnlogged) {
                        emitLogRow(line, wrapped)
                    }
                    unloggedStartRow = reflowed.unloggedStartRow.coerceIn(0, safeRows)
                    cursorRow = reflowed.cursorRow.coerceIn(0, safeRows - 1)
                    cursorCol = reflowed.cursorCol.coerceIn(0, safeCols - 1)
                } else {
                    cursorRow = cursorRow.coerceIn(0, safeRows - 1)
                    cursorCol = cursorCol.coerceIn(0, safeCols - 1)
                }
            }
            val altResized = resizeScreen(altScreen, altWrapped, rows, cols, safeRows, safeCols, cursorRow)
            altScreen = altResized.screen
            altWrapped = altResized.wrapped
            activeScreen = if (usingAltScreen) altScreen else primaryScreen
            activeWrapped = if (usingAltScreen) altWrapped else primaryWrapped
            cols = safeCols
            rows = safeRows
            scrollTop = 0
            scrollBottom = rows - 1
            version++
        }
    }

    fun getVersion(): Int = synchronized(lock) { version }

    fun snapshot(wrapMode: Boolean = true): TerminalSnapshot = synchronized(lock) {
        val sbSize = if (usingAltScreen) 0 else scrollback.size
        val rawTotal = sbSize + rows
        if (wrapMode) {
            val combined = ArrayList<Array<TermCell>>(rawTotal)
            if (!usingAltScreen) {
                for (line in scrollback) {
                    combined.add(cloneLine(line))
                }
            }
            for (r in 0 until rows) {
                combined.add(cloneLine(activeScreen[r]))
            }
            return@synchronized TerminalSnapshot(
                version = version,
                cols = cols,
                rows = rows,
                cursorRow = cursorRow,
                cursorCol = cursorCol,
                cursorVisible = cursorVisible,
                title = windowTitle,
                totalLines = combined.size,
                scrollbackCount = sbSize,
                lines = combined,
                maxCols = cols,
                wrapMode = true
            )
        }

        // No-wrap mode: merge consecutive soft-wrapped rows into single horizontal logical lines.
        val rawLines = ArrayList<Array<TermCell>>(rawTotal)
        val rawWrapped = BooleanArray(rawTotal)
        var idx = 0
        if (!usingAltScreen) {
            val iterLines = scrollback.iterator()
            val iterWrap = scrollbackWrapped.iterator()
            while (iterLines.hasNext()) {
                rawLines.add(iterLines.next())
                rawWrapped[idx] = if (iterWrap.hasNext()) iterWrap.next() else false
                idx++
            }
        }
        for (r in 0 until rows) {
            rawLines.add(activeScreen[r])
            rawWrapped[idx] = activeWrapped.getOrElse(r) { false }
            idx++
        }

        val targetRawRow = sbSize + cursorRow
        var mappedCursorRow = 0
        var mappedCursorCol = cursorCol
        var maxLineCols = cols
        val merged = ArrayList<Array<TermCell>>(rawTotal)

        var r = 0
        while (r < rawTotal) {
            val group = ArrayList<Array<TermCell>>()
            val startR = r
            var offset = 0
            while (true) {
                val curLine = rawLines[r]
                if (r == targetRawRow) {
                    mappedCursorRow = merged.size
                    mappedCursorCol = offset + cursorCol
                }
                group.add(curLine)
                offset += curLine.size
                if (!rawWrapped[r] || r + 1 >= rawTotal) break
                r++
            }
            if (group.size == 1) {
                val cloned = cloneLine(group[0])
                merged.add(cloned)
                if (cloned.size > maxLineCols) maxLineCols = cloned.size
            } else {
                // Trim trailing blank cells only on non-last chunk shouldn't happen since soft-wrapped fills cols.
                val totalLen = group.sumOf { it.size }
                val joined = Array(totalLen) { TermCell() }
                var pos = 0
                for (chunk in group) {
                    for (cell in chunk) {
                        joined[pos].char = cell.char
                        joined[pos].width = cell.width
                        joined[pos].style = cell.style
                        pos++
                    }
                }
                // Trim excessive trailing spaces on merged line while preserving cursor position.
                var lastUsed = totalLen - 1
                while (lastUsed >= cols && joined[lastUsed].width == 1 && joined[lastUsed].char == " ") {
                    lastUsed--
                }
                val finalLen = maxOf(cols, lastUsed + 1, if (targetRawRow in startR..r) mappedCursorCol + 1 else 0)
                val trimmed: Array<TermCell> = if (finalLen < totalLen) {
                    Array(finalLen) { joined[it] }
                } else {
                    joined
                }
                merged.add(trimmed)
                if (trimmed.size > maxLineCols) maxLineCols = trimmed.size
            }
            r++
        }

        TerminalSnapshot(
            version = version,
            cols = cols,
            rows = rows,
            cursorRow = mappedCursorRow,
            cursorCol = mappedCursorCol,
            cursorVisible = cursorVisible,
            title = windowTitle,
            totalLines = merged.size,
            scrollbackCount = 0,
            lines = merged,
            maxCols = maxLineCols,
            wrapMode = false
        )
    }

    fun getAllText(): String = synchronized(lock) {
        val sb = StringBuilder()
        if (!usingAltScreen) {
            for (line in scrollback) {
                sb.appendLine(lineToText(line))
            }
        }
        for (r in 0 until rows) {
            sb.append(lineToText(activeScreen[r]))
            if (r < rows - 1) sb.append('\n')
        }
        sb.toString().trimEnd()
    }

    fun search(query: String, wrapMode: Boolean = true): List<SearchMatch> {
        if (query.isEmpty()) return emptyList()
        val snap = snapshot(wrapMode = wrapMode)
        return searchInLines(snap.lines, query)
    }

    private fun decodeUtf8Byte(b: Int) {
        when {
            utf8Expected > 0 -> {
                if ((b and 0xC0) == 0x80) {
                    utf8Buf.write(b)
                    utf8Expected--
                    if (utf8Expected == 0) {
                        val decoded = String(utf8Buf.toByteArray(), Charsets.UTF_8)
                        utf8Buf.reset()
                        decoded.codePoints().forEach { cp -> processCodePoint(cp) }
                    }
                } else {
                    utf8Buf.reset()
                    utf8Expected = 0
                    decodeUtf8Byte(b)
                }
            }
            b < 0x80 -> processCodePoint(b)
            (b and 0xE0) == 0xC0 -> { utf8Buf.reset(); utf8Buf.write(b); utf8Expected = 1 }
            (b and 0xF0) == 0xE0 -> { utf8Buf.reset(); utf8Buf.write(b); utf8Expected = 2 }
            (b and 0xF8) == 0xF0 -> { utf8Buf.reset(); utf8Buf.write(b); utf8Expected = 3 }
            else -> processCodePoint(0xFFFD)
        }
    }

    private fun processCodePoint(cp: Int) {
        when (state) {
            ParseState.GROUND -> handleGround(cp)
            ParseState.ESC -> handleEsc(cp)
            ParseState.ESC_INTERMEDIATE -> {
                // Ignore charset designators like ESC ( B
                state = ParseState.GROUND
            }
            ParseState.CSI -> handleCsi(cp)
            ParseState.OSC -> handleOsc(cp)
            ParseState.OSC_ESC -> {
                if (cp == '\\'.code) {
                    finishOsc()
                }
                state = ParseState.GROUND
            }
        }
    }

    private fun handleGround(cp: Int) {
        when (cp) {
            0x1B -> state = ParseState.ESC
            0x0D -> cursorCol = 0 // CR
            0x0A, 0x0B, 0x0C -> lineFeed() // LF, VT, FF
            0x08 -> if (cursorCol > 0) cursorCol-- // BS
            0x09 -> { // TAB
                val nextTab = ((cursorCol / 8) + 1) * 8
                cursorCol = nextTab.coerceAtMost(cols - 1)
            }
            0x07 -> Unit // BEL
            else -> if (cp >= 0x20) putChar(cp)
        }
    }

    private fun handleEsc(cp: Int) {
        when (cp) {
            '['.code -> {
                csiBuffer.setLength(0)
                state = ParseState.CSI
            }
            ']'.code -> {
                oscBuffer.setLength(0)
                state = ParseState.OSC
            }
            '('.code, ')'.code, '*'.code, '+'.code -> {
                state = ParseState.ESC_INTERMEDIATE
            }
            '7'.code -> {
                savedRow = cursorRow
                savedCol = cursorCol
                savedStyle = currentStyle
                state = ParseState.GROUND
            }
            '8'.code -> {
                cursorRow = savedRow.coerceIn(0, rows - 1)
                cursorCol = savedCol.coerceIn(0, cols - 1)
                currentStyle = savedStyle
                state = ParseState.GROUND
            }
            'M'.code -> { // Reverse Index
                if (cursorRow == scrollTop) {
                    scrollDown(scrollTop, scrollBottom, 1)
                } else if (cursorRow > 0) {
                    cursorRow--
                }
                state = ParseState.GROUND
            }
            'D'.code -> {
                lineFeed()
                state = ParseState.GROUND
            }
            'E'.code -> {
                cursorCol = 0
                lineFeed()
                state = ParseState.GROUND
            }
            'c'.code -> { // RIS reset
                currentStyle = TermStyle.DEFAULT
                cursorRow = 0
                cursorCol = 0
                scrollTop = 0
                scrollBottom = rows - 1
                clearScreen(2)
                state = ParseState.GROUND
            }
            else -> state = ParseState.GROUND
        }
    }

    private fun handleCsi(cp: Int) {
        if (cp in 0x40..0x7E) {
            executeCsi(csiBuffer.toString(), cp.toChar())
            state = ParseState.GROUND
        } else {
            if (csiBuffer.length < 128) csiBuffer.append(cp.toChar())
        }
    }

    private fun handleOsc(cp: Int) {
        when (cp) {
            0x07 -> {
                finishOsc()
                state = ParseState.GROUND
            }
            0x1B -> state = ParseState.OSC_ESC
            else -> if (oscBuffer.length < 512) oscBuffer.append(cp.toChar())
        }
    }

    private fun finishOsc() {
        val content = oscBuffer.toString()
        val sep = content.indexOf(';')
        if (sep > 0) {
            val code = content.substring(0, sep)
            val value = content.substring(sep + 1)
            if (code == "0" || code == "2") {
                windowTitle = value
            }
        }
    }

    private fun executeCsi(rawParams: String, finalChar: Char) {
        val isPrivate = rawParams.startsWith("?")
        val clean = if (isPrivate) rawParams.substring(1) else rawParams
        val params = if (clean.isEmpty()) emptyList() else clean.split(";").map { it.toIntOrNull() ?: 0 }
        val p1 = params.getOrElse(0) { 0 }
        val p2 = params.getOrElse(1) { 0 }

        if (isPrivate) {
            when (finalChar) {
                'h' -> params.forEach { setPrivateMode(it, true) }
                'l' -> params.forEach { setPrivateMode(it, false) }
            }
            return
        }

        when (finalChar) {
            'A' -> cursorRow = (cursorRow - p1.coerceAtLeast(1)).coerceAtLeast(0)
            'B' -> cursorRow = (cursorRow + p1.coerceAtLeast(1)).coerceAtMost(rows - 1)
            'C' -> cursorCol = (cursorCol + p1.coerceAtLeast(1)).coerceAtMost(cols - 1)
            'D' -> cursorCol = (cursorCol - p1.coerceAtLeast(1)).coerceAtLeast(0)
            'E' -> {
                cursorRow = (cursorRow + p1.coerceAtLeast(1)).coerceAtMost(rows - 1)
                cursorCol = 0
            }
            'F' -> {
                cursorRow = (cursorRow - p1.coerceAtLeast(1)).coerceAtLeast(0)
                cursorCol = 0
            }
            'G' -> cursorCol = (p1.coerceAtLeast(1) - 1).coerceIn(0, cols - 1)
            'H', 'f' -> {
                cursorRow = (p1.coerceAtLeast(1) - 1).coerceIn(0, rows - 1)
                cursorCol = (p2.coerceAtLeast(1) - 1).coerceIn(0, cols - 1)
            }
            'd' -> cursorRow = (p1.coerceAtLeast(1) - 1).coerceIn(0, rows - 1)
            'J' -> clearScreen(p1)
            'K' -> clearLine(p1)
            'L' -> if (cursorRow in scrollTop..scrollBottom) scrollDown(cursorRow, scrollBottom, p1.coerceAtLeast(1))
            'M' -> if (cursorRow in scrollTop..scrollBottom) scrollUp(cursorRow, scrollBottom, p1.coerceAtLeast(1))
            'S' -> scrollUp(scrollTop, scrollBottom, p1.coerceAtLeast(1))
            'T' -> scrollDown(scrollTop, scrollBottom, p1.coerceAtLeast(1))
            'P' -> deleteChars(p1.coerceAtLeast(1))
            '@' -> insertChars(p1.coerceAtLeast(1))
            'X' -> eraseChars(p1.coerceAtLeast(1))
            'm' -> applySgr(if (params.isEmpty()) listOf(0) else params)
            'r' -> {
                val top = (p1.coerceAtLeast(1) - 1).coerceIn(0, rows - 1)
                val bottom = (if (p2 == 0) rows else p2).coerceIn(1, rows) - 1
                if (top < bottom) {
                    scrollTop = top
                    scrollBottom = bottom
                } else {
                    scrollTop = 0
                    scrollBottom = rows - 1
                }
                cursorRow = 0
                cursorCol = 0
            }
            's' -> {
                savedRow = cursorRow
                savedCol = cursorCol
                savedStyle = currentStyle
            }
            'u' -> {
                cursorRow = savedRow.coerceIn(0, rows - 1)
                cursorCol = savedCol.coerceIn(0, cols - 1)
                currentStyle = savedStyle
            }
        }
    }

    private fun setPrivateMode(mode: Int, enabled: Boolean) {
        when (mode) {
            25 -> cursorVisible = enabled
            2004 -> bracketedPasteMode = enabled
            47, 1047, 1049 -> {
                if (enabled && !usingAltScreen) {
                    savedRow = cursorRow
                    savedCol = cursorCol
                    savedStyle = currentStyle
                    usingAltScreen = true
                    altScreen = createScreen(rows, cols)
                    altWrapped = BooleanArray(rows)
                    activeScreen = altScreen
                    activeWrapped = altWrapped
                    cursorRow = 0
                    cursorCol = 0
                } else if (!enabled && usingAltScreen) {
                    usingAltScreen = false
                    activeScreen = primaryScreen
                    activeWrapped = primaryWrapped
                    cursorRow = savedRow.coerceIn(0, rows - 1)
                    cursorCol = savedCol.coerceIn(0, cols - 1)
                    currentStyle = savedStyle
                }
            }
        }
    }

    private fun applySgr(params: List<Int>) {
        var i = 0
        var fg = currentStyle.fg
        var bg = currentStyle.bg
        var attrs = currentStyle.attrs
        while (i < params.size) {
            when (val code = params[i]) {
                0 -> { fg = TermStyle.DEFAULT_COLOR; bg = TermStyle.DEFAULT_COLOR; attrs = 0 }
                1 -> attrs = attrs or TermStyle.ATTR_BOLD
                2 -> attrs = attrs or TermStyle.ATTR_DIM
                3 -> attrs = attrs or TermStyle.ATTR_ITALIC
                4 -> attrs = attrs or TermStyle.ATTR_UNDERLINE
                7 -> attrs = attrs or TermStyle.ATTR_INVERSE
                9 -> attrs = attrs or TermStyle.ATTR_STRIKE
                22 -> attrs = attrs and (TermStyle.ATTR_BOLD or TermStyle.ATTR_DIM).inv()
                23 -> attrs = attrs and TermStyle.ATTR_ITALIC.inv()
                24 -> attrs = attrs and TermStyle.ATTR_UNDERLINE.inv()
                27 -> attrs = attrs and TermStyle.ATTR_INVERSE.inv()
                29 -> attrs = attrs and TermStyle.ATTR_STRIKE.inv()
                in 30..37 -> fg = code - 30
                39 -> fg = TermStyle.DEFAULT_COLOR
                in 40..47 -> bg = code - 40
                49 -> bg = TermStyle.DEFAULT_COLOR
                in 90..97 -> fg = (code - 90) + 8
                in 100..107 -> bg = (code - 100) + 8
                38, 48 -> {
                    val isFg = code == 38
                    val mode = params.getOrNull(i + 1)
                    if (mode == 5 && i + 2 < params.size) {
                        val color = params[i + 2].coerceIn(0, 255)
                        if (isFg) fg = color else bg = color
                        i += 2
                    } else if (mode == 2 && i + 4 < params.size) {
                        val r = params[i + 2].coerceIn(0, 255)
                        val g = params[i + 3].coerceIn(0, 255)
                        val b = params[i + 4].coerceIn(0, 255)
                        val packed = TermStyle.TRUE_COLOR_FLAG or (r shl 16) or (g shl 8) or b
                        if (isFg) fg = packed else bg = packed
                        i += 4
                    }
                }
            }
            i++
        }
        currentStyle = TermStyle(fg, bg, attrs)
    }

    private fun putChar(cp: Int) {
        val w = charWidth(cp)
        if (w == 0) return // ignore combining marks in MVP cell grid
        val str = String(Character.toChars(cp))
        if (cursorCol + w > cols) {
            activeWrapped[cursorRow] = true
            cursorCol = 0
            lineFeed(isSoftWrap = true)
        }
        val line = activeScreen[cursorRow]
        line[cursorCol].char = str
        line[cursorCol].width = w
        line[cursorCol].style = currentStyle
        if (w == 2 && cursorCol + 1 < cols) {
            line[cursorCol + 1].char = ""
            line[cursorCol + 1].width = 0
            line[cursorCol + 1].style = currentStyle
        }
        cursorCol += w
        if (cursorCol >= cols) {
            cursorCol = cols - 1
            // Wrap cleanly on next printable char
            if (cursorCol == cols - 1 && w == 1) {
                cursorCol = cols
            }
        }
    }

    private fun lineFeed(isSoftWrap: Boolean = false) {
        if (!isSoftWrap) {
            activeWrapped[cursorRow] = false
            commitCompletedRowsUpTo(cursorRow)
        }
        if (cursorRow == scrollBottom) {
            scrollUp(scrollTop, scrollBottom, 1, addToScrollback = !usingAltScreen && scrollTop == 0)
        } else if (cursorRow < rows - 1) {
            cursorRow++
        }
    }

    private fun scrollUp(top: Int, bottom: Int, count: Int, addToScrollback: Boolean = false) {
        repeat(count) {
            if (addToScrollback) {
                val evicted = cloneLine(activeScreen[top])
                val wasWrapped = activeWrapped[top]
                scrollback.addLast(evicted)
                scrollbackWrapped.addLast(wasWrapped)
                if (scrollback.size > maxScrollback) {
                    scrollback.removeFirst()
                    if (scrollbackWrapped.isNotEmpty()) scrollbackWrapped.removeFirst()
                }
                if (unloggedStartRow > 0) {
                    unloggedStartRow--
                } else {
                    emitLogRow(evicted, wasWrapped)
                }
            }
            for (r in top until bottom) {
                activeScreen[r] = activeScreen[r + 1]
                activeWrapped[r] = activeWrapped[r + 1]
            }
            activeScreen[bottom] = createEmptyLine(cols, currentStyle)
            activeWrapped[bottom] = false
        }
    }

    private fun scrollDown(top: Int, bottom: Int, count: Int) {
        repeat(count) {
            for (r in bottom downTo top + 1) {
                activeScreen[r] = activeScreen[r - 1]
                activeWrapped[r] = activeWrapped[r - 1]
            }
            activeScreen[top] = createEmptyLine(cols, currentStyle)
            activeWrapped[top] = false
        }
    }

    private fun clearScreen(mode: Int) {
        when (mode) {
            0 -> {
                clearLine(0)
                for (r in cursorRow + 1 until rows) {
                    activeScreen[r] = createEmptyLine(cols, currentStyle)
                    activeWrapped[r] = false
                }
            }
            1 -> {
                clearLine(1)
                for (r in 0 until cursorRow) {
                    activeScreen[r] = createEmptyLine(cols, currentStyle)
                    activeWrapped[r] = false
                }
            }
            2 -> {
                if (!usingAltScreen) unloggedStartRow = 0
                for (r in 0 until rows) {
                    activeScreen[r] = createEmptyLine(cols, currentStyle)
                    activeWrapped[r] = false
                }
            }
            3 -> {
                pendingLogLine.setLength(0)
                if (!usingAltScreen) unloggedStartRow = 0
                scrollback.clear()
                scrollbackWrapped.clear()
                for (r in 0 until rows) {
                    activeScreen[r] = createEmptyLine(cols, currentStyle)
                    activeWrapped[r] = false
                }
            }
        }
    }

    private fun clearLine(mode: Int) {
        val line = activeScreen[cursorRow]
        when (mode) {
            0 -> {
                for (c in cursorCol.coerceIn(0, cols - 1) until cols) line[c].reset(currentStyle)
                activeWrapped[cursorRow] = false
            }
            1 -> for (c in 0..cursorCol.coerceIn(0, cols - 1)) line[c].reset(currentStyle)
            2 -> {
                for (c in 0 until cols) line[c].reset(currentStyle)
                activeWrapped[cursorRow] = false
            }
        }
    }

    private fun deleteChars(count: Int) {
        val line = activeScreen[cursorRow]
        val start = cursorCol.coerceIn(0, cols - 1)
        val n = count.coerceAtMost(cols - start)
        for (c in start until cols - n) line[c].copyFrom(line[c + n])
        for (c in cols - n until cols) line[c].reset(currentStyle)
    }

    private fun insertChars(count: Int) {
        val line = activeScreen[cursorRow]
        val start = cursorCol.coerceIn(0, cols - 1)
        val n = count.coerceAtMost(cols - start)
        for (c in cols - 1 downTo start + n) line[c].copyFrom(line[c - n])
        for (c in start until start + n) line[c].reset(currentStyle)
    }

    private fun eraseChars(count: Int) {
        val line = activeScreen[cursorRow]
        val start = cursorCol.coerceIn(0, cols - 1)
        val end = (start + count).coerceAtMost(cols)
        for (c in start until end) line[c].reset(currentStyle)
    }

    private data class ResizeResult(
        val screen: Array<Array<TermCell>>,
        val wrapped: BooleanArray,
        val evicted: List<Pair<Array<TermCell>, Boolean>>
    )

    private fun resizeScreen(
        old: Array<Array<TermCell>>,
        oldWrapped: BooleanArray,
        oldRows: Int,
        oldCols: Int,
        newRows: Int,
        newCols: Int,
        curRow: Int
    ): ResizeResult {
        val next = createScreen(newRows, newCols)
        val nextWrapped = BooleanArray(newRows)
        val evicted = mutableListOf<Pair<Array<TermCell>, Boolean>>()
        val copyCols = minOf(oldCols, newCols)
        val preserveWrap = newCols == oldCols
        // If shrinking and cursor is below the new height, push only enough top rows into scrollback.
        val rowOffset = if (newRows < oldRows) {
            (curRow - newRows + 1).coerceIn(0, oldRows - newRows)
        } else {
            0
        }
        for (r in 0 until rowOffset) {
            val wrapped = if (preserveWrap) oldWrapped.getOrElse(r) { false } else false
            evicted.add(cloneLine(old[r]) to wrapped)
        }
        val copyRows = minOf(oldRows - rowOffset, newRows)
        for (r in 0 until copyRows) {
            val src = old[r + rowOffset]
            val dst = next[r]
            for (c in 0 until copyCols) {
                dst[c].copyFrom(src[c])
            }
            if (preserveWrap) {
                nextWrapped[r] = oldWrapped.getOrElse(r + rowOffset) { false }
            }
        }
        return ResizeResult(next, nextWrapped, evicted)
    }

    private data class ReflowResult(
        val scrollbackRows: List<Pair<Array<TermCell>, Boolean>>,
        val screen: Array<Array<TermCell>>,
        val wrapped: BooleanArray,
        val cursorRow: Int,
        val cursorCol: Int,
        val unloggedStartRow: Int,
        val newlyEvictedUnlogged: List<Pair<Array<TermCell>, Boolean>>
    )

    /**
     * Reflows logical lines across scrollback + primary screen when column count changes,
     * preserving soft-wrap flags and wide-character pairs so no-wrap mode never breaks
     * lines into hard wraps on font zoom or rotation.
     */
    private fun reflowPrimaryAndScrollback(newRows: Int, newCols: Int): ReflowResult {
        val sbList = ArrayList<Array<TermCell>>(scrollback.size)
        val sbWrap = ArrayList<Boolean>(scrollback.size)
        val lineIter = scrollback.iterator()
        val wrapIter = scrollbackWrapped.iterator()
        while (lineIter.hasNext()) {
            sbList.add(lineIter.next())
            sbWrap.add(if (wrapIter.hasNext()) wrapIter.next() else false)
        }
        val rawTotal = sbList.size + rows
        val rawLines = ArrayList<Array<TermCell>>(rawTotal)
        val rawWrapped = BooleanArray(rawTotal)
        for (i in sbList.indices) {
            rawLines.add(sbList[i])
            rawWrapped[i] = sbWrap[i]
        }
        for (r in 0 until rows) {
            rawLines.add(primaryScreen[r])
            rawWrapped[sbList.size + r] = primaryWrapped.getOrElse(r) { false }
        }

        val targetRawRow = (sbList.size + cursorRow).coerceIn(0, (rawTotal - 1).coerceAtLeast(0))
        val targetRawCol = cursorCol.coerceAtLeast(0)

        var lastContentRow = targetRawRow
        for (i in rawTotal - 1 downTo targetRawRow + 1) {
            val row = rawLines[i]
            if (row.any { it.width > 0 && it.char != " " }) {
                lastContentRow = i
                break
            }
        }

        val emitted = ArrayList<Pair<Array<TermCell>, Boolean>>(rawTotal)
        var mappedCursorRow = 0
        var mappedCursorCol = 0
        val firstUnloggedRaw = if (!usingAltScreen) {
            (sbList.size + unloggedStartRow).coerceIn(0, rawTotal)
        } else {
            rawTotal
        }
        var mappedUnloggedRow = -1

        var r = 0
        while (r <= lastContentRow && r < rawTotal) {
            if (mappedUnloggedRow == -1 && r >= firstUnloggedRaw) {
                mappedUnloggedRow = emitted.size
            }
            val group = ArrayList<Array<TermCell>>()
            val startR = r
            var cursorOffsetInGroup = -1
            while (true) {
                val curLine = rawLines[r]
                if (r == targetRawRow) {
                    cursorOffsetInGroup = group.sumOf { it.size } + targetRawCol
                }
                group.add(curLine)
                if (!rawWrapped[r] || r + 1 > lastContentRow || r + 1 >= rawTotal) break
                r++
            }

            val totalLen = group.sumOf { it.size }
            val flat = Array(totalLen) { TermCell() }
            var pos = 0
            for (chunk in group) {
                for (cell in chunk) {
                    flat[pos].copyFrom(cell)
                    pos++
                }
            }

            var lastUsed = totalLen - 1
            while (lastUsed >= 0 && flat[lastUsed].width == 1 && flat[lastUsed].char == " ") {
                lastUsed--
            }
            val effectiveEnd = if (cursorOffsetInGroup >= 0) {
                maxOf(lastUsed, cursorOffsetInGroup).coerceAtMost(totalLen - 1)
            } else {
                lastUsed
            }

            if (effectiveEnd < 0) {
                if (cursorOffsetInGroup >= 0) {
                    mappedCursorRow = emitted.size
                    mappedCursorCol = 0
                }
                emitted.add(createEmptyLine(newCols, TermStyle.DEFAULT) to false)
            } else {
                var outRow = createEmptyLine(newCols, TermStyle.DEFAULT)
                var outCol = 0
                var i = 0
                while (i <= effectiveEnd) {
                    val cell = flat[i]
                    if (cell.width == 0) {
                        i++
                        continue
                    }
                    val cw = cell.width.coerceAtLeast(1)
                    if (outCol + cw > newCols && outCol > 0) {
                        emitted.add(outRow to true)
                        outRow = createEmptyLine(newCols, TermStyle.DEFAULT)
                        outCol = 0
                    }
                    if (cursorOffsetInGroup in i until (i + cw)) {
                        mappedCursorRow = emitted.size
                        mappedCursorCol = outCol
                    }
                    outRow[outCol].copyFrom(cell)
                    if (cw == 2 && outCol + 1 < newCols) {
                        outRow[outCol + 1].char = ""
                        outRow[outCol + 1].width = 0
                        outRow[outCol + 1].style = cell.style
                    }
                    outCol += cw
                    i += cw
                }
                emitted.add(outRow to false)
            }
            r++
        }

        if (emitted.isEmpty()) {
            emitted.add(createEmptyLine(newCols, TermStyle.DEFAULT) to false)
        }

        if (mappedUnloggedRow == -1) {
            mappedUnloggedRow = emitted.size
        }

        val screenStart = (emitted.size - newRows).coerceAtLeast(0)
        val sbStart = (screenStart - maxScrollback).coerceAtLeast(0)
        val sbRows = if (screenStart > sbStart) emitted.subList(sbStart, screenStart).toList() else emptyList()
        val newlyEvictedUnlogged = if (!usingAltScreen && mappedUnloggedRow < screenStart) {
            emitted.subList(mappedUnloggedRow.coerceAtLeast(0), screenStart).toList()
        } else {
            emptyList()
        }
        val finalUnloggedStartRow = (mappedUnloggedRow - screenStart).coerceIn(0, newRows)

        val nextScreen = createScreen(newRows, newCols)
        val nextWrapped = BooleanArray(newRows)
        val copyCount = minOf(newRows, emitted.size - screenStart)
        for (i in 0 until copyCount) {
            val (rowArr, wrapFlag) = emitted[screenStart + i]
            nextScreen[i] = rowArr
            nextWrapped[i] = wrapFlag
        }
        val finalCursorRow = (mappedCursorRow - screenStart).coerceIn(0, newRows - 1)
        val finalCursorCol = mappedCursorCol.coerceIn(0, newCols - 1)
        return ReflowResult(
            scrollbackRows = sbRows,
            screen = nextScreen,
            wrapped = nextWrapped,
            cursorRow = finalCursorRow,
            cursorCol = finalCursorCol,
            unloggedStartRow = finalUnloggedStartRow,
            newlyEvictedUnlogged = newlyEvictedUnlogged
        )
    }

    private fun createScreen(r: Int, c: Int): Array<Array<TermCell>> =
        Array(r) { createEmptyLine(c, TermStyle.DEFAULT) }

    private fun createEmptyLine(c: Int, style: TermStyle): Array<TermCell> =
        Array(c) { TermCell(style = style) }

    private fun cloneLine(line: Array<TermCell>): Array<TermCell> =
        Array(line.size) { i -> TermCell(line[i].char, line[i].width, line[i].style) }

    private fun lineToRawText(line: Array<TermCell>): String {
        val sb = StringBuilder(line.size)
        for (cell in line) {
            if (cell.width > 0) sb.append(cell.char)
        }
        return sb.toString()
    }

    private fun lineToText(line: Array<TermCell>): String = lineToRawText(line).trimEnd()

    private fun emitLogRow(line: Array<TermCell>, wasWrapped: Boolean) {
        val callback = onLineCommitted ?: return
        if (wasWrapped) {
            pendingLogLine.append(lineToRawText(line))
            if (pendingLogLine.length >= MAX_PENDING_LOG_CHARS) {
                val chunk = pendingLogLine.toString()
                pendingLogLine.setLength(0)
                callback.invoke(chunk)
            }
        } else {
            if (pendingLogLine.isEmpty()) {
                callback.invoke(lineToText(line))
            } else {
                pendingLogLine.append(lineToRawText(line))
                val full = pendingLogLine.toString().trimEnd()
                pendingLogLine.setLength(0)
                callback.invoke(full)
            }
        }
    }

    private fun commitCompletedRowsUpTo(endRow: Int) {
        if (onLineCommitted == null || usingAltScreen || scrollTop != 0) return
        val safeEnd = endRow.coerceAtMost(rows - 1)
        var r = unloggedStartRow.coerceAtLeast(0)
        if (r > safeEnd) return
        while (r <= safeEnd) {
            emitLogRow(primaryScreen[r], primaryWrapped[r])
            r++
        }
        unloggedStartRow = safeEnd + 1
    }

    private fun flushPendingLogLineOnlyLocked() {
        val callback = onLineCommitted ?: return
        if (pendingLogLine.isEmpty()) return
        val full = pendingLogLine.toString().trimEnd()
        pendingLogLine.setLength(0)
        callback.invoke(full)
    }

    private fun flushPendingLogLineLocked() {
        val callback = onLineCommitted ?: return
        if (!usingAltScreen && scrollTop == 0) {
            val lastContentRow = primaryScreen.indexOfLast { row ->
                row.any { it.width > 0 && it.char != " " }
            }
            val start = unloggedStartRow.coerceAtLeast(0)
            if (lastContentRow >= start) {
                for (r in start..lastContentRow) {
                    emitLogRow(primaryScreen[r], primaryWrapped[r])
                }
                unloggedStartRow = (lastContentRow + 1).coerceAtMost(rows)
            }
        }
        if (pendingLogLine.isNotEmpty()) {
            val full = pendingLogLine.toString().trimEnd()
            pendingLogLine.setLength(0)
            callback.invoke(full)
        }
    }

    fun flushPendingLogLine() {
        synchronized(lock) {
            flushPendingLogLineLocked()
        }
    }

    fun clearPendingLogLine() {
        synchronized(lock) {
            pendingLogLine.setLength(0)
            unloggedStartRow = if (!usingAltScreen) cursorRow.coerceIn(0, rows) else 0
        }
    }

    fun getTailLines(maxLines: Int = 16): List<String> = synchronized(lock) {
        if (maxLines <= 0) return emptyList()
        val result = ArrayList<String>(maxLines)
        // Collect from active screen up to cursorRow (plus any non-empty rows below).
        val lastActiveRow = activeScreen.indexOfLast { row -> row.any { it.width > 0 && it.char != " " } }
        val screenEnd = maxOf(cursorRow, lastActiveRow).coerceIn(0, activeScreen.lastIndex)
        for (r in screenEnd downTo 0) {
            result.add(lineToText(activeScreen[r]))
            if (result.size >= maxLines) return@synchronized result.asReversed()
        }
        if (!usingAltScreen && result.size < maxLines) {
            for (i in scrollback.lastIndex downTo 0) {
                result.add(lineToText(scrollback[i]))
                if (result.size >= maxLines) break
            }
        }
        result.asReversed()
    }

    companion object {
        private const val MAX_PENDING_LOG_CHARS = 16_384

        /**
         * Returns terminal column width for a Unicode code point (East Asian CJK wide chars = 2).
         */
        fun charWidth(cp: Int): Int {
            if (cp == 0 || cp < 0x20 || cp in 0x7F..0x9F) return 0
            // Combining marks
            if (cp in 0x0300..0x036F || cp in 0x1AB0..0x1AFF || cp in 0x20D0..0x20FF) return 0
            // CJK Unified Ideographs, Hangul, Kana, Fullwidth Forms, common emoji blocks
            val isWide = cp in 0x1100..0x115F ||
                cp in 0x2E80..0x303E ||
                cp in 0x3040..0x33BF ||
                cp in 0x3400..0x4DBF ||
                cp in 0x4E00..0x9FFF ||
                cp in 0xA000..0xA4CF ||
                cp in 0xAC00..0xD7A3 ||
                cp in 0xF900..0xFAFF ||
                cp in 0xFE10..0xFE19 ||
                cp in 0xFE30..0xFE6F ||
                cp in 0xFF00..0xFF60 ||
                cp in 0xFFE0..0xFFE6 ||
                cp in 0x1F300..0x1FAFF ||
                cp in 0x20000..0x2FFFD
            return if (isWide) 2 else 1
        }

        /**
         * Searches [lines] (the exact rendered lines from a [TerminalSnapshot]) and returns matches
         * using exact display cell coordinates (lineIndex, colStart, columnSpan). Handles CJK
         * double-width cells, continuation cells (width == 0), surrogate pairs, and unwrapped lines.
         */
        fun searchInLines(lines: List<Array<TermCell>>, query: String): List<SearchMatch> {
            if (query.isEmpty()) return emptyList()
            val matches = mutableListOf<SearchMatch>()
            val sb = StringBuilder()
            val colStarts = ArrayList<Int>()
            val colEnds = ArrayList<Int>()
            for (lineIdx in lines.indices) {
                val row = lines[lineIdx]
                sb.setLength(0)
                colStarts.clear()
                colEnds.clear()
                var col = 0
                while (col < row.size) {
                    val cell = row[col]
                    val w = cell.width
                    if (w <= 0) {
                        col++
                        continue
                    }
                    val str = cell.char
                    if (str.isNotEmpty()) {
                        val endCol = col + w
                        for (i in str.indices) {
                            sb.append(str[i])
                            colStarts.add(col)
                            colEnds.add(endCol)
                        }
                    }
                    col += w
                }
                // Trim trailing ASCII spaces without shifting leading indices.
                var effectiveLen = sb.length
                while (effectiveLen > 0 && sb[effectiveLen - 1] == ' ') {
                    effectiveLen--
                }
                if (effectiveLen < query.length) continue
                val lineText = sb.substring(0, effectiveLen)
                var from = 0
                while (from <= effectiveLen - query.length) {
                    val found = lineText.indexOf(query, from, ignoreCase = true)
                    if (found < 0) break
                    val matchEndIdx = (found + query.length - 1).coerceAtMost(colEnds.lastIndex)
                    val colStart = colStarts[found]
                    val colEnd = colEnds[matchEndIdx]
                    matches.add(
                        SearchMatch(
                            lineIndex = lineIdx,
                            colStart = colStart,
                            length = (colEnd - colStart).coerceAtLeast(1)
                        )
                    )
                    from = found + query.length.coerceAtLeast(1)
                }
            }
            return matches
        }
    }
}
