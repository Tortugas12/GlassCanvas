package com.glasscanvas.app.engine

import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import kotlin.math.min

enum class MediaControlAction {
    PREVIOUS,
    PLAY_PAUSE,
    NEXT
}

sealed interface WallpaperTapTarget {
    val module: ModuleInstance

    data class MediaControl(
        override val module: ModuleInstance,
        val action: MediaControlAction
    ) : WallpaperTapTarget

    data class DockSlot(
        override val module: ModuleInstance,
        val slotIndex: Int,
        val item: DockItem
    ) : WallpaperTapTarget

    data class DockOverflow(
        override val module: ModuleInstance,
        val startIndex: Int
    ) : WallpaperTapTarget

    data class ModuleBody(
        override val module: ModuleInstance
    ) : WallpaperTapTarget
}

data class DockGridLayout(
    val columns: Int,
    val rows: Int,
    val visibleItemCount: Int,
    val overflowCount: Int,
    val slotRects: List<CanvasRect>
)

object WallpaperHitTester {

    fun filterVisibleModules(
        modules: List<ModuleInstance>,
        isLockScreen: Boolean
    ): List<ModuleInstance> = modules
        .filter { module ->
            module.visible && (!isLockScreen || !module.hideOnLockScreen)
        }
        .sortedBy { it.zIndex }

    fun hitTest(
        x: Float,
        y: Float,
        canvasW: Float,
        canvasH: Float,
        modules: List<ModuleInstance>,
        isLockScreen: Boolean = false,
        density: Float = 1f
    ): WallpaperTapTarget? {
        if (canvasW <= 0f || canvasH <= 0f) return null
        val visibleOrdered = filterVisibleModules(modules, isLockScreen)
        val topHit = visibleOrdered.asReversed().firstOrNull { module ->
            val rect = module.bounds.toCanvasRect(canvasW, canvasH)
            x >= rect.x && x <= rect.right && y >= rect.y && y <= rect.bottom
        } ?: return null

        val rect = topHit.bounds.toCanvasRect(canvasW, canvasH)
        return when (topHit.type) {
            ModuleType.MEDIA_PLAYER -> {
                resolveMediaControl(x, y, rect)?.let { action ->
                    WallpaperTapTarget.MediaControl(topHit, action)
                } ?: WallpaperTapTarget.ModuleBody(topHit)
            }
            ModuleType.QUICK_DOCK, ModuleType.WEB_SHORTCUTS -> {
                resolveDockTarget(x, y, rect, topHit, density)
                    ?: WallpaperTapTarget.ModuleBody(topHit)
            }
            else -> WallpaperTapTarget.ModuleBody(topHit)
        }
    }

    fun mediaControlRects(rect: CanvasRect): Map<MediaControlAction, CanvasRect> {
        val controlsTop = rect.y + rect.height * 0.54f
        val controlsHeight = (rect.height * 0.38f).coerceAtLeast(1f)
        val controlsLeft = rect.x + rect.width * 0.34f
        val controlsWidth = (rect.width * 0.60f).coerceAtLeast(3f)
        val slotW = controlsWidth / 3f
        val radius = (min(slotW, controlsHeight) * 0.36f).coerceAtLeast(1f)
        val size = radius * 2f
        val cy = controlsTop + controlsHeight * 0.5f

        fun buttonBox(slotIndex: Int): CanvasRect {
            val cx = controlsLeft + slotW * (slotIndex + 0.5f)
            return CanvasRect(
                x = cx - radius,
                y = cy - radius,
                width = size,
                height = size
            )
        }

        return mapOf(
            MediaControlAction.PREVIOUS to buttonBox(0),
            MediaControlAction.PLAY_PAUSE to buttonBox(1),
            MediaControlAction.NEXT to buttonBox(2)
        )
    }

    fun computeDockGridLayout(
        rect: CanvasRect,
        itemCount: Int,
        requestedCols: Int = 0,
        requestedRows: Int = 0,
        density: Float = 1f,
        showLabels: Boolean = false
    ): DockGridLayout {
        if (itemCount <= 0) {
            return DockGridLayout(
                columns = 1,
                rows = 1,
                visibleItemCount = 0,
                overflowCount = 0,
                slotRects = emptyList()
            )
        }

        val safeDensity = density.coerceAtLeast(0.5f)
        val paddingX = rect.width * 0.04f
        val paddingY = rect.height * 0.10f
        val innerW = (rect.width - paddingX * 2f).coerceAtLeast(1f)
        val innerH = (rect.height - paddingY * 2f).coerceAtLeast(1f)

        val minCellW = 36f * safeDensity
        val minCellH = (if (showLabels) 46f else 36f) * safeDensity
        val maxFittingCols = (innerW / minCellW).toInt().coerceAtLeast(1)
        val maxFittingRows = (innerH / minCellH).toInt().coerceAtLeast(1)

        val cols = if (requestedCols > 0) {
            requestedCols.coerceIn(1, 8).coerceAtMost(maxFittingCols)
        } else {
            val maxAutoCols = min(itemCount, maxFittingCols.coerceAtMost(8)).coerceAtLeast(1)
            var bestCols = maxAutoCols
            var bestScore = Float.MAX_VALUE
            for (candidateCols in 1..maxAutoCols) {
                val candidateRows = ((itemCount + candidateCols - 1) / candidateCols)
                    .coerceAtMost(maxFittingRows)
                    .coerceAtLeast(1)
                val cw = innerW / candidateCols
                val ch = innerH / candidateRows
                val aspect = if (cw >= ch) cw / ch else ch / cw
                if (aspect < bestScore) {
                    bestScore = aspect
                    bestCols = candidateCols
                }
            }
            bestCols
        }

        val rows = if (requestedRows > 0) {
            requestedRows.coerceIn(1, 6).coerceAtMost(maxFittingRows)
        } else {
            ((itemCount + cols - 1) / cols)
                .coerceAtMost(maxFittingRows)
                .coerceAtLeast(1)
        }

        val capacity = (cols * rows).coerceAtLeast(1)
        val visibleItemCount: Int
        val overflowCount: Int
        if (itemCount <= capacity) {
            visibleItemCount = itemCount
            overflowCount = 0
        } else if (capacity == 1) {
            visibleItemCount = 0
            overflowCount = itemCount
        } else {
            visibleItemCount = capacity - 1
            overflowCount = itemCount - visibleItemCount
        }

        val totalSlots = visibleItemCount + if (overflowCount > 0) 1 else 0
        val cellW = innerW / cols
        val cellH = innerH / rows
        val lastRowIndex = (totalSlots - 1) / cols
        val lastRowCount = totalSlots - lastRowIndex * cols

        val slotRects = List(totalSlots) { index ->
            val col = index % cols
            val row = index / cols
            val isPartialLastRow = row == lastRowIndex && lastRowCount < cols
            val rowOffsetX = if (isPartialLastRow) {
                (cols - lastRowCount) * cellW * 0.5f
            } else {
                0f
            }
            CanvasRect(
                x = rect.x + paddingX + rowOffsetX + col * cellW,
                y = rect.y + paddingY + row * cellH,
                width = cellW,
                height = cellH
            )
        }

        return DockGridLayout(
            columns = cols,
            rows = rows,
            visibleItemCount = visibleItemCount,
            overflowCount = overflowCount,
            slotRects = slotRects
        )
    }

    fun dockSlotRects(rect: CanvasRect, itemCount: Int): List<CanvasRect> =
        computeDockGridLayout(
            rect = rect,
            itemCount = itemCount,
            requestedCols = 0,
            requestedRows = 0,
            density = 1f,
            showLabels = false
        ).slotRects

    private fun resolveMediaControl(x: Float, y: Float, rect: CanvasRect): MediaControlAction? {
        return mediaControlRects(rect).entries.firstOrNull { (_, box) ->
            x >= box.x && x <= box.right && y >= box.y && y <= box.bottom
        }?.key
    }

    private fun resolveDockTarget(
        x: Float,
        y: Float,
        rect: CanvasRect,
        module: ModuleInstance,
        density: Float
    ): WallpaperTapTarget? {
        val items = module.config.items
        if (items.isEmpty()) return null
        val layout = computeDockGridLayout(
            rect = rect,
            itemCount = items.size,
            requestedCols = module.config.dockColumns,
            requestedRows = module.config.dockRows,
            density = density,
            showLabels = module.config.showDockLabels
        )
        val index = layout.slotRects.indexOfFirst { box ->
            x >= box.x && x <= box.right && y >= box.y && y <= box.bottom
        }
        if (index < 0) return null
        return if (layout.overflowCount > 0 && index == layout.visibleItemCount) {
            WallpaperTapTarget.DockOverflow(module = module, startIndex = layout.visibleItemCount)
        } else if (index in items.indices) {
            WallpaperTapTarget.DockSlot(module = module, slotIndex = index, item = items[index])
        } else {
            null
        }
    }
}
