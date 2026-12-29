package com.yangyx.AnchorTerm.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * Pure list-move helper used by both UI drag-and-drop and unit tests.
 */
fun <T> List<T>.moveItem(fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in indices || toIndex !in indices) return this
    val copy = toMutableList()
    val item = copy.removeAt(fromIndex)
    copy.add(toIndex, item)
    return copy
}

/**
 * Computes the target index for a vertical drag starting at [fromIndex] with total finger delta
 * [dragOffsetY] and measured item heights.
 */
fun computeVerticalTargetIndex(
    fromIndex: Int,
    dragOffsetY: Float,
    heightsPx: List<Float>,
    spacingPx: Float
): Int {
    if (fromIndex !in heightsPx.indices || heightsPx.size < 2) return fromIndex
    val fallback = heightsPx.filter { it > 0f }.average().takeIf { !it.isNaN() }?.toFloat() ?: 120f
    var target = fromIndex
    var remaining = dragOffsetY
    if (remaining > 0f) {
        while (target < heightsPx.lastIndex) {
            val nextH = heightsPx[target + 1].takeIf { it > 0f } ?: fallback
            val step = nextH + spacingPx
            if (remaining > step * 0.5f) {
                remaining -= step
                target += 1
            } else {
                break
            }
        }
    } else if (remaining < 0f) {
        while (target > 0) {
            val prevH = heightsPx[target - 1].takeIf { it > 0f } ?: fallback
            val step = prevH + spacingPx
            if (remaining < -step * 0.5f) {
                remaining += step
                target -= 1
            } else {
                break
            }
        }
    }
    return target
}

/**
 * Computes the vertical translation offset (in px) for a non-dragged sibling at [index]
 * while an item is dragged from [fromIndex] to [targetIndex].
 */
fun computeSiblingDisplacementY(
    index: Int,
    fromIndex: Int,
    targetIndex: Int,
    draggedHeightPx: Float,
    spacingPx: Float
): Float {
    if (fromIndex == targetIndex || index == fromIndex) return 0f
    val step = draggedHeightPx + spacingPx
    return when {
        fromIndex < targetIndex && index in (fromIndex + 1)..targetIndex -> -step
        fromIndex > targetIndex && index in targetIndex until fromIndex -> step
        else -> 0f
    }
}

/**
 * Legacy helper kept for step-wise swap math verification.
 */
fun computeVerticalSwap(
    currentIndex: Int,
    lastIndex: Int,
    dragOffsetY: Float,
    heightsPx: List<Float>,
    spacingPx: Float
): Pair<Int, Float>? {
    if (currentIndex !in 0..lastIndex) return null
    val fallback = heightsPx.filter { it > 0f }.average().takeIf { !it.isNaN() }?.toFloat() ?: 120f
    if (currentIndex < lastIndex) {
        val nextH = heightsPx.getOrNull(currentIndex + 1)?.takeIf { it > 0f } ?: fallback
        val step = nextH + spacingPx
        if (dragOffsetY > step * 0.52f) {
            return (currentIndex + 1) to (dragOffsetY - step)
        }
    }
    if (currentIndex > 0) {
        val prevH = heightsPx.getOrNull(currentIndex - 1)?.takeIf { it > 0f } ?: fallback
        val step = prevH + spacingPx
        if (dragOffsetY < -step * 0.52f) {
            return (currentIndex - 1) to (dragOffsetY + step)
        }
    }
    return null
}

/**
 * Manages live long-press vertical drag-and-drop reordering over a keyed list of items.
 * Keeps underlying list order stable during the drag and displaces siblings visually so
 * the active pointer gesture is never interrupted by composition reordering.
 */
class VerticalDragReorderController {
    var draggingScope by mutableStateOf<String?>(null)
        private set
    var draggingKey by mutableStateOf<String?>(null)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set
    var fromIndex by mutableIntStateOf(-1)
        private set
    var targetIndex by mutableIntStateOf(-1)
        private set
    private var initialOrder: List<String> = emptyList()
    private val itemHeights = mutableStateMapOf<String, Float>()

    fun isDragging(scope: String, key: String): Boolean =
        draggingScope == scope && draggingKey == key

    fun recordHeight(key: String, heightPx: Float) {
        if (heightPx > 0f) itemHeights[key] = heightPx
    }

    fun startDrag(scope: String, key: String, currentKeys: List<String>) {
        val idx = currentKeys.indexOf(key)
        if (currentKeys.size < 2 || idx < 0) return
        draggingScope = scope
        draggingKey = key
        dragOffsetY = 0f
        fromIndex = idx
        targetIndex = idx
        initialOrder = currentKeys
    }

    fun onDragBy(deltaY: Float, spacingPx: Float): Boolean {
        if (draggingKey == null || initialOrder.isEmpty()) return false
        dragOffsetY += deltaY
        val heights = initialOrder.map { itemHeights[it] ?: 0f }
        val newTarget = computeVerticalTargetIndex(fromIndex, dragOffsetY, heights, spacingPx)
        val changed = newTarget != targetIndex
        targetIndex = newTarget
        return changed
    }

    fun displacementFor(scope: String, key: String, spacingPx: Float): Float {
        if (draggingScope != scope || draggingKey == null) return 0f
        if (key == draggingKey) return dragOffsetY
        val idx = initialOrder.indexOf(key)
        if (idx < 0) return 0f
        val draggedH = itemHeights[draggingKey] ?: itemHeights.values.firstOrNull() ?: 120f
        return computeSiblingDisplacementY(idx, fromIndex, targetIndex, draggedH, spacingPx)
    }

    fun endDrag(onCommit: (List<String>) -> Unit) {
        val order = initialOrder
        val from = fromIndex
        val to = targetIndex
        val changed = draggingKey != null && from != to && from in order.indices && to in order.indices
        reset()
        if (changed) {
            onCommit(order.moveItem(from, to))
        }
    }

    fun cancelDrag() = reset()

    private fun reset() {
        draggingScope = null
        draggingKey = null
        dragOffsetY = 0f
        fromIndex = -1
        targetIndex = -1
        initialOrder = emptyList()
    }
}

@Composable
fun rememberVerticalDragReorderController(): VerticalDragReorderController =
    remember { VerticalDragReorderController() }

/**
 * Applies elevation, lift scale, zIndex, smooth sibling displacement, height tracking,
 * and long-press vertical drag handling. Uses [rememberUpdatedState] so the gesture
 * never cancels mid-drag.
 */
@Composable
fun Modifier.longPressVerticalDraggable(
    key: String,
    currentKeys: List<String>,
    controller: VerticalDragReorderController,
    enabled: Boolean,
    scope: String = "default",
    itemSpacing: Dp = 8.dp,
    onCommit: (List<String>) -> Unit
): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val spacingPx = with(density) { itemSpacing.toPx() }
    val active = controller.isDragging(scope, key)
    val latestKeys by rememberUpdatedState(currentKeys)
    val latestOnCommit by rememberUpdatedState(onCommit)
    val rawDisplacement = controller.displacementFor(scope, key, spacingPx)
    val animatedSiblingY by animateFloatAsState(
        targetValue = if (active) 0f else rawDisplacement,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.85f),
        label = "dragSiblingY"
    )

    return this
        .zIndex(if (active) 4f else 0f)
        .onSizeChanged { controller.recordHeight(key, it.height.toFloat()) }
        .graphicsLayer {
            if (active) {
                translationY = controller.dragOffsetY
                scaleX = 1.02f
                scaleY = 1.02f
                shadowElevation = 20f
            } else {
                translationY = animatedSiblingY
            }
        }
        .pointerInput(scope, key, enabled) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    controller.startDrag(scope, key, latestKeys)
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    val shifted = controller.onDragBy(dragAmount.y, spacingPx)
                    if (shifted) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                onDragEnd = {
                    controller.endDrag(latestOnCommit)
                },
                onDragCancel = {
                    controller.cancelDrag()
                }
            )
        }
}

/**
 * Manages live 2D long-press drag-and-drop reordering for grid/tile layouts within a group.
 * Keeps tile slots fixed during the drag and visually translates siblings so the drag gesture
 * never cancels when moving across rows or columns.
 */
class GridDragReorderController {
    var draggingGroup by mutableStateOf<String?>(null)
        private set
    var draggingKey by mutableStateOf<String?>(null)
        private set
    var dragOffsetX by mutableFloatStateOf(0f)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set
    var fromIndex by mutableIntStateOf(-1)
        private set
    var targetIndex by mutableIntStateOf(-1)
        private set
    private var activeColumns: Int = 2
    private var initialOrder: List<String> = emptyList()
    private val itemWidths = mutableStateMapOf<String, Float>()
    private val itemHeights = mutableStateMapOf<String, Float>()

    fun isDragging(group: String, key: String): Boolean =
        draggingGroup == group && draggingKey == key

    fun isGroupDragging(group: String): Boolean = draggingGroup == group

    fun isRowDragging(group: String, rowKeys: List<String>): Boolean =
        draggingGroup == group && draggingKey != null && draggingKey in rowKeys

    fun recordSize(key: String, widthPx: Float, heightPx: Float) {
        if (widthPx > 0f) itemWidths[key] = widthPx
        if (heightPx > 0f) itemHeights[key] = heightPx
    }

    fun startDrag(group: String, key: String, groupKeys: List<String>, columns: Int) {
        val idx = groupKeys.indexOf(key)
        if (groupKeys.size < 2 || idx < 0) return
        draggingGroup = group
        draggingKey = key
        dragOffsetX = 0f
        dragOffsetY = 0f
        fromIndex = idx
        targetIndex = idx
        activeColumns = columns.coerceAtLeast(1)
        initialOrder = groupKeys
    }

    fun onDragBy(deltaX: Float, deltaY: Float, columns: Int, hSpacingPx: Float, vSpacingPx: Float): Boolean {
        val key = draggingKey ?: return false
        val safeCols = columns.coerceAtLeast(1)
        activeColumns = safeCols
        dragOffsetX += deltaX
        dragOffsetY += deltaY
        val cellW = (itemWidths[key] ?: itemWidths.values.firstOrNull() ?: 260f) + hSpacingPx
        val cellH = (itemHeights[key] ?: itemHeights.values.firstOrNull() ?: 180f) + vSpacingPx
        val startRow = fromIndex / safeCols
        val startCol = fromIndex % safeCols
        val maxRow = initialOrder.lastIndex / safeCols
        val newRow = (startRow + (dragOffsetY / cellH).roundToInt()).coerceIn(0, maxRow)
        val newCol = (startCol + (dragOffsetX / cellW).roundToInt()).coerceIn(0, safeCols - 1)
        val newTarget = (newRow * safeCols + newCol).coerceIn(0, initialOrder.lastIndex)
        val changed = newTarget != targetIndex
        targetIndex = newTarget
        return changed
    }

    fun displacementFor(group: String, key: String, columns: Int, hSpacingPx: Float, vSpacingPx: Float): Pair<Float, Float> {
        if (draggingGroup != group || draggingKey == null) return 0f to 0f
        if (key == draggingKey) return dragOffsetX to dragOffsetY
        val idx = initialOrder.indexOf(key)
        if (idx < 0 || fromIndex == targetIndex) return 0f to 0f
        val newIdx = when {
            fromIndex < targetIndex && idx in (fromIndex + 1)..targetIndex -> idx - 1
            fromIndex > targetIndex && idx in targetIndex until fromIndex -> idx + 1
            else -> return 0f to 0f
        }
        val safeCols = columns.coerceAtLeast(1)
        val cellW = (itemWidths[draggingKey] ?: itemWidths.values.firstOrNull() ?: 260f) + hSpacingPx
        val cellH = (itemHeights[draggingKey] ?: itemHeights.values.firstOrNull() ?: 180f) + vSpacingPx
        val dx = ((newIdx % safeCols) - (idx % safeCols)) * cellW
        val dy = ((newIdx / safeCols) - (idx / safeCols)) * cellH
        return dx to dy
    }

    fun endDrag(onCommit: (List<String>) -> Unit) {
        val order = initialOrder
        val from = fromIndex
        val to = targetIndex
        val changed = draggingKey != null && from != to && from in order.indices && to in order.indices
        reset()
        if (changed) onCommit(order.moveItem(from, to))
    }

    fun cancelDrag() = reset()

    private fun reset() {
        draggingGroup = null
        draggingKey = null
        dragOffsetX = 0f
        dragOffsetY = 0f
        fromIndex = -1
        targetIndex = -1
        initialOrder = emptyList()
    }
}

@Composable
fun rememberGridDragReorderController(): GridDragReorderController =
    remember { GridDragReorderController() }
