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
    fun `enforces 200ms visibility settle window`() {
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 1_199L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1
            )
        )
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 1_200L,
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
    fun `calculateInSampleSize downsamples high-res and panoramic images safely`() {
        assertEquals(1, CanvasSceneRenderer.calculateInSampleSize(1080, 2400, 1080, 2400))
        assertEquals(2, CanvasSceneRenderer.calculateInSampleSize(8192, 6144, 1080, 2400))
        assertEquals(4, CanvasSceneRenderer.calculateInSampleSize(12000, 9000, 1080, 2400))
        assertEquals(4, CanvasSceneRenderer.calculateInSampleSize(12000, 1000, 1080, 2400))
    }

    @Test
    fun `isZoomBlocking blocks active zoom above 0_15 and 200ms post-zoom settle window`() {
        assertFalse(WallpaperTouchGuard.isZoomBlocking(currentZoom = 0f, nowUptimeMs = 2_000L, lastZoomActiveUptimeMs = 0L))
        assertFalse(WallpaperTouchGuard.isZoomBlocking(currentZoom = 0.10f, nowUptimeMs = 2_000L, lastZoomActiveUptimeMs = 0L))
        assertFalse(WallpaperTouchGuard.isZoomBlocking(currentZoom = 0.15f, nowUptimeMs = 2_000L, lastZoomActiveUptimeMs = 0L))
        assertTrue(WallpaperTouchGuard.isZoomBlocking(currentZoom = 0.20f, nowUptimeMs = 2_000L, lastZoomActiveUptimeMs = 0L))
        assertTrue(WallpaperTouchGuard.isZoomBlocking(currentZoom = 0f, nowUptimeMs = 2_199L, lastZoomActiveUptimeMs = 2_000L))
        assertFalse(WallpaperTouchGuard.isZoomBlocking(currentZoom = 0f, nowUptimeMs = 2_200L, lastZoomActiveUptimeMs = 2_000L))

        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                currentZoom = 0.10f,
                lastZoomActiveUptimeMs = 0L
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                currentZoom = 0.20f,
                lastZoomActiveUptimeMs = 0L
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_150L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                currentZoom = 0f,
                lastZoomActiveUptimeMs = 2_000L
            )
        )
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_200L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                currentZoom = 0f,
                lastZoomActiveUptimeMs = 2_000L
            )
        )
    }

    @Test
    fun `isScrollSettling blocks for 120ms after offset change`() {
        assertFalse(WallpaperTouchGuard.isScrollSettling(nowUptimeMs = 2_000L, lastOffsetChangedUptimeMs = 0L))
        assertTrue(WallpaperTouchGuard.isScrollSettling(nowUptimeMs = 2_119L, lastOffsetChangedUptimeMs = 2_000L))
        assertFalse(WallpaperTouchGuard.isScrollSettling(nowUptimeMs = 2_120L, lastOffsetChangedUptimeMs = 2_000L))

        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_100L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                lastOffsetChangedUptimeMs = 2_000L
            )
        )
    }

    @Test
    fun `rejects touch and tap-up when blocked by home guard`() {
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 2_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                isBlockedByHomeGuard = true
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
                distancePx = 4f,
                touchSlopPx = 24f,
                isBlockedByHomeGuard = true
            )
        )
    }

    @Test
    fun `continuous loop pauses immediately when overlay or launch is pending`() {
        assertFalse(
            WallpaperTouchGuard.shouldRunContinuousLoop(
                bgType = BackgroundType.AURORA_SHADER,
                hasRipple = true,
                isOverlayOrLaunchPending = true
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldRunContinuousLoop(
                bgType = BackgroundType.OLED_PURE_BLACK,
                hasRipple = true,
                isOverlayOrLaunchPending = true
            )
        )
    }

    @Test
    fun `foreground overlay tracker pending launch auto-expires and close settle window enforces 150ms`() {
        var listenerCalls = 0
        val listener: () -> Unit = { listenerCalls++ }
        ForegroundOverlayTracker.addListener(listener)

        ForegroundOverlayTracker.markLaunchPending(nowUptimeMs = 5_000L)
        assertTrue(ForegroundOverlayTracker.isOverlayOrLaunchPending(nowUptimeMs = 5_000L))
        assertTrue(ForegroundOverlayTracker.isOverlayOrLaunchPending(nowUptimeMs = 6_199L))
        assertFalse(ForegroundOverlayTracker.isOverlayOrLaunchPending(nowUptimeMs = 6_200L))

        // onOverlayStarted clears pending and activates overlay
        ForegroundOverlayTracker.markLaunchPending(nowUptimeMs = 7_000L)
        ForegroundOverlayTracker.onOverlayStarted()
        assertTrue(ForegroundOverlayTracker.hasActiveOverlay())
        assertTrue(ForegroundOverlayTracker.isOverlayOrLaunchPending(nowUptimeMs = 9_000L))

        // onOverlayStopped records close settle window (150ms)
        ForegroundOverlayTracker.onOverlayStopped(nowUptimeMs = 10_000L)
        assertFalse(ForegroundOverlayTracker.hasActiveOverlay())
        assertFalse(ForegroundOverlayTracker.isOverlayOrLaunchPending(nowUptimeMs = 10_000L))
        assertTrue(ForegroundOverlayTracker.isWithinCloseSettleWindow(nowUptimeMs = 10_000L))
        assertTrue(ForegroundOverlayTracker.isWithinCloseSettleWindow(nowUptimeMs = 10_149L))
        assertFalse(ForegroundOverlayTracker.isWithinCloseSettleWindow(nowUptimeMs = 10_150L))

        // clearLaunchPending clears immediately
        ForegroundOverlayTracker.markLaunchPending(nowUptimeMs = 11_000L)
        ForegroundOverlayTracker.clearLaunchPending()
        assertFalse(ForegroundOverlayTracker.isOverlayOrLaunchPending(nowUptimeMs = 11_100L))

        assertTrue(listenerCalls >= 4)
        ForegroundOverlayTracker.removeListener(listener)
    }
}
