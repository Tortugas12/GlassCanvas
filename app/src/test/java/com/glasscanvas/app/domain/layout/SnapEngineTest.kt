package com.glasscanvas.app.domain.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapEngineTest {
    private val canvasW = 1080f
    private val canvasH = 2400f
    private val safeArea = CanvasRect(x = 48f, y = 120f, width = 984f, height = 2160f)

    @Test
    fun snapDrag_snapsToSafeAreaLeftAndTop() {
        val raw = CanvasRect(x = 58f, y = 130f, width = 300f, height = 200f)
        val result = SnapEngine.snapDrag(
            raw = raw,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = emptyList(),
            gridEnabled = false,
            gridStepPx = 24f
        )

        assertTrue(result.snappedX)
        assertTrue(result.snappedY)
        assertEquals(safeArea.x, result.rect.x, 0.01f)
        assertEquals(safeArea.y, result.rect.y, 0.01f)
        assertEquals(2, result.guides.size)
    }

    @Test
    fun snapDrag_snapsToSiblingEdgeCenterAndGutter() {
        val sibling = CanvasRect(x = 100f, y = 300f, width = 400f, height = 200f)
        // Sibling right + default gutter (32f) = 532f; test near 540f
        val raw = CanvasRect(x = 540f, y = 308f, width = 300f, height = 200f)
        val result = SnapEngine.snapDrag(
            raw = raw,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = listOf(sibling),
            gridEnabled = false,
            gridStepPx = 24f
        )

        assertTrue(result.snappedX)
        assertTrue(result.snappedY)
        assertEquals(sibling.right + SnapEngine.DEFAULT_GUTTER_PX, result.rect.x, 0.01f)
        assertEquals(sibling.y, result.rect.y, 0.01f)
    }

    @Test
    fun snapDrag_snapsToSiblingHorizontalCenter() {
        val sibling = CanvasRect(x = 200f, y = 300f, width = 400f, height = 200f) // centerX = 400
        // Width 200 -> centered at 400 means x = 300. Put raw.x = 310 (within 18px).
        val raw = CanvasRect(x = 310f, y = 700f, width = 200f, height = 160f)
        val result = SnapEngine.snapDrag(
            raw = raw,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = listOf(sibling),
            gridEnabled = false,
            gridStepPx = 24f
        )

        assertTrue(result.snappedX)
        assertFalse(result.snappedY)
        assertEquals(300f, result.rect.x, 0.01f)
    }

    @Test
    fun snapDrag_gridModeSnapsToGridStep() {
        val raw = CanvasRect(x = 115f, y = 262f, width = 300f, height = 200f)
        val result = SnapEngine.snapDrag(
            raw = raw,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = emptyList(),
            gridEnabled = true,
            gridStepPx = 40f
        )

        assertEquals(120f, result.rect.x, 0.01f)
        assertEquals(280f, result.rect.y, 0.01f)
        assertTrue(result.snappedX)
        assertTrue(result.snappedY)
    }

    @Test
    fun snapDrag_clampsOutOfBoundsCoordinates() {
        val raw = CanvasRect(x = -80f, y = 2350f, width = 300f, height = 200f)
        val result = SnapEngine.snapDrag(
            raw = raw,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = emptyList(),
            gridEnabled = false,
            gridStepPx = 24f
        )

        assertEquals(0f, result.rect.x, 0.01f)
        assertEquals(canvasH - 200f, result.rect.y, 0.01f)
    }

    @Test
    fun snapResize_matchesSiblingWidthAndHeight() {
        val sibling = CanvasRect(x = 80f, y = 200f, width = 360f, height = 220f)
        val original = CanvasRect(x = 500f, y = 600f, width = 300f, height = 180f)
        // Dragging bottom-right by (+68, +32) gives width 368 (within 18px of 360) and height 212 (within 18px of 220)
        val result = SnapEngine.snapResize(
            original = original,
            handle = ResizeHandle.BOTTOM_RIGHT,
            dx = 68f,
            dy = 32f,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = listOf(sibling),
            gridEnabled = false,
            gridStepPx = 24f
        )

        assertTrue(result.snappedX)
        assertTrue(result.snappedY)
        assertEquals(sibling.width, result.rect.width, 0.01f)
        assertEquals(sibling.height, result.rect.height, 0.01f)
        assertTrue(result.guides.any { it.isVertical && it.isMatchSize })
        assertTrue(result.guides.any { !it.isVertical && it.isMatchSize })
    }

    @Test
    fun snapResize_enforcesMinimumModuleSize() {
        val original = CanvasRect(x = 200f, y = 200f, width = 200f, height = 200f)
        val result = SnapEngine.snapResize(
            original = original,
            handle = ResizeHandle.BOTTOM_RIGHT,
            dx = -190f,
            dy = -190f,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = emptyList(),
            gridEnabled = false,
            gridStepPx = 24f
        )

        assertEquals(SnapEngine.MIN_MODULE_SIZE_PX, result.rect.width, 0.01f)
        assertEquals(SnapEngine.MIN_MODULE_SIZE_PX, result.rect.height, 0.01f)
    }

    @Test
    fun snapDrag_freeformWhenGridAndMagneticDisabledProducesNoGuides() {
        val sibling = CanvasRect(x = 100f, y = 300f, width = 400f, height = 200f)
        // Within magnetic threshold of safeArea.x (48) and sibling.y (300)
        val raw = CanvasRect(x = 56f, y = 308f, width = 300f, height = 200f)
        val result = SnapEngine.snapDrag(
            raw = raw,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = listOf(sibling),
            gridEnabled = false,
            gridStepPx = 24f,
            magneticEnabled = false
        )

        assertFalse(result.snappedX)
        assertFalse(result.snappedY)
        assertTrue(result.guides.isEmpty())
        assertEquals(56f, result.rect.x, 0.01f)
        assertEquals(308f, result.rect.y, 0.01f)
    }

    @Test
    fun snapResize_freeformWhenGridAndMagneticDisabledProducesNoGuides() {
        val sibling = CanvasRect(x = 80f, y = 200f, width = 360f, height = 220f)
        val original = CanvasRect(x = 500f, y = 600f, width = 300f, height = 180f)
        val result = SnapEngine.snapResize(
            original = original,
            handle = ResizeHandle.BOTTOM_RIGHT,
            dx = 68f,
            dy = 32f,
            canvasW = canvasW,
            canvasH = canvasH,
            safeArea = safeArea,
            siblings = listOf(sibling),
            gridEnabled = false,
            gridStepPx = 24f,
            magneticEnabled = false
        )

        assertFalse(result.snappedX)
        assertFalse(result.snappedY)
        assertTrue(result.guides.isEmpty())
        assertEquals(368f, result.rect.width, 0.01f)
        assertEquals(212f, result.rect.height, 0.01f)
    }
}
