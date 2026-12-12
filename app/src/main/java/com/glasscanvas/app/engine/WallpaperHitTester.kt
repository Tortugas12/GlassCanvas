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

    data class ModuleBody(
        override val module: ModuleInstance
    ) : WallpaperTapTarget
}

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
        isLockScreen: Boolean = false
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
                resolveDockSlot(x, y, rect, topHit.config.items)?.let { (idx, item) ->
                    WallpaperTapTarget.DockSlot(topHit, idx, item)
                } ?: WallpaperTapTarget.ModuleBody(topHit)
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

    fun dockSlotRects(rect: CanvasRect, itemCount: Int): List<CanvasRect> {
        if (itemCount <= 0) return emptyList()
        val paddingX = rect.width * 0.04f
        val paddingY = rect.height * 0.10f
        val innerW = (rect.width - paddingX * 2f).coerceAtLeast(1f)
        val innerH = (rect.height - paddingY * 2f).coerceAtLeast(1f)
        val maxCols = itemCount.coerceAtMost(6)
        var bestCols = maxCols
        var bestScore = Float.MAX_VALUE
        for (candidateCols in 1..maxCols) {
            val candidateRows = ((itemCount + candidateCols - 1) / candidateCols).coerceAtLeast(1)
            val cw = innerW / candidateCols
            val ch = innerH / candidateRows
            val aspect = if (cw >= ch) cw / ch else ch / cw
            if (aspect < bestScore) {
                bestScore = aspect
                bestCols = candidateCols
            }
        }
        val cols = bestCols
        val rows = ((itemCount + cols - 1) / cols).coerceAtLeast(1)
        val cellW = innerW / cols
        val cellH = innerH / rows
        val remainder = itemCount % cols
        return List(itemCount) { index ->
            val col = index % cols
            val row = index / cols
            val isPartialLastRow = row == rows - 1 && remainder != 0
            val rowOffsetX = if (isPartialLastRow) {
                (cols - remainder) * cellW * 0.5f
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
    }

    private fun resolveMediaControl(x: Float, y: Float, rect: CanvasRect): MediaControlAction? {
        return mediaControlRects(rect).entries.firstOrNull { (_, box) ->
            x >= box.x && x <= box.right && y >= box.y && y <= box.bottom
        }?.key
    }

    private fun resolveDockSlot(
        x: Float,
        y: Float,
        rect: CanvasRect,
        items: List<DockItem>
    ): Pair<Int, DockItem>? {
        val slots = dockSlotRects(rect, items.size)
        val index = slots.indexOfFirst { box ->
            x >= box.x && x <= box.right && y >= box.y && y <= box.bottom
        }
        return if (index in items.indices) index to items[index] else null
    }
}
