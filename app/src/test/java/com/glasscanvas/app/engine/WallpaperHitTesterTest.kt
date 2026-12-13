package com.glasscanvas.app.engine

import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperHitTesterTest {

    @Test
    fun `higher zIndex wins when modules overlap`() {
        val bottom = ModuleInstance(
            id = "bottom",
            type = ModuleType.CLOCK,
            bounds = ModuleBounds(0.1f, 0.1f, 0.5f, 0.3f),
            zIndex = 1
        )
        val top = ModuleInstance(
            id = "top",
            type = ModuleType.WEATHER,
            bounds = ModuleBounds(0.2f, 0.15f, 0.5f, 0.3f),
            zIndex = 5
        )

        val hit = WallpaperHitTester.hitTest(
            x = 300f,
            y = 250f,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(bottom, top)
        )

        assertTrue(hit is WallpaperTapTarget.ModuleBody)
        assertEquals("top", hit?.module?.id)
    }

    @Test
    fun `media player sub hitboxes dispatch previous playPause and next`() {
        val media = ModuleInstance(
            id = "media",
            type = ModuleType.MEDIA_PLAYER,
            bounds = ModuleBounds(0.1f, 0.4f, 0.8f, 0.2f),
            zIndex = 2
        )
        val rect = media.bounds.toCanvasRect(1000f, 1000f)
        val boxes = WallpaperHitTester.mediaControlRects(rect)

        for ((expectedAction, box) in boxes) {
            val hit = WallpaperHitTester.hitTest(
                x = box.centerX,
                y = box.centerY,
                canvasW = 1000f,
                canvasH = 1000f,
                modules = listOf(media)
            )
            assertTrue(hit is WallpaperTapTarget.MediaControl)
            assertEquals(expectedAction, (hit as WallpaperTapTarget.MediaControl).action)
        }
    }

    @Test
    fun `quick dock hit test resolves exact slot and item`() {
        val items = listOf(
            DockItem("d1", "Phone", packageName = "com.example.phone"),
            DockItem("d2", "Browser", url = "https://example.com"),
            DockItem("d3", "Home", url = "http://homeassistant.local:8123")
        )
        val dock = ModuleInstance(
            id = "dock",
            type = ModuleType.QUICK_DOCK,
            bounds = ModuleBounds(0.05f, 0.8f, 0.9f, 0.12f),
            zIndex = 3,
            config = ModuleConfig(items = items)
        )
        val rect = dock.bounds.toCanvasRect(1000f, 1000f)
        val slots = WallpaperHitTester.dockSlotRects(rect, items.size)

        val hit = WallpaperHitTester.hitTest(
            x = slots[2].centerX,
            y = slots[2].centerY,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(dock)
        )

        assertTrue(hit is WallpaperTapTarget.DockSlot)
        val slotHit = hit as WallpaperTapTarget.DockSlot
        assertEquals(2, slotHit.slotIndex)
        assertEquals("d3", slotHit.item.id)
    }

    @Test
    fun `lock screen filter hides private modules from both render order and hit testing`() {
        val publicClock = ModuleInstance(
            id = "clock",
            type = ModuleType.CLOCK,
            bounds = ModuleBounds(0.1f, 0.1f, 0.8f, 0.2f),
            zIndex = 1,
            hideOnLockScreen = false
        )
        val privateNotifs = ModuleInstance(
            id = "notifs",
            type = ModuleType.NOTIFICATIONS,
            bounds = ModuleBounds(0.1f, 0.1f, 0.8f, 0.2f),
            zIndex = 10,
            hideOnLockScreen = true
        )
        val hiddenModule = ModuleInstance(
            id = "hidden",
            type = ModuleType.WEATHER,
            bounds = ModuleBounds(0.1f, 0.5f, 0.5f, 0.2f),
            zIndex = 2,
            visible = false
        )

        val visibleOnLock = WallpaperHitTester.filterVisibleModules(
            modules = listOf(publicClock, privateNotifs, hiddenModule),
            isLockScreen = true
        )
        assertEquals(listOf("clock"), visibleOnLock.map { it.id })

        val lockHit = WallpaperHitTester.hitTest(
            x = 400f,
            y = 180f,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(publicClock, privateNotifs),
            isLockScreen = true
        )
        assertEquals("clock", lockHit?.module?.id)

        val unlockedHit = WallpaperHitTester.hitTest(
            x = 400f,
            y = 180f,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(publicClock, privateNotifs),
            isLockScreen = false
        )
        assertEquals("notifs", unlockedHit?.module?.id)

        val missHidden = WallpaperHitTester.hitTest(
            x = 300f,
            y = 600f,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(hiddenModule),
            isLockScreen = false
        )
        assertNull(missHidden)
    }

    @Test
    fun `tapping media or dock card body outside buttons or slots resolves to ModuleBody`() {
        val media = ModuleInstance(
            id = "media",
            type = ModuleType.MEDIA_PLAYER,
            bounds = ModuleBounds(0.1f, 0.4f, 0.8f, 0.2f),
            zIndex = 2
        )
        val mediaBodyHit = WallpaperHitTester.hitTest(
            x = 150f,
            y = 430f,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(media)
        )
        assertTrue(mediaBodyHit is WallpaperTapTarget.ModuleBody)
        assertEquals("media", mediaBodyHit?.module?.id)

        val dock = ModuleInstance(
            id = "dock",
            type = ModuleType.QUICK_DOCK,
            bounds = ModuleBounds(0.05f, 0.8f, 0.9f, 0.12f),
            zIndex = 3,
            config = ModuleConfig(items = listOf(DockItem("d1", "Phone", packageName = "com.example.phone")))
        )
        val dockEdgeHit = WallpaperHitTester.hitTest(
            x = 55f,
            y = 805f,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(dock)
        )
        assertTrue(dockEdgeHit is WallpaperTapTarget.ModuleBody)
        assertEquals("dock", dockEdgeHit?.module?.id)
    }

    @Test
    fun `stray tap in outer corner of media control strip falls through to ModuleBody`() {
        val media = ModuleInstance(
            id = "media",
            type = ModuleType.MEDIA_PLAYER,
            bounds = ModuleBounds(0.1f, 0.4f, 0.8f, 0.2f),
            zIndex = 2
        )
        val rect = media.bounds.toCanvasRect(1000f, 1000f)
        // Top-left corner of the old 38% bottom-right control strip (34% width, 54% height)
        val strayX = rect.x + rect.width * 0.35f
        val strayY = rect.y + rect.height * 0.55f

        val hit = WallpaperHitTester.hitTest(
            x = strayX,
            y = strayY,
            canvasW = 1000f,
            canvasH = 1000f,
            modules = listOf(media)
        )

        assertTrue(hit is WallpaperTapTarget.ModuleBody)
        assertEquals("media", hit?.module?.id)
    }

    @Test
    fun `dockSlotRects centers partial last row horizontally for 3 items`() {
        val squareCard = com.glasscanvas.app.domain.layout.CanvasRect(100f, 100f, 300f, 300f)
        val slots = WallpaperHitTester.dockSlotRects(squareCard, itemCount = 3)
        assertEquals(3, slots.size)
        // First two items on top row, 3rd item centered on bottom row
        assertEquals(slots[0].y, slots[1].y, 0.01f)
        assertTrue(slots[2].y > slots[0].y)
        assertEquals(squareCard.centerX, slots[2].centerX, 0.5f)
    }
}
