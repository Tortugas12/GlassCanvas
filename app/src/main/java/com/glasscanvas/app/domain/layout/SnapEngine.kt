package com.glasscanvas.app.domain.layout

import kotlin.math.abs
import kotlin.math.round

data class CanvasRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height
    val centerX: Float get() = x + width / 2f
    val centerY: Float get() = y + height / 2f
}

data class SnapGuide(
    val isVertical: Boolean,
    val position: Float,
    val isMatchSize: Boolean = false
)

data class SnapResult(
    val rect: CanvasRect,
    val guides: List<SnapGuide>,
    val snappedX: Boolean,
    val snappedY: Boolean
)

enum class ResizeHandle {
    TOP_LEFT, TOP, TOP_RIGHT, RIGHT, BOTTOM_RIGHT, BOTTOM, BOTTOM_LEFT, LEFT
}

object SnapEngine {
    const val DEFAULT_THRESHOLD_PX = 18f
    const val DEFAULT_GUTTER_PX = 32f
    const val MIN_MODULE_SIZE_PX = 120f

    fun snapDrag(
        raw: CanvasRect,
        canvasW: Float,
        canvasH: Float,
        safeArea: CanvasRect,
        siblings: List<CanvasRect>,
        gridEnabled: Boolean,
        gridStepPx: Float,
        thresholdPx: Float = DEFAULT_THRESHOLD_PX,
        gutterPx: Float = DEFAULT_GUTTER_PX,
        magneticEnabled: Boolean = true
    ): SnapResult {
        var nx = raw.x
        var ny = raw.y
        val guides = mutableListOf<SnapGuide>()
        var snappedX = false
        var snappedY = false

        if (gridEnabled && gridStepPx > 1f) {
            nx = round(nx / gridStepPx) * gridStepPx
            ny = round(ny / gridStepPx) * gridStepPx
            snappedX = abs(nx - raw.x) > 0.01f
            snappedY = abs(ny - raw.y) > 0.01f
        } else if (magneticEnabled) {
            val xTargets = buildList {
                add(0f to 0f)
                add((canvasW - raw.width) / 2f to canvasW / 2f)
                add(canvasW - raw.width to canvasW)
                add(safeArea.x to safeArea.x)
                add(safeArea.centerX - raw.width / 2f to safeArea.centerX)
                add(safeArea.right - raw.width to safeArea.right)
                siblings.forEach { s ->
                    add(s.x to s.x)
                    add(s.right - raw.width to s.right)
                    add(s.centerX - raw.width / 2f to s.centerX)
                    add(s.right + gutterPx to s.right + gutterPx)
                    add(s.x - gutterPx - raw.width to s.x - gutterPx)
                }
            }
            val yTargets = buildList {
                add(0f to 0f)
                add((canvasH - raw.height) / 2f to canvasH / 2f)
                add(canvasH - raw.height to canvasH)
                add(safeArea.y to safeArea.y)
                add(safeArea.centerY - raw.height / 2f to safeArea.centerY)
                add(safeArea.bottom - raw.height to safeArea.bottom)
                siblings.forEach { s ->
                    add(s.y to s.y)
                    add(s.bottom - raw.height to s.bottom)
                    add(s.centerY - raw.height / 2f to s.centerY)
                    add(s.bottom + gutterPx to s.bottom + gutterPx)
                    add(s.y - gutterPx - raw.height to s.y - gutterPx)
                }
            }
            xTargets.minByOrNull { abs(it.first - nx) }?.let { best ->
                if (abs(best.first - nx) <= thresholdPx) {
                    nx = best.first
                    guides += SnapGuide(isVertical = true, position = best.second)
                    snappedX = true
                }
            }
            yTargets.minByOrNull { abs(it.first - ny) }?.let { best ->
                if (abs(best.first - ny) <= thresholdPx) {
                    ny = best.first
                    guides += SnapGuide(isVertical = false, position = best.second)
                    snappedY = true
                }
            }
        }

        val clampedX = nx.coerceIn(0f, (canvasW - raw.width).coerceAtLeast(0f))
        val clampedY = ny.coerceIn(0f, (canvasH - raw.height).coerceAtLeast(0f))
        return SnapResult(
            rect = raw.copy(x = clampedX, y = clampedY),
            guides = guides,
            snappedX = snappedX,
            snappedY = snappedY
        )
    }

    fun snapResize(
        original: CanvasRect,
        handle: ResizeHandle,
        dx: Float,
        dy: Float,
        canvasW: Float,
        canvasH: Float,
        safeArea: CanvasRect,
        siblings: List<CanvasRect>,
        gridEnabled: Boolean,
        gridStepPx: Float,
        thresholdPx: Float = DEFAULT_THRESHOLD_PX,
        minSizePx: Float = MIN_MODULE_SIZE_PX,
        magneticEnabled: Boolean = true
    ): SnapResult {
        var left = original.x
        var top = original.y
        var right = original.right
        var bottom = original.bottom

        when (handle) {
            ResizeHandle.TOP_LEFT -> { left += dx; top += dy }
            ResizeHandle.TOP -> { top += dy }
            ResizeHandle.TOP_RIGHT -> { right += dx; top += dy }
            ResizeHandle.RIGHT -> { right += dx }
            ResizeHandle.BOTTOM_RIGHT -> { right += dx; bottom += dy }
            ResizeHandle.BOTTOM -> { bottom += dy }
            ResizeHandle.BOTTOM_LEFT -> { left += dx; bottom += dy }
            ResizeHandle.LEFT -> { left += dx }
        }

        val guides = mutableListOf<SnapGuide>()
        var snappedX = false
        var snappedY = false

        val movesLeft = handle in setOf(ResizeHandle.TOP_LEFT, ResizeHandle.LEFT, ResizeHandle.BOTTOM_LEFT)
        val movesRight = handle in setOf(ResizeHandle.TOP_RIGHT, ResizeHandle.RIGHT, ResizeHandle.BOTTOM_RIGHT)
        val movesTop = handle in setOf(ResizeHandle.TOP_LEFT, ResizeHandle.TOP, ResizeHandle.TOP_RIGHT)
        val movesBottom = handle in setOf(ResizeHandle.BOTTOM_LEFT, ResizeHandle.BOTTOM, ResizeHandle.BOTTOM_RIGHT)

        if (gridEnabled && gridStepPx > 1f) {
            if (movesLeft) left = round(left / gridStepPx) * gridStepPx
            if (movesRight) right = round(right / gridStepPx) * gridStepPx
            if (movesTop) top = round(top / gridStepPx) * gridStepPx
            if (movesBottom) bottom = round(bottom / gridStepPx) * gridStepPx
        } else if (magneticEnabled) {
            val vEdges = buildList {
                add(0f); add(canvasW / 2f); add(canvasW)
                add(safeArea.x); add(safeArea.centerX); add(safeArea.right)
                siblings.forEach { add(it.x); add(it.centerX); add(it.right) }
            }
            val hEdges = buildList {
                add(0f); add(canvasH / 2f); add(canvasH)
                add(safeArea.y); add(safeArea.centerY); add(safeArea.bottom)
                siblings.forEach { add(it.y); add(it.centerY); add(it.bottom) }
            }
            if (movesLeft) {
                vEdges.minByOrNull { abs(it - left) }?.takeIf { abs(it - left) <= thresholdPx }?.let {
                    left = it; guides += SnapGuide(true, it); snappedX = true
                }
            }
            if (movesRight) {
                vEdges.minByOrNull { abs(it - right) }?.takeIf { abs(it - right) <= thresholdPx }?.let {
                    right = it; guides += SnapGuide(true, it); snappedX = true
                } ?: siblings.firstOrNull { abs((right - left) - it.width) <= thresholdPx }?.let { match ->
                    right = left + match.width; guides += SnapGuide(true, right, isMatchSize = true); snappedX = true
                }
            }
            if (movesTop) {
                hEdges.minByOrNull { abs(it - top) }?.takeIf { abs(it - top) <= thresholdPx }?.let {
                    top = it; guides += SnapGuide(false, it); snappedY = true
                }
            }
            if (movesBottom) {
                hEdges.minByOrNull { abs(it - bottom) }?.takeIf { abs(it - bottom) <= thresholdPx }?.let {
                    bottom = it; guides += SnapGuide(false, it); snappedY = true
                } ?: siblings.firstOrNull { abs((bottom - top) - it.height) <= thresholdPx }?.let { match ->
                    bottom = top + match.height; guides += SnapGuide(false, bottom, isMatchSize = true); snappedY = true
                }
            }
        }

        left = left.coerceIn(0f, (right - minSizePx).coerceAtLeast(0f))
        right = right.coerceIn((left + minSizePx).coerceAtMost(canvasW), canvasW)
        top = top.coerceIn(0f, (bottom - minSizePx).coerceAtLeast(0f))
        bottom = bottom.coerceIn((top + minSizePx).coerceAtMost(canvasH), canvasH)

        return SnapResult(
            rect = CanvasRect(left, top, right - left, bottom - top),
            guides = guides,
            snappedX = snappedX,
            snappedY = snappedY
        )
    }
}
