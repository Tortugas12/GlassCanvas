package com.glasscanvas.app.engine

import com.glasscanvas.app.data.telemetry.WeatherCondition
import com.glasscanvas.app.data.telemetry.WeatherSnapshot
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WallpaperTouchGuardTest {

    @Before
    fun setUp() {
        ForegroundOverlayTracker.resetForTest()
        LauncherOverlayTracker.resetForTest()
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
    fun `rejects touches when wallpaper is zoomed out and enforces 150ms zoom settle window`() {
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                wallpaperZoom = 0.05f
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                wallpaperZoom = 1.0f
            )
        )
        // Within 150ms of zoom returning to 0f -> rejected
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_149L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                wallpaperZoom = 0.0f,
                lastZoomSettledUptimeMs = 5_000L
            )
        )
        // At 150ms after zoom settles -> accepted immediately
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_150L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                wallpaperZoom = 0.0f,
                lastZoomSettledUptimeMs = 5_000L
            )
        )
        // Tiny resting noise <= 0.02f -> accepted with 0ms added delay
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                wallpaperZoom = 0.02f
            )
        )
    }

    @Test
    fun `rejects touches during IME visibility, offset settle, and launcher obstruction`() {
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                isImeVisible = true
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_119L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                lastOffsetChangeUptimeMs = 5_000L
            )
        )
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_120L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                lastOffsetChangeUptimeMs = 5_000L
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_000L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                isLauncherObstructed = true
            )
        )
        assertFalse(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_149L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                lastLauncherHomeUptimeMs = 5_000L
            )
        )
        assertTrue(
            WallpaperTouchGuard.shouldAcceptTouchEvent(
                isVisible = true,
                isPreview = false,
                hasActiveOverlay = false,
                nowUptimeMs = 5_150L,
                lastVisibleUptimeMs = 1_000L,
                pointerCount = 1,
                lastLauncherHomeUptimeMs = 5_000L
            )
        )
    }

    @Test
    fun `detects touches inside top and bottom system bar gesture zones`() {
        assertTrue(
            WallpaperTouchGuard.isInsideSystemBarGestureZone(
                yPx = 40f,
                surfaceHeightPx = 2400,
                topInsetPx = 96,
                bottomInsetPx = 72
            )
        )
        assertTrue(
            WallpaperTouchGuard.isInsideSystemBarGestureZone(
                yPx = 2360f,
                surfaceHeightPx = 2400,
                topInsetPx = 96,
                bottomInsetPx = 72
            )
        )
        assertFalse(
            WallpaperTouchGuard.isInsideSystemBarGestureZone(
                yPx = 1200f,
                surfaceHeightPx = 2400,
                topInsetPx = 96,
                bottomInsetPx = 72
            )
        )
        assertFalse(
            WallpaperTouchGuard.isInsideSystemBarGestureZone(
                yPx = 10f,
                surfaceHeightPx = 0,
                topInsetPx = 96,
                bottomInsetPx = 72
            )
        )
    }

    @Test
    fun `allows only non-sensitive targets on lock screen`() {
        val bounds = ModuleBounds(0.1f, 0.1f, 0.5f, 0.2f)
        fun moduleOf(type: ModuleType) = ModuleInstance(id = type.name, type = type, bounds = bounds)

        assertTrue(
            WallpaperTouchGuard.isTargetAllowedOnLockScreen(
                WallpaperTapTarget.MediaControl(moduleOf(ModuleType.MEDIA_PLAYER), MediaControlAction.PLAY_PAUSE)
            )
        )
        assertFalse(
            WallpaperTouchGuard.isTargetAllowedOnLockScreen(
                WallpaperTapTarget.DockSlot(
                    module = moduleOf(ModuleType.QUICK_DOCK),
                    slotIndex = 0,
                    item = DockItem(id = "a1", label = "App", packageName = "com.example.app")
                )
            )
        )
        assertFalse(
            WallpaperTouchGuard.isTargetAllowedOnLockScreen(
                WallpaperTapTarget.DockOverflow(module = moduleOf(ModuleType.QUICK_DOCK), startIndex = 4)
            )
        )

        val allowedTypes = setOf(
            ModuleType.CLOCK,
            ModuleType.WEATHER,
            ModuleType.SYSTEM_STATS,
            ModuleType.BATTERY_CARD,
            ModuleType.MEDIA_PLAYER
        )
        for (type in ModuleType.entries) {
            val expected = type in allowedTypes
            assertEquals(
                "Lock screen tap policy mismatch for $type",
                expected,
                WallpaperTouchGuard.isTargetAllowedOnLockScreen(WallpaperTapTarget.ModuleBody(moduleOf(type)))
            )
        }
    }

    @Test
    fun `launcher overlay tracker fails open when disconnected and tracks home return time`() {
        assertFalse(LauncherOverlayTracker.isGuardConnected())
        assertFalse(LauncherOverlayTracker.isHomeObstructed())
        assertEquals(0L, LauncherOverlayTracker.lastReturnedToHomeUptimeMs())

        // Ignored while disconnected
        LauncherOverlayTracker.updateHomeState(obstructed = true, reason = "App Drawer", nowUptimeMs = 1_000L)
        assertFalse(LauncherOverlayTracker.isHomeObstructed())

        // Connected -> tracks drawer and home return timestamp
        LauncherOverlayTracker.onServiceConnected("com.sec.android.app.launcher")
        assertTrue(LauncherOverlayTracker.isGuardConnected())
        assertFalse(LauncherOverlayTracker.isHomeObstructed())

        LauncherOverlayTracker.updateHomeState(obstructed = true, reason = "App Drawer", nowUptimeMs = 2_000L)
        assertTrue(LauncherOverlayTracker.isHomeObstructed())
        assertEquals("App Drawer", LauncherOverlayTracker.diagnosticsSnapshot().stateReason)

        LauncherOverlayTracker.updateHomeState(obstructed = false, reason = "Home screen", nowUptimeMs = 3_500L)
        assertFalse(LauncherOverlayTracker.isHomeObstructed())
        assertEquals(3_500L, LauncherOverlayTracker.lastReturnedToHomeUptimeMs())

        // Zoom diagnostics track live and peak values
        LauncherOverlayTracker.recordWallpaperZoom(0.65f)
        LauncherOverlayTracker.recordWallpaperZoom(0.0f)
        val diag = LauncherOverlayTracker.diagnosticsSnapshot()
        assertEquals(0.0f, diag.lastObservedZoom, 0.001f)
        assertEquals(0.65f, diag.peakObservedZoom, 0.001f)
        LauncherOverlayTracker.resetZoomDiagnostics()
        assertEquals(0.0f, LauncherOverlayTracker.diagnosticsSnapshot().peakObservedZoom, 0.001f)

        // Disconnect clears obstruction immediately (fail-open)
        LauncherOverlayTracker.updateHomeState(obstructed = true, reason = "App Drawer", nowUptimeMs = 4_000L)
        assertTrue(LauncherOverlayTracker.isHomeObstructed())
        LauncherOverlayTracker.onServiceDisconnected()
        assertFalse(LauncherOverlayTracker.isGuardConnected())
        assertFalse(LauncherOverlayTracker.isHomeObstructed())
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

    @Test
    fun `only a resting clear day is drawn at a low rate`() {
        fun weather(iconKey: String) = WeatherSnapshot(
            locationName = "Test",
            latitude = 0.0,
            longitude = 0.0,
            temperature = 20.0,
            apparentTemperature = 20.0,
            humidityPercent = 50,
            windSpeed = 0.0,
            weatherCode = 0,
            isDay = true,
            condition = WeatherCondition(label = iconKey, iconKey = iconKey),
            useFahrenheit = false
        )
        fun delayFor(type: BackgroundType, iconKey: String, hasRipple: Boolean = false) =
            WallpaperTouchGuard.frameDelayMs(type, hasRipple, weather(iconKey), isPowerSaving = false)

        assertEquals(WallpaperTouchGuard.CLEAR_DAY_FRAME_DELAY_MS, delayFor(BackgroundType.WEATHER_LIVE, "sun"))
        assertEquals(
            WallpaperTouchGuard.CLEAR_DAY_FRAME_DELAY_MS,
            WallpaperTouchGuard.frameDelayMs(BackgroundType.WEATHER_LIVE, false, weather = null, isPowerSaving = false)
        )
        assertEquals(0L, delayFor(BackgroundType.WEATHER_LIVE, "sun", hasRipple = true))
        assertEquals(0L, delayFor(BackgroundType.WEATHER_LIVE, "rain"))
        assertEquals(0L, delayFor(BackgroundType.WEATHER_LIVE, "moon"))
        assertEquals(0L, delayFor(BackgroundType.AURORA_SHADER, "sun"))
    }

    @Test
    fun `battery saver slows animated backgrounds but not a tap ripple`() {
        fun delayFor(type: BackgroundType, hasRipple: Boolean = false) =
            WallpaperTouchGuard.frameDelayMs(type, hasRipple, weather = null, isPowerSaving = true)

        assertEquals(WallpaperTouchGuard.POWER_SAVER_FRAME_DELAY_MS, delayFor(BackgroundType.AURORA_SHADER))
        assertEquals(WallpaperTouchGuard.CLEAR_DAY_FRAME_DELAY_MS, delayFor(BackgroundType.WEATHER_LIVE))
        assertEquals(0L, delayFor(BackgroundType.AURORA_SHADER, hasRipple = true))
    }
}
