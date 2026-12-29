package com.yangyx.AnchorTerm.terminal

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Renders a selected region of a [TerminalSnapshot] to a crisp framed PNG image preserving
 * terminal theme colors, ANSI styling, bold/italic/underline, CJK wide glyphs, and SecureCRT
 * keyword highlighting, then shares it via [FileProvider] with zero storage permissions.
 */
object TerminalImageRenderer {
    private const val MAX_RENDER_LINES = 160
    internal const val MAX_BITMAP_PIXELS = 32_000_000L
    private const val FONT_PX = 28f
    private const val OUTER_PAD = 28f
    private const val CARD_PAD_X = 24f
    private const val CARD_PAD_Y = 20f
    private const val HEADER_HEIGHT = 56f
    private const val CARD_RADIUS = 20f
    private const val HEADER_GAP = 24f

    internal data class HeaderLayout(
        val drawTitle: String,
        val showAppName: Boolean
    )

    internal fun computeBitmapScale(rawWidth: Long, rawHeight: Long): Float {
        val pixels = rawWidth.coerceAtLeast(1L).toDouble() * rawHeight.coerceAtLeast(1L).toDouble()
        if (pixels <= MAX_BITMAP_PIXELS.toDouble()) return 1f
        return sqrt(MAX_BITMAP_PIXELS.toDouble() / pixels).toFloat().coerceIn(0.1f, 1f)
    }

    internal fun computeHeaderLayout(
        title: String,
        appName: String,
        availableWidth: Float,
        minGap: Float = HEADER_GAP,
        measureTitle: (String) -> Float,
        measureAppName: (String) -> Float
    ): HeaderLayout {
        val hasTitle = title.isNotBlank()
        val safeTitle = if (hasTitle) title else appName
        val safeApp = appName.trim()
        val safeAvail = availableWidth.coerceAtLeast(0f)
        val titleW = measureTitle(safeTitle)
        val appW = if (hasTitle && safeApp.isNotEmpty()) measureAppName(safeApp) else 0f
        if (hasTitle && safeApp.isNotEmpty() && appW > 0f && (titleW + minGap + appW) <= safeAvail) {
            return HeaderLayout(drawTitle = safeTitle, showAppName = true)
        }
        var drawTitle = safeTitle
        if (measureTitle(drawTitle) > safeAvail && drawTitle.isNotEmpty()) {
            var trimmed = drawTitle
            while (trimmed.length > 1 && measureTitle("$trimmed…") > safeAvail) {
                trimmed = trimmed.dropLast(1)
            }
            drawTitle = if (trimmed.length < safeTitle.length) "$trimmed…" else trimmed
        }
        return HeaderLayout(drawTitle = drawTitle, showAppName = false)
    }

    fun renderSelectionBitmap(
        context: Context,
        snapshot: TerminalSnapshot,
        selection: TerminalSelection,
        colorScheme: TerminalColorScheme,
        highlightScheme: KeywordHighlightScheme? = null,
        sessionTitle: String = "AnchorTerm"
    ): Bitmap {
        val monoTypeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
        val uiTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoTypeface
            textSize = FONT_PX
            isSubpixelText = true
        }
        val cellWidth = textPaint.measureText("M").coerceAtLeast(10f)
        val fm = textPaint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent + fm.leading + 6f).coerceAtLeast(FONT_PX * 1.32f)
        val baselineOffset = -fm.ascent

        val clamped = selection.clampedTo(snapshot) ?: return createFallbackBitmap(colorScheme)
        val startLine = clamped.start.line
        val rawEndLine = clamped.end.line
        val truncated = (rawEndLine - startLine + 1) > MAX_RENDER_LINES
        val endLine = if (truncated) startLine + MAX_RENDER_LINES - 1 else rawEndLine
        val isSingleLine = clamped.start.line == clamped.end.line

        // Compute tight horizontal column bounds for the selected region.
        var minCol = Int.MAX_VALUE
        var maxCol = 0
        for (lineIdx in startLine..endLine) {
            val row = snapshot.lines.getOrNull(lineIdx) ?: continue
            val range = clamped.lineRange(lineIdx, row.size) ?: continue
            var rowMin = range.first
            if (rowMin > 0 && row.getOrNull(rowMin)?.width == 0) rowMin--
            var rowLastNonBlank = -1
            var c = rowMin
            while (c <= range.last && c < row.size) {
                val cell = row[c]
                if (cell.width > 0 && cell.char.isNotBlank()) {
                    rowLastNonBlank = c + cell.width - 1
                }
                c += cell.width.coerceAtLeast(1)
            }
            if (isSingleLine) {
                minCol = min(minCol, rowMin)
                maxCol = max(maxCol, max(rowLastNonBlank, range.last))
            } else {
                minCol = 0
                if (rowLastNonBlank >= 0) {
                    maxCol = max(maxCol, rowLastNonBlank)
                }
            }
        }
        if (minCol == Int.MAX_VALUE) minCol = 0
        val colCount = (maxCol - minCol + 1).coerceAtLeast(16)
        val lineCount = (endLine - startLine + 1).coerceAtLeast(1) + if (truncated) 1 else 0

        val contentW = colCount * cellWidth
        val contentH = lineCount * lineHeight
        val rawWLong = ceil(OUTER_PAD * 2 + CARD_PAD_X * 2 + contentW).toLong().coerceAtLeast(320L)
        val rawHLong = ceil(OUTER_PAD * 2 + HEADER_HEIGHT + CARD_PAD_Y * 2 + contentH).toLong().coerceAtLeast(180L)
        val scale = computeBitmapScale(rawWLong, rawHLong)
        val rawW = rawWLong.toFloat()
        val rawH = rawHLong.toFloat()
        val outW = (rawWLong * scale).toInt().coerceAtLeast(320)
        val outH = (rawHLong * scale).toInt().coerceAtLeast(180)

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)

        val bgInt = colorScheme.background.toInt()
        val fgInt = colorScheme.foreground.toInt()
        val isLight = SecureCrtKeywordHighlighter.isLightColor(colorScheme.background)
        val frameBg = if (isLight) 0xFFE2E8F0.toInt() else 0xFF070B14.toInt()
        val headerBg = if (isLight) 0xFFF1F5F9.toInt() else mixColor(bgInt, 0xFFFFFFFF.toInt(), 0.06f)
        val borderColor = if (isLight) 0xFFCBD5E1.toInt() else mixColor(bgInt, 0xFFFFFFFF.toInt(), 0.14f)
        val palette = buildXterm256Palette(colorScheme.ansi16)

        // Outer backdrop
        canvas.drawColor(frameBg)

        val cardRect = RectF(OUTER_PAD, OUTER_PAD, rawW - OUTER_PAD, rawH - OUTER_PAD)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgInt }
        canvas.drawRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, cardPaint)

        // Clip inside rounded card
        canvas.save()
        val clipPath = android.graphics.Path().apply {
            addRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        // Window header bar
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = headerBg }
        canvas.drawRect(cardRect.left, cardRect.top, cardRect.right, cardRect.top + HEADER_HEIGHT, headerPaint)

        val dotY = cardRect.top + HEADER_HEIGHT / 2f
        val dotColors = intArrayOf(0xFFFF5F56.toInt(), 0xFFFFBD2E.toInt(), 0xFF27C93F.toInt())
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        dotColors.forEachIndexed { idx, c ->
            dotPaint.color = c
            canvas.drawCircle(cardRect.left + 26f + idx * 24f, dotY, 7f, dotPaint)
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = uiTypeface
            textSize = 20f
            color = if (isLight) 0xFF334155.toInt() else 0xFFCBD5E1.toInt()
        }
        val appNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = uiTypeface
            textSize = 18f
            color = if (isLight) 0xFF64748B.toInt() else 0xFF94A3B8.toInt()
        }
        val appName = context.getString(R.string.app_name)
        val titleLeft = cardRect.left + 108f
        val rightEdge = cardRect.right - CARD_PAD_X
        val headerLayout = computeHeaderLayout(
            title = sessionTitle,
            appName = appName,
            availableWidth = (rightEdge - titleLeft).coerceAtLeast(0f),
            measureTitle = { titlePaint.measureText(it) },
            measureAppName = { appNamePaint.measureText(it) }
        )
        canvas.drawText(headerLayout.drawTitle, titleLeft, dotY + 7f, titlePaint)
        if (headerLayout.showAppName) {
            val appW = appNamePaint.measureText(appName)
            canvas.drawText(appName, rightEdge - appW, dotY + 6.5f, appNamePaint)
        }

        val dividerPaint = Paint().apply {
            color = borderColor
            strokeWidth = 1.5f
        }
        canvas.drawLine(cardRect.left, cardRect.top + HEADER_HEIGHT, cardRect.right, cardRect.top + HEADER_HEIGHT, dividerPaint)

        // Render terminal lines
        val rectPaint = Paint()
        val textOriginX = cardRect.left + CARD_PAD_X
        val textOriginY = cardRect.top + HEADER_HEIGHT + CARD_PAD_Y

        for (offset in 0..(endLine - startLine)) {
            val lineIdx = startLine + offset
            val rowCells = snapshot.lines.getOrNull(lineIdx) ?: continue
            val range = clamped.lineRange(lineIdx, rowCells.size) ?: continue
            val yTop = textOriginY + offset * lineHeight
            val yBaseline = yTop + baselineOffset

            val lineHighlightSpans = if (highlightScheme != null) {
                SecureCrtKeywordHighlighter.highlightRow(
                    cells = rowCells,
                    scheme = highlightScheme,
                    lightBackground = isLight
                )
            } else {
                emptyList()
            }
            var spanIdx = 0
            var col = max(minCol, range.first)
            if (col > 0 && rowCells.getOrNull(col)?.width == 0) col--
            val colEnd = min(range.last, rowCells.size - 1)

            while (col <= colEnd) {
                val cell = rowCells[col]
                if (cell.width == 0) {
                    col++
                    continue
                }
                while (spanIdx < lineHighlightSpans.size && lineHighlightSpans[spanIdx].endCol <= col) {
                    spanIdx++
                }
                val activeSpan = lineHighlightSpans.getOrNull(spanIdx)
                    ?.takeIf { col >= it.startCol && col < it.endCol }

                val x = textOriginX + (col - minCol) * cellWidth
                val drawWidth = cell.width * cellWidth
                val style = cell.style
                var cellFg = resolveTerminalColor(style.fg, fgInt, palette)
                var cellBg = resolveTerminalColor(style.bg, bgInt, palette)
                var boldDraw = style.isBold
                if (activeSpan != null && style.fg == TermStyle.DEFAULT_COLOR && !style.isInverse) {
                    cellFg = activeSpan.argbColor
                    if (activeSpan.isBold) boldDraw = true
                }
                if (style.isInverse) {
                    val tmp = cellFg; cellFg = cellBg; cellBg = tmp
                }
                if (cellBg != bgInt) {
                    rectPaint.color = cellBg
                    canvas.drawRect(x, yTop, x + drawWidth, yTop + lineHeight, rectPaint)
                }
                if (cell.char != " " && cell.char.isNotEmpty()) {
                    textPaint.color = if (style.isDim) (cellFg and 0x00FFFFFF) or 0xAA000000.toInt() else cellFg
                    textPaint.isFakeBoldText = boldDraw
                    textPaint.textSkewX = if (style.isItalic) -0.2f else 0f
                    textPaint.isUnderlineText = style.isUnderline
                    textPaint.isStrikeThruText = style.isStrikethrough
                    canvas.drawText(cell.char, x, yBaseline, textPaint)
                }
                col += cell.width.coerceAtLeast(1)
            }
        }

        if (truncated) {
            val noteY = textOriginY + (endLine - startLine + 1) * lineHeight + baselineOffset
            textPaint.color = if (isLight) 0xFF64748B.toInt() else 0xFF94A3B8.toInt()
            textPaint.isFakeBoldText = false
            textPaint.textSkewX = 0f
            textPaint.isUnderlineText = false
            textPaint.isStrikeThruText = false
            canvas.drawText("… (truncated to $MAX_RENDER_LINES lines)", textOriginX, noteY, textPaint)
        }

        canvas.restore()

        // Outer border stroke
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor
            strokeWidth = 2f
        }
        canvas.drawRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, borderPaint)

        return bitmap
    }

    fun saveAndShareBitmap(context: Context, bitmap: Bitmap, title: String): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        // Clean up stale shared screenshots older than 24 hours.
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        dir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) f.delete() }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "terminal_$stamp.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun createFallbackBitmap(scheme: TerminalColorScheme): Bitmap {
        val bmp = Bitmap.createBitmap(320, 120, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(scheme.background.toInt())
        return bmp
    }

    private fun mixColor(a: Int, b: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val rr = (ar + (br - ar) * r).toInt().coerceIn(0, 255)
        val rg = (ag + (bg - ag) * r).toInt().coerceIn(0, 255)
        val rb = (ab + (bb - ab) * r).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (rr shl 16) or (rg shl 8) or rb
    }
}
