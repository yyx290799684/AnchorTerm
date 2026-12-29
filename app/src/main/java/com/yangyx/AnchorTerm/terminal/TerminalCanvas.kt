package com.yangyx.AnchorTerm.terminal

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Transparent focusable View acting as the direct shell text editor for soft keyboards (including
 * Chinese/CJK IME composition via commitText) and hardware keys.
 */
class TerminalInputView(context: Context) : View(context) {
    var onCommitText: ((String) -> Unit)? = null
    var onSendBytes: ((ByteArray) -> Unit)? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = 0f
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val str = text?.toString()
                if (!str.isNullOrEmpty()) {
                    onCommitText?.invoke(str)
                }
                return true
            }

            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                // Wait for IME commitText so unfinished pinyin doesn't spam the live shell.
                return true
            }

            override fun finishComposingText(): Boolean = true

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                if (beforeLength > 0) {
                    val count = beforeLength.coerceAtMost(8)
                    val bytes = ByteArray(count) { TerminalKeyEncoder.BACKSPACE[0] }
                    onSendBytes?.invoke(bytes)
                }
                return true
            }

            override fun performEditorAction(editorAction: Int): Boolean {
                onSendBytes?.invoke(TerminalKeyEncoder.ENTER)
                return true
            }

            override fun sendKeyEvent(event: KeyEvent?): Boolean {
                if (event != null && handleKeyEvent(event)) {
                    return true
                }
                return super.sendKeyEvent(event)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && handleKeyEvent(event)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val encoded: ByteArray? = when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> TerminalKeyEncoder.ENTER
            KeyEvent.KEYCODE_DEL -> TerminalKeyEncoder.BACKSPACE
            KeyEvent.KEYCODE_FORWARD_DEL -> "\u001b[3~".toByteArray()
            KeyEvent.KEYCODE_TAB -> TerminalKeyEncoder.TAB
            KeyEvent.KEYCODE_ESCAPE -> TerminalKeyEncoder.ESC
            KeyEvent.KEYCODE_DPAD_UP -> TerminalKeyEncoder.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> TerminalKeyEncoder.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> TerminalKeyEncoder.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> TerminalKeyEncoder.RIGHT
            KeyEvent.KEYCODE_MOVE_HOME -> TerminalKeyEncoder.HOME
            KeyEvent.KEYCODE_MOVE_END -> TerminalKeyEncoder.END
            KeyEvent.KEYCODE_PAGE_UP -> TerminalKeyEncoder.PGUP
            KeyEvent.KEYCODE_PAGE_DOWN -> TerminalKeyEncoder.PGDN
            KeyEvent.KEYCODE_SPACE -> {
                onCommitText?.invoke(" ")
                return true
            }
            else -> {
                val unicode = event.unicodeChar
                if (unicode > 0) {
                    val str = String(Character.toChars(unicode))
                    onCommitText?.invoke(str)
                    return true
                }
                null
            }
        }
        if (encoded != null) {
            onSendBytes?.invoke(encoded)
            return true
        }
        return false
    }

    fun showSoftKeyboard() {
        requestFocus()
        post {
            val imm = context.getSystemService(InputMethodManager::class.java) ?: return@post
            imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun toggleSoftKeyboard() {
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return
        val imeVisible = ViewCompat.getRootWindowInsets(this)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (imeVisible) {
            imm.hideSoftInputFromWindow(windowToken, 0)
        } else {
            showSoftKeyboard()
        }
    }
}

@Composable
fun TerminalCanvasView(
    snapshot: TerminalSnapshot,
    colorScheme: TerminalColorScheme,
    fontSizeSp: Float,
    searchMatches: List<SearchMatch>,
    activeSearchIndex: Int,
    onFontSizeChange: (Float) -> Unit,
    onGridResized: (cols: Int, rows: Int) -> Unit,
    modifier: Modifier = Modifier,
    wordWrap: Boolean = true,
    ctrlSticky: Boolean = false,
    altSticky: Boolean = false,
    keyboardToggleSignal: Int = 0,
    highlightScheme: KeywordHighlightScheme? = null,
    selection: TerminalSelection? = null,
    selectionMode: Boolean = false,
    onSelectionChange: (TerminalSelection?) -> Unit = {},
    onSendInput: (ByteArray) -> Unit = {},
    onConsumeModifiers: () -> Unit = {}
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var liveFontSp by remember { mutableFloatStateOf(fontSizeSp) }
    var isPinching by remember { mutableStateOf(false) }
    var inputViewRef by remember { mutableStateOf<TerminalInputView?>(null) }

    val latestFontSizeChange by rememberUpdatedState(onFontSizeChange)
    val latestCtrl by rememberUpdatedState(ctrlSticky)
    val latestAlt by rememberUpdatedState(altSticky)
    val latestSendInput by rememberUpdatedState(onSendInput)
    val latestConsumeModifiers by rememberUpdatedState(onConsumeModifiers)
    val latestSelection by rememberUpdatedState(selection)
    val latestSelectionMode by rememberUpdatedState(selectionMode)
    val latestOnSelectionChange by rememberUpdatedState(onSelectionChange)
    val latestSnapshot by rememberUpdatedState(snapshot)

    // Keep local font size synced with persisted setting only when not actively pinching.
    LaunchedEffect(fontSizeSp, isPinching) {
        if (!isPinching && abs(liveFontSp - fontSizeSp) > 0.05f) {
            liveFontSp = fontSizeSp
        }
    }

    LaunchedEffect(keyboardToggleSignal) {
        if (keyboardToggleSignal > 0) {
            inputViewRef?.toggleSoftKeyboard()
        }
    }

    val monoTypeface = remember(context) {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    }

    val fontPx = with(density) { liveFontSp.sp.toPx() }
    val textPaint = remember(monoTypeface, fontPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoTypeface
            textSize = fontPx
            isSubpixelText = true
        }
    }
    val cellWidth = remember(textPaint, fontPx) {
        textPaint.measureText("M").coerceAtLeast(3f)
    }
    val lineHeight = remember(textPaint, fontPx) {
        val fm = textPaint.fontMetrics
        (fm.descent - fm.ascent + fm.leading + 3f).coerceAtLeast(fontPx * 1.25f)
    }
    val baselineOffset = remember(textPaint) { -textPaint.fontMetrics.ascent }

    val padPx = with(density) { 8.dp.toPx() }
    val latestCellWidth by rememberUpdatedState(cellWidth)
    val latestLineHeight by rememberUpdatedState(lineHeight)
    val latestPadPx by rememberUpdatedState(padPx)
    val latestLiveFontSp by rememberUpdatedState(liveFontSp)
    val latestGridResized by rememberUpdatedState(onGridResized)

    var hasSizedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(containerSize, cellWidth, lineHeight, isPinching) {
        if (isPinching) return@LaunchedEffect
        if (containerSize.width > 0 && containerSize.height > 0) {
            if (hasSizedOnce) {
                // Wait for keyboard open/close or rotation animations to settle before reflowing
                // the entire terminal buffer and sending SSH PTY window-change packets.
                delay(140L)
            }
            val cols = floor((containerSize.width - padPx * 2) / cellWidth).toInt().coerceIn(24, 320)
            val rows = floor((containerSize.height - padPx * 2) / lineHeight).toInt().coerceIn(8, 180)
            hasSizedOnce = true
            if (cols != latestSnapshot.cols || rows != latestSnapshot.rows) {
                latestGridResized(cols, rows)
            }
        }
    }

    val palette = remember(colorScheme) { buildXterm256Palette(colorScheme.ansi16) }
    val bgColorInt = remember(colorScheme) { colorScheme.background.toInt() }
    val fgColorInt = remember(colorScheme) { colorScheme.foreground.toInt() }
    val cursorColorInt = remember(colorScheme) { colorScheme.cursor.toInt() }
    val isLightBg = remember(colorScheme) {
        SecureCrtKeywordHighlighter.isLightColor(colorScheme.background)
    }
    val highlightCache = remember(highlightScheme, isLightBg) {
        object : LinkedHashMap<String, List<HighlightSpan>>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<HighlightSpan>>?): Boolean =
                size > 512
        }
    }

    val effectiveLineCount = remember(snapshot, selection) {
        if (selection != null) {
            snapshot.totalLines.coerceAtLeast(1)
        } else {
            val minLine = (snapshot.scrollbackCount + snapshot.cursorRow + 1)
                .coerceIn(1, snapshot.totalLines.coerceAtLeast(1))
            var last = snapshot.lines.lastIndex
            while (last >= minLine) {
                val row = snapshot.lines[last]
                if (row.any { it.width > 0 && it.char.isNotBlank() }) break
                last--
            }
            (last + 1).coerceAtLeast(minLine).coerceAtLeast(1)
        }
    }
    val contentHeightPx = (effectiveLineCount * lineHeight + padPx * 2).toInt()
    val totalHeightPx = contentHeightPx.coerceAtLeast(containerSize.height)
    val totalHeightDp = with(density) { totalHeightPx.toDp() }
    val contentCols = if (wordWrap) snapshot.cols else maxOf(snapshot.cols, snapshot.maxCols)
    val totalWidthPx = if (wordWrap) {
        containerSize.width.coerceAtLeast(1)
    } else {
        (contentCols * cellWidth + padPx * 2).toInt().coerceAtLeast(containerSize.width)
    }
    val totalWidthDp = with(density) { totalWidthPx.toDp() }

    // With reverseScrolling = true, value == 0 anchors synchronously to the bottom of the
    // terminal during EVERY frame of IME open/close animations with zero async flash.
    val verticalScroll = rememberScrollState(initial = 0)
    val horizontalScroll = rememberScrollState()

    // Reset horizontal offset when switching back to wrap mode.
    LaunchedEffect(wordWrap) {
        if (wordWrap && horizontalScroll.value > 0) {
            horizontalScroll.scrollTo(0)
        }
    }

    // Track whether the user is currently following the bottom of the terminal.
    val isAtBottom by remember(lineHeight) {
        derivedStateOf {
            verticalScroll.value <= (lineHeight * 2.5f).toInt()
        }
    }
    var followBottom by remember { mutableStateOf(true) }
    LaunchedEffect(isAtBottom, verticalScroll.isScrollInProgress) {
        if (verticalScroll.isScrollInProgress) {
            followBottom = isAtBottom
        }
    }

    // Preserve the reader's scrollback viewport line when new output arrives while scrolled up.
    var prevContentHeightPx by remember { mutableIntStateOf(contentHeightPx) }
    LaunchedEffect(contentHeightPx) {
        val delta = contentHeightPx - prevContentHeightPx
        prevContentHeightPx = contentHeightPx
        if (delta > 0 && !followBottom && !verticalScroll.isScrollInProgress && verticalScroll.value > 0) {
            verticalScroll.scrollTo((verticalScroll.value + delta).coerceIn(0, verticalScroll.maxValue))
        }
    }

    LaunchedEffect(activeSearchIndex, searchMatches, wordWrap) {
        val match = searchMatches.getOrNull(activeSearchIndex) ?: return@LaunchedEffect
        val desiredTop = (match.lineIndex * lineHeight - containerSize.height * 0.35f).toInt().coerceAtLeast(0)
        val targetScroll = (verticalScroll.maxValue - desiredTop).coerceIn(0, verticalScroll.maxValue)
        verticalScroll.animateScrollTo(targetScroll)
        if (!wordWrap) {
            val targetX = (match.colStart * cellWidth - containerSize.width * 0.25f).toInt().coerceAtLeast(0)
            horizontalScroll.animateScrollTo(targetX.coerceAtMost(horizontalScroll.maxValue))
        }
    }

    val matchesByLine = remember(searchMatches) {
        searchMatches.groupBy { it.lineIndex }
    }
    val activeMatch = searchMatches.getOrNull(activeSearchIndex)

    val bgCompose = remember(colorScheme) { Color(colorScheme.background) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgCompose)
            .onSizeChanged { containerSize = it }
    ) {
        // Non-scrolling transparent IME bridge anchored to the terminal viewport.
        AndroidView(
            factory = { ctx ->
                TerminalInputView(ctx).also { view ->
                    inputViewRef = view
                }
            },
            update = { view ->
                inputViewRef = view
                view.onCommitText = { text ->
                    val ctrl = latestCtrl
                    val alt = latestAlt
                    val encoded = TerminalKeyEncoder.encodeText(text, ctrlActive = ctrl, altActive = alt)
                    if (encoded.isNotEmpty()) {
                        latestSendInput(encoded)
                    }
                    if (ctrl || alt) {
                        latestConsumeModifiers()
                    }
                }
                view.onSendBytes = { bytes ->
                    val ctrl = latestCtrl
                    val alt = latestAlt
                    val payload = if (alt && bytes.isNotEmpty() && bytes[0] != 0x1B.toByte()) {
                        byteArrayOf(0x1B) + bytes
                    } else {
                        bytes
                    }
                    latestSendInput(payload)
                    if (ctrl || alt) {
                        latestConsumeModifiers()
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("terminal_shell_input")
        )

        val handleHitRadiusPx = with(density) { 28.dp.toPx() }
        val handleRadiusPx = with(density) { 9.dp.toPx() }
        val selectionOverlayColor = remember(colorScheme) {
            val base = colorScheme.selection.toInt()
            val alpha = ((base ushr 24) and 0xFF).coerceAtLeast(110)
            (alpha shl 24) or (0x38BDF8)
        }
        val handleColorInt = remember(colorScheme) { cursorColorInt }

        fun pointToTermPos(contentX: Float, contentY: Float): TermPos {
            val snap = latestSnapshot
            val p = latestPadPx
            val cw = latestCellWidth
            val lh = latestLineHeight
            val maxLine = (snap.lines.size - 1).coerceAtLeast(0)
            val maxCol = (maxOf(snap.cols, snap.maxCols) - 1).coerceAtLeast(0)
            val line = floor((contentY - p) / lh).toInt().coerceIn(0, maxLine)
            val col = floor((contentX - p) / cw).toInt().coerceIn(0, maxCol)
            return TermPos(line, col)
        }

        // Two-finger pinch-to-zoom font size & selection handle gesture layered outside scrollables.
        // Keyed on Unit so changing liveFontSp/cellWidth/lineHeight NEVER cancels the active pinch gesture.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        var pinchActive = false
                        var pinchStartSpan = 0f
                        var pinchStartFontSp = latestLiveFontSp
                        try {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val curSel = latestSelection
                            val isExplicitMode = latestSelectionMode
                            val scrollX = horizontalScroll.value.toFloat()
                            val scrollY = (verticalScroll.maxValue - verticalScroll.value).coerceAtLeast(0).toFloat()
                            val downContentX = down.position.x + scrollX
                            val downContentY = down.position.y + scrollY
                            val p = latestPadPx
                            val cw = latestCellWidth
                            val lh = latestLineHeight

                            // Check if pointer grabbed either selection handle (high priority over scroll).
                            var draggingHandle: String? = null
                            if (curSel != null) {
                                val s = curSel.start
                                val e = curSel.end
                                val startHx = p + s.col * cw
                                val startHy = p + (s.line + 1) * lh + handleRadiusPx * 0.8f
                                val endHx = p + (e.col + 1) * cw
                                val endHy = p + (e.line + 1) * lh + handleRadiusPx * 0.8f
                                val distStart = hypot(downContentX - startHx, downContentY - startHy)
                                val distEnd = hypot(downContentX - endHx, downContentY - endHy)
                                when {
                                    distStart <= handleHitRadiusPx && distStart <= distEnd -> draggingHandle = "start"
                                    distEnd <= handleHitRadiusPx -> draggingHandle = "end"
                                }
                            }

                            if (draggingHandle != null && curSel != null) {
                                val fixedAnchor = if (draggingHandle == "start") curSel.end else curSel.start
                                down.consume()
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val activeChange = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!activeChange.pressed) {
                                        activeChange.consume()
                                        break
                                    }
                                    val cx = activeChange.position.x + horizontalScroll.value.toFloat()
                                    val cy = activeChange.position.y + (verticalScroll.maxValue - verticalScroll.value).coerceAtLeast(0).toFloat()
                                    latestOnSelectionChange(TerminalSelection(fixedAnchor, pointToTermPos(cx, cy)))
                                    activeChange.consume()
                                }
                                return@awaitEachGesture
                            }

                            if (isExplicitMode) {
                                // Drag anywhere to select text while explicit Selection Mode is toggled on.
                                val startPos = pointToTermPos(downContentX, downContentY)
                                var moved = false
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.size >= 2) {
                                        val span = hypot(
                                            pressed[1].position.x - pressed[0].position.x,
                                            pressed[1].position.y - pressed[0].position.y
                                        )
                                        if (!pinchActive) {
                                            if (span > 12f) {
                                                pinchActive = true
                                                pinchStartSpan = span
                                                pinchStartFontSp = latestLiveFontSp
                                                isPinching = true
                                            }
                                        } else if (pinchStartSpan > 12f && span > 12f) {
                                            liveFontSp = (pinchStartFontSp * (span / pinchStartSpan)).coerceIn(5f, 24f)
                                        }
                                        event.changes.forEach { it.consume() }
                                        continue
                                    }
                                    if (pinchActive && pressed.size < 2) {
                                        val finalSize = liveFontSp
                                        pinchActive = false
                                        isPinching = false
                                        latestFontSizeChange(finalSize)
                                        event.changes.forEach { it.consume() }
                                        if (pressed.isEmpty()) break
                                        continue
                                    }
                                    val activeChange = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!activeChange.pressed) {
                                        if (!moved) {
                                            latestOnSelectionChange(TerminalSelection.aroundWord(latestSnapshot, startPos.line, startPos.col))
                                        }
                                        activeChange.consume()
                                        break
                                    }
                                    val dist = hypot(activeChange.position.x - down.position.x, activeChange.position.y - down.position.y)
                                    if (dist > 6f || moved) {
                                        moved = true
                                        val cx = activeChange.position.x + horizontalScroll.value.toFloat()
                                        val cy = activeChange.position.y + (verticalScroll.maxValue - verticalScroll.value).coerceAtLeast(0).toFloat()
                                        latestOnSelectionChange(TerminalSelection(startPos, pointToTermPos(cx, cy)))
                                    }
                                    activeChange.consume()
                                }
                                return@awaitEachGesture
                            }

                            // Normal mode: intercept 2-finger pinch on Initial pass before scrollables steal touch events.
                            var pinchJustEnded = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size >= 2) {
                                    val span = hypot(
                                        pressed[1].position.x - pressed[0].position.x,
                                        pressed[1].position.y - pressed[0].position.y
                                    )
                                    if (!pinchActive) {
                                        if (span > 12f) {
                                            pinchActive = true
                                            pinchStartSpan = span
                                            pinchStartFontSp = latestLiveFontSp
                                            isPinching = true
                                        }
                                    } else if (pinchStartSpan > 12f && span > 12f) {
                                        liveFontSp = (pinchStartFontSp * (span / pinchStartSpan)).coerceIn(5f, 24f)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    if (pinchActive) {
                                        val finalSize = liveFontSp
                                        pinchActive = false
                                        pinchJustEnded = true
                                        isPinching = false
                                        latestFontSizeChange(finalSize)
                                        event.changes.forEach { it.consume() }
                                    } else if (pinchJustEnded) {
                                        // Swallow trailing single-finger lift after pinch to prevent stray tap/flick.
                                        event.changes.forEach { it.consume() }
                                    }
                                    if (pressed.isEmpty()) break
                                }
                            }
                        } finally {
                            if (pinchActive) {
                                val finalSize = liveFontSp
                                isPinching = false
                                latestFontSizeChange(finalSize)
                            }
                        }
                    }
                }
        ) {
            val baseScrollModifier = Modifier
                .fillMaxSize()
                .verticalScroll(verticalScroll, reverseScrolling = true)
            val scrollModifier = if (!wordWrap) {
                baseScrollModifier.horizontalScroll(horizontalScroll)
            } else {
                baseScrollModifier
            }

            Box(
                modifier = scrollModifier.pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (latestSelection != null) {
                                latestOnSelectionChange(null)
                            } else {
                                inputViewRef?.showSoftKeyboard()
                            }
                        },
                        onLongPress = { offset ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val pos = pointToTermPos(offset.x, offset.y)
                            latestOnSelectionChange(TerminalSelection.aroundWord(latestSnapshot, pos.line, pos.col))
                        }
                    )
                }
            ) {
                Canvas(
                    modifier = Modifier
                        .width(totalWidthDp)
                        .height(totalHeightDp)
                ) {
                    val nativeCanvas = drawContext.canvas.nativeCanvas
                    val rectPaint = Paint()
                    val viewportHeight = if (containerSize.height > 0) containerSize.height.toFloat() else size.height
                    val scrollTop = (verticalScroll.maxValue - verticalScroll.value).coerceAtLeast(0)
                    val visibleStart = ((scrollTop - lineHeight) / lineHeight).toInt().coerceAtLeast(0)
                    val visibleEnd = ((scrollTop + viewportHeight + lineHeight) / lineHeight)
                        .toInt()
                        .coerceAtMost(snapshot.totalLines)

                    val viewportWidth = if (containerSize.width > 0) containerSize.width.toFloat() else size.width
                    val visColStart = if (wordWrap) {
                        0
                    } else {
                        ((horizontalScroll.value - cellWidth) / cellWidth).toInt().coerceAtLeast(0)
                    }
                    val visColEnd = if (wordWrap) {
                        Int.MAX_VALUE
                    } else {
                        ((horizontalScroll.value + viewportWidth + cellWidth * 2) / cellWidth).toInt()
                    }

                    for (lineIdx in visibleStart until visibleEnd) {
                        val rowCells = snapshot.lines.getOrNull(lineIdx) ?: continue
                        val yTop = padPx + lineIdx * lineHeight
                        val yBaseline = yTop + baselineOffset

                        val lineMatches = matchesByLine[lineIdx]
                        val lineHighlightSpans = if (highlightScheme != null) {
                            val rowKey = buildString(rowCells.size) {
                                for (c in rowCells) {
                                    if (c.width > 0) append(c.char.ifEmpty { " " })
                                }
                            }.trimEnd()
                            if (rowKey.isEmpty()) {
                                emptyList()
                            } else {
                                highlightCache.getOrPut(rowKey) {
                                    SecureCrtKeywordHighlighter.highlightRow(
                                        cells = rowCells,
                                        scheme = highlightScheme,
                                        lightBackground = isLightBg
                                    )
                                }
                            }
                        } else {
                            emptyList()
                        }
                        var spanIdx = 0

                        val maxColIdx = minOf(rowCells.size, visColEnd)
                        var col = visColStart.coerceAtMost(rowCells.size)
                        if (col > 0 && rowCells.getOrNull(col)?.width == 0) {
                            col--
                        }
                        while (col < maxColIdx) {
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

                            val x = padPx + col * cellWidth
                            val drawWidth = cell.width * cellWidth
                            val style = cell.style
                            var fgInt = resolveTerminalColor(style.fg, fgColorInt, palette)
                            var bgInt = resolveTerminalColor(style.bg, bgColorInt, palette)
                            var boldDraw = style.isBold
                            if (activeSpan != null && style.fg == TermStyle.DEFAULT_COLOR && !style.isInverse) {
                                fgInt = activeSpan.argbColor
                                if (activeSpan.isBold) boldDraw = true
                            }
                            if (style.isInverse) {
                                val tmp = fgInt; fgInt = bgInt; bgInt = tmp
                            }

                            val isSelected = selection?.contains(lineIdx, col, cell.width) == true
                            val isMatched = lineMatches?.any { col >= it.colStart && col < it.colStart + it.length } == true
                            val isActive = activeMatch != null &&
                                activeMatch.lineIndex == lineIdx &&
                                col >= activeMatch.colStart &&
                                col < activeMatch.colStart + activeMatch.length

                            if (isSelected) {
                                rectPaint.color = selectionOverlayColor
                                nativeCanvas.drawRect(x, yTop, x + drawWidth, yTop + lineHeight, rectPaint)
                            } else if (isActive) {
                                rectPaint.color = 0xFFF59E0B.toInt()
                                nativeCanvas.drawRect(x, yTop, x + drawWidth, yTop + lineHeight, rectPaint)
                                fgInt = 0xFF090E1A.toInt()
                            } else if (isMatched) {
                                rectPaint.color = 0x8838BDF8.toInt()
                                nativeCanvas.drawRect(x, yTop, x + drawWidth, yTop + lineHeight, rectPaint)
                            } else if (bgInt != bgColorInt) {
                                rectPaint.color = bgInt
                                nativeCanvas.drawRect(x, yTop, x + drawWidth, yTop + lineHeight, rectPaint)
                            }

                            if (cell.char != " " && cell.char.isNotEmpty()) {
                                textPaint.color = if (style.isDim) (fgInt and 0x00FFFFFF) or 0xAA000000.toInt() else fgInt
                                textPaint.isFakeBoldText = boldDraw
                                textPaint.textSkewX = if (style.isItalic) -0.2f else 0f
                                textPaint.isUnderlineText = style.isUnderline
                                textPaint.isStrikeThruText = style.isStrikethrough
                                nativeCanvas.drawText(cell.char, x, yBaseline, textPaint)
                            }
                            col += cell.width.coerceAtLeast(1)
                        }
                    }

                    // Draw cursor block on active screen row
                    if (snapshot.cursorVisible && selection == null) {
                        val cRow = (snapshot.scrollbackCount + snapshot.cursorRow).coerceIn(0, snapshot.totalLines)
                        val cCol = snapshot.cursorCol.coerceIn(0, (contentCols - 1).coerceAtLeast(0))
                        val cx = padPx + cCol * cellWidth
                        val cy = padPx + cRow * lineHeight
                        rectPaint.color = cursorColorInt
                        rectPaint.alpha = 200
                        nativeCanvas.drawRect(cx, cy + 2f, cx + cellWidth.coerceAtLeast(4f), cy + lineHeight - 2f, rectPaint)
                    }

                    // Draw start & end selection handles when text is selected.
                    selection?.clampedTo(snapshot)?.let { clampedSel ->
                        val s = clampedSel.start
                        val e = clampedSel.end
                        val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = handleColorInt
                        }
                        val barStroke = (cellWidth * 0.25f).coerceIn(2.5f, 5f)
                        val startX = padPx + s.col * cellWidth
                        val startTop = padPx + s.line * lineHeight
                        val startBottom = startTop + lineHeight
                        nativeCanvas.drawRect(startX - barStroke / 2f, startTop, startX + barStroke / 2f, startBottom, handlePaint)
                        nativeCanvas.drawCircle(startX, startBottom + handleRadiusPx * 0.85f, handleRadiusPx, handlePaint)

                        val endX = padPx + (e.col + 1) * cellWidth
                        val endTop = padPx + e.line * lineHeight
                        val endBottom = endTop + lineHeight
                        nativeCanvas.drawRect(endX - barStroke / 2f, endTop, endX + barStroke / 2f, endBottom, handlePaint)
                        nativeCanvas.drawCircle(endX, endBottom + handleRadiusPx * 0.85f, handleRadiusPx, handlePaint)
                    }
                }
            }
        }
    }
}

internal fun resolveTerminalColor(colorCode: Int, defaultArgb: Int, palette: IntArray): Int {
    return when {
        colorCode == TermStyle.DEFAULT_COLOR -> defaultArgb
        colorCode and TermStyle.TRUE_COLOR_FLAG != 0 -> (0xFF000000.toInt() or (colorCode and 0x00FFFFFF))
        colorCode in 0..255 -> palette[colorCode]
        else -> defaultArgb
    }
}

internal fun buildXterm256Palette(ansi16: LongArray): IntArray {
    val palette = IntArray(256)
    for (i in 0 until 16) palette[i] = ansi16[i].toInt()
    val steps = intArrayOf(0, 95, 135, 175, 215, 255)
    var idx = 16
    for (r in 0..5) {
        for (g in 0..5) {
            for (b in 0..5) {
                palette[idx++] = (0xFF shl 24) or (steps[r] shl 16) or (steps[g] shl 8) or steps[b]
            }
        }
    }
    for (gray in 0..23) {
        val v = 8 + gray * 10
        palette[232 + gray] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return palette
}
