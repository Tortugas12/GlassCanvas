package com.glasscanvas.app.engine

import com.glasscanvas.app.domain.model.BackgroundType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WallpaperTouchGuardTest {

    @Before
    fun setUp() {
        ForegroundOverlayTracker.resetForTest()
    }

    @Test
    fun `rejects touch when invisible, preview, or overlay active`() {
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = false,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = true,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = true,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1
            )
        )
    }

    @Test
    fun `enforces 150ms visibility settle window`() {
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 1_149L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1
            )
        )
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 1_150L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1
            )
        )
    }

    @Test
    fun `rejects multi-pointer touches`() {
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 2
            )
        )
    }

    @Test
    fun `rejects long presses exceeding 450ms and excess touch slop`() {
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTapUp(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                downTimeMs = 1_550L,
                upTimeMs = 2_000L,
                distancePx = 12f,
                touchSlopPx = 24f
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTapUp(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                downTimeMs = 1_549L,
                upTimeMs = 2_000L,
                distancePx = 12f,
                touchSlopPx = 24f
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTapUp(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                downTimeMs = 1_900L,
                upTimeMs = 2_000L,
                distancePx = 25f,
                touchSlopPx = 24f
            )
        )
    }

    @Test
    fun `continuous loop runs only for animated shaders or active ripple`() {
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.AURORA_SHADER, hasRipple = false))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.LIQUID_GLASS, hasRipple = false))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.MESH_GRADIENT, hasRipple = false))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.WEATHER_LIVE, hasRipple = false))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.PRISM_CAUSTICS, hasRipple = false))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.CYBER_TOPO, hasRipple = false))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.SILK_RIBBONS, hasRipple = false))
        assertFalse(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.OLED_PURE_BLACK, hasRipple = false))
        assertFalse(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.SOLID_COLOR, hasRipple = false))
        assertFalse(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.CUSTOM_IMAGE, hasRipple = false))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.OLED_PURE_BLACK, hasRipple = true))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.SOLID_COLOR, hasRipple = true))
        assertTrue(WallpaperTouchGuard.shouldRunContinuousLoop(BackgroundType.CUSTOM_IMAGE, hasRipple = true))
    }

    @Test
    fun `foreground overlay tracker reference counts safely without underflow`() {
        assertFalse(ForegroundOverlayTracker.hasActiveOverlay())
        ForegroundOverlayTracker.onOverlayStopped()
        assertFalse(ForegroundOverlayTracker.hasActiveOverlay())

        ForegroundOverlayTracker.onOverlayStarted()
        ForegroundOverlayTracker.onOverlayStarted()
        assertTrue(ForegroundOverlayTracker.hasActiveOverlay())

        ForegroundOverlayTracker.onOverlayStopped()
        assertTrue(ForegroundOverlayTracker.hasActiveOverlay())

        ForegroundOverlayTracker.onOverlayStopped()
        assertFalse(ForegroundOverlayTracker.hasActiveOverlay())
    }

    @Test
    fun `foreground overlay tracker token set deduplicates resume and clears immediately on pause`() {
        ForegroundOverlayTracker.onOverlayResumed(101)
        ForegroundOverlayTracker.onOverlayResumed(101)
        assertTrue(ForegroundOverlayTracker.hasActiveOverlay())

        ForegroundOverlayTracker.onOverlayPaused(101)
        assertFalse(ForegroundOverlayTracker.hasActiveOverlay())

        ForegroundOverlayTracker.onOverlayResumed(201)
        ForegroundOverlayTracker.onOverlayResumed(202)
        ForegroundOverlayTracker.onOverlayPaused(201)
        assertTrue(ForegroundOverlayTracker.hasActiveOverlay())
        ForegroundOverlayTracker.onOverlayPaused(202)
        assertFalse(ForegroundOverlayTracker.hasActiveOverlay())
    }

    @Test
    fun `calculateInSampleSize downsamples high-res and panoramic images safely`() {
        assertEquals(1, CanvasSceneRenderer.calculateInSampleSize(1080, 2400, 1080, 2400))
        assertEquals(2, CanvasSceneRenderer.calculateInSampleSize(8192, 6144, 1080, 2400))
        assertEquals(4, CanvasSceneRenderer.calculateInSampleSize(12000, 9000, 1080, 2400))
        assertEquals(4, CanvasSceneRenderer.calculateInSampleSize(12000, 1000, 1080, 2400))
    }
}
