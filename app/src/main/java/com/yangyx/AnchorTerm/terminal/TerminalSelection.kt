package com.yangyx.AnchorTerm.terminal

import kotlin.math.max
import kotlin.math.min

/**
 * Grid coordinate in the full terminal buffer (including scrollback lines).
 */
data class TermPos(val line: Int, val col: Int) : Comparable<TermPos> {
    override fun compareTo(other: TermPos): Int {
        val lineCmp = line.compareTo(other.line)
        return if (lineCmp != 0) lineCmp else col.compareTo(other.col)
    }
}

/**
 * Continuous character-level selection range inside a [TerminalSnapshot].
 * Endpoints may be ordered in either direction (user can drag backwards).
 */
data class TerminalSelection(
    val anchor: TermPos,
    val active: TermPos
) {
    val start: TermPos get() = if (anchor <= active) anchor else active
    val end: TermPos get() = if (anchor <= active) active else anchor

    /**
     * Returns true if the cell at ([line], [col]) lies inside this selection.
     * For wide characters (width == 2), [col] is the leading cell column.
     */
    fun contains(line: Int, col: Int, cellWidth: Int = 1): Boolean {
        val s = start
        val e = end
        if (line < s.line || line > e.line) return false
        val effectiveEndCol = col + (cellWidth.coerceAtLeast(1) - 1)
        if (s.line == e.line) {
            return effectiveEndCol >= s.col && col <= e.col
        }
        return when (line) {
            s.line -> effectiveEndCol >= s.col
            e.line -> col <= e.col
            else -> true
        }
    }

    /**
     * Returns the selected column range [fromCol, toColInclusive] for a given [line],
     * or null if [line] is outside the selection.
     */
    fun lineRange(line: Int, rowLength: Int): IntRange? {
        if (rowLength <= 0) return null
        val s = start
        val e = end
        if (line < s.line || line > e.line) return null
        val maxCol = rowLength - 1
        val fromCol = if (line == s.line) s.col.coerceIn(0, maxCol) else 0
        val toCol = if (line == e.line) e.col.coerceIn(0, maxCol) else maxCol
        return if (fromCol <= toCol) fromCol..toCol else null
    }

    fun clampedTo(snapshot: TerminalSnapshot): TerminalSelection? {
        if (snapshot.lines.isEmpty()) return null
        val maxLine = snapshot.lines.lastIndex
        val maxCol = max(snapshot.cols, snapshot.maxCols).coerceAtLeast(1) - 1
        val cAnchor = TermPos(anchor.line.coerceIn(0, maxLine), anchor.col.coerceIn(0, maxCol))
        val cActive = TermPos(active.line.coerceIn(0, maxLine), active.col.coerceIn(0, maxCol))
        return TerminalSelection(cAnchor, cActive)
    }

    fun extractText(snapshot: TerminalSnapshot): String {
        val s = start
        val e = end
        if (snapshot.lines.isEmpty()) return ""
        val firstLine = s.line.coerceIn(0, snapshot.lines.lastIndex)
        val lastLine = e.line.coerceIn(0, snapshot.lines.lastIndex)
        if (firstLine > lastLine) return ""

        val out = StringBuilder()
        for (lineIdx in firstLine..lastLine) {
            val row = snapshot.lines.getOrNull(lineIdx) ?: continue
            val range = lineRange(lineIdx, row.size) ?: continue
            val lineBuf = StringBuilder()
            var col = range.first
            // Include the leading cell if selection started on a wide-char continuation cell.
            if (col > 0 && row.getOrNull(col)?.width == 0) {
                col--
            }
            while (col <= range.last && col < row.size) {
                val cell = row[col]
                if (cell.width == 0) {
                    col++
                    continue
                }
                lineBuf.append(if (cell.char.isEmpty()) " " else cell.char)
                col += cell.width.coerceAtLeast(1)
            }
            out.append(lineBuf.toString().trimEnd())
            if (lineIdx < lastLine) out.append('\n')
        }
        return out.toString()
    }

    companion object {
        private fun isWordChar(ch: Char): Boolean =
            ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == '.' || ch == '/' || ch == ':'

        /**
         * Returns an initial selection spanning the token/word under ([line], [col]),
         * or a single cell if the user long-pressed on whitespace.
         */
        fun aroundWord(snapshot: TerminalSnapshot, line: Int, col: Int): TerminalSelection {
            if (snapshot.lines.isEmpty()) return TerminalSelection(TermPos(0, 0), TermPos(0, 0))
            val safeLine = line.coerceIn(0, snapshot.lines.lastIndex)
            val row = snapshot.lines[safeLine]
            if (row.isEmpty()) return TerminalSelection(TermPos(safeLine, 0), TermPos(safeLine, 0))
            var safeCol = col.coerceIn(0, row.lastIndex)
            if (row[safeCol].width == 0 && safeCol > 0) safeCol--

            val centerText = row[safeCol].char
            val centerIsWord = centerText.isNotEmpty() && centerText.all { isWordChar(it) }
            if (!centerIsWord) {
                val w = row[safeCol].width.coerceAtLeast(1)
                return TerminalSelection(
                    TermPos(safeLine, safeCol),
                    TermPos(safeLine, min(row.lastIndex, safeCol + w - 1))
                )
            }

            var left = safeCol
            while (left > 0) {
                val prevIdx = if (row[left - 1].width == 0 && left >= 2) left - 2 else left - 1
                val prevChar = row[prevIdx].char
                if (prevChar.isNotEmpty() && prevChar.all { isWordChar(it) }) {
                    left = prevIdx
                } else {
                    break
                }
            }
            var right = safeCol
            while (right < row.lastIndex) {
                val curWidth = row[right].width.coerceAtLeast(1)
                val nextIdx = right + curWidth
                if (nextIdx >= row.size) break
                val nextChar = row[nextIdx].char
                if (nextChar.isNotEmpty() && nextChar.all { isWordChar(it) }) {
                    right = nextIdx
                } else {
                    break
                }
            }
            val rightEnd = min(row.lastIndex, right + row[right].width.coerceAtLeast(1) - 1)
            return TerminalSelection(TermPos(safeLine, left), TermPos(safeLine, rightEnd))
        }

        /**
         * Selects all non-empty lines currently in the active visible screen area (or buffer tail).
         */
        fun activeScreen(snapshot: TerminalSnapshot): TerminalSelection? {
            if (snapshot.lines.isEmpty()) return null
            val startLine = snapshot.scrollbackCount.coerceIn(0, snapshot.lines.lastIndex)
            var lastNonEmpty = startLine
            var lastNonEmptyCol = 0
            for (i in startLine..snapshot.lines.lastIndex) {
                val row = snapshot.lines[i]
                var rowLast = -1
                for (c in row.indices.reversed()) {
                    val cell = row[c]
                    if (cell.width > 0 && cell.char.isNotBlank()) {
                        rowLast = c + cell.width - 1
                        break
                    }
                }
                if (rowLast >= 0) {
                    lastNonEmpty = i
                    lastNonEmptyCol = rowLast
                }
            }
            return TerminalSelection(
                anchor = TermPos(startLine, 0),
                active = TermPos(lastNonEmpty, lastNonEmptyCol)
            )
        }
    }
}
