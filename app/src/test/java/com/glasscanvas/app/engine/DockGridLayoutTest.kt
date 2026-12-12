package com.glasscanvas.app.engine

import com.glasscanvas.app.domain.layout.CanvasRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockGridLayoutTest {

    @Test
    fun `explicit columns and rows lay out exact grid without overflow when capacity fits`() {
        val rect = CanvasRect(x = 0f, y = 0f, width = 600f, height = 240f)
        val layout = WallpaperHitTester.computeDockGridLayout(
            rect = rect,
            itemCount = 8,
            requestedCols = 4,
            requestedRows = 2,
            density = 1f,
            showLabels = false
        )
        assertEquals(4, layout.columns)
        assertEquals(2, layout.rows)
        assertEquals(8, layout.visibleItemCount)
        assertEquals(0, layout.overflowCount)
        assertEquals(8, layout.slotRects.size)
    }

    @Test
    fun `small card auto-reduces requested columns to what fits`() {
        val narrowRect = CanvasRect(x = 0f, y = 0f, width = 130f, height = 120f)
        val layout = WallpaperHitTester.computeDockGridLayout(
            rect = narrowRect,
            itemCount = 8,
            requestedCols = 8,
            requestedRows = 1,
            density = 1f,
            showLabels = false
        )
        assertTrue(layout.columns < 8)
        assertTrue(layout.columns >= 1)
    }

    @Test
    fun `overflow reserves last slot for plus-N pill`() {
        val rect = CanvasRect(x = 0f, y = 0f, width = 400f, height = 100f)
        val layout = WallpaperHitTester.computeDockGridLayout(
            rect = rect,
            itemCount = 6,
            requestedCols = 3,
            requestedRows = 1,
            density = 1f,
            showLabels = false
        )
        assertEquals(3, layout.columns)
        assertEquals(1, layout.rows)
        assertEquals(2, layout.visibleItemCount)
        assertEquals(4, layout.overflowCount)
        assertEquals(3, layout.slotRects.size)
    }

    @Test
    fun `single-slot capacity puts all items into overflow`() {
        val tinyRect = CanvasRect(x = 0f, y = 0f, width = 60f, height = 60f)
        val layout = WallpaperHitTester.computeDockGridLayout(
            rect = tinyRect,
            itemCount = 4,
            requestedCols = 1,
            requestedRows = 1,
            density = 1f,
            showLabels = false
        )
        assertEquals(0, layout.visibleItemCount)
        assertEquals(4, layout.overflowCount)
        assertEquals(1, layout.slotRects.size)
    }

    @Test
    fun `partial last row is horizontally centered`() {
        val rect = CanvasRect(x = 100f, y = 50f, width = 600f, height = 240f)
        val layout = WallpaperHitTester.computeDockGridLayout(
            rect = rect,
            itemCount = 5,
            requestedCols = 3,
            requestedRows = 2,
            density = 1f,
            showLabels = false
        )
        assertEquals(5, layout.slotRects.size)
        val row2Slot0 = layout.slotRects[3]
        val row2Slot1 = layout.slotRects[4]
        val row2MidX = (row2Slot0.x + row2Slot1.right) / 2f
        val rectMidX = rect.x + rect.width / 2f
        assertEquals(rectMidX, row2MidX, 0.5f)
    }

    @Test
    fun `showDockLabels enforces taller per-row height floor`() {
        val rect = CanvasRect(x = 0f, y = 0f, width = 400f, height = 100f)
        val noLabels = WallpaperHitTester.computeDockGridLayout(
            rect = rect,
            itemCount = 6,
            requestedCols = 3,
            requestedRows = 2,
            density = 1f,
            showLabels = false
        )
        val withLabels = WallpaperHitTester.computeDockGridLayout(
            rect = rect,
            itemCount = 6,
            requestedCols = 3,
            requestedRows = 2,
            density = 1f,
            showLabels = true
        )
        assertEquals(2, noLabels.rows)
        assertEquals(1, withLabels.rows)
    }
}
