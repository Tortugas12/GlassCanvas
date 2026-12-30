package com.glasscanvas.app.engine

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.ViewConfiguration
import android.view.WindowInsets
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.data.telemetry.WeatherSnapshot
import com.glasscanvas.app.domain.layout.ProfileClassifier
import com.glasscanvas.app.domain.layout.ProfileFallbackProjector
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.template.BuiltInTemplates
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object WallpaperTouchGuard {
    const val CLEAR_DAY_FRAME_DELAY_MS = 250L

    /** About 15 frames a second. */
    const val POWER_SAVER_FRAME_DELAY_MS = 60L
    const val VISIBILITY_SETTLE_WINDOW_MS = 150L
    const val ZOOM_SETTLE_WINDOW_MS = 150L
    const val OFFSET_SETTLE_WINDOW_MS = 120L
    const val LAUNCHER_HOME_SETTLE_WINDOW_MS = 150L
    const val ZOOM_BLOCK_THRESHOLD = 0.02f
    const val MAX_TAP_DURATION_MS = 450L

    fun shouldAcceptTouchEvent(
        isVisible: Boolean,
        isPreview: Boolean,
        hasActiveOverlay: Boolean,
        nowUptimeMs: Long,
        lastVisibleUptimeMs: Long,
        pointerCount: Int,
        wallpaperZoom: Float = 0f,
        lastZoomSettledUptimeMs: Long = 0L,
        lastOffsetChangeUptimeMs: Long = 0L,
        isImeVisible: Boolean = false,
        isLauncherObstructed: Boolean = false,
        lastLauncherHomeUptimeMs: Long = 0L
    ): Boolean {
        if (!isVisible || isPreview || hasActiveOverlay || isImeVisible || isLauncherObstructed) return false
        if (pointerCount != 1) return false
        if (wallpaperZoom > ZOOM_BLOCK_THRESHOLD) return false
        if (nowUptimeMs - lastVisibleUptimeMs < VISIBILITY_SETTLE_WINDOW_MS) return false
        if (lastZoomSettledUptimeMs > 0L && nowUptimeMs - lastZoomSettledUptimeMs < ZOOM_SETTLE_WINDOW_MS) {
            return false
        }
        if (lastOffsetChangeUptimeMs > 0L && nowUptimeMs - lastOffsetChangeUptimeMs < OFFSET_SETTLE_WINDOW_MS) {
            return false
        }
        if (lastLauncherHomeUptimeMs > 0L && nowUptimeMs - lastLauncherHomeUptimeMs < LAUNCHER_HOME_SETTLE_WINDOW_MS) {
            return false
        }
        return true
    }

    fun shouldAcceptTapUp(
        isVisible: Boolean,
        isPreview: Boolean,
        hasActiveOverlay: Boolean,
        nowUptimeMs: Long,
        lastVisibleUptimeMs: Long,
        pointerCount: Int,
        downTimeMs: Long,
        upTimeMs: Long,
        distancePx: Float,
        touchSlopPx: Float,
        wallpaperZoom: Float = 0f,
        lastZoomSettledUptimeMs: Long = 0L,
        lastOffsetChangeUptimeMs: Long = 0L,
        isImeVisible: Boolean = false,
        isLauncherObstructed: Boolean = false,
        lastLauncherHomeUptimeMs: Long = 0L
    ): Boolean {
        if (!shouldAcceptTouchEvent(
                isVisible = isVisible,
                isPreview = isPreview,
                hasActiveOverlay = hasActiveOverlay,
                nowUptimeMs = nowUptimeMs,
                lastVisibleUptimeMs = lastVisibleUptimeMs,
                pointerCount = pointerCount,
                wallpaperZoom = wallpaperZoom,
                lastZoomSettledUptimeMs = lastZoomSettledUptimeMs,
                lastOffsetChangeUptimeMs = lastOffsetChangeUptimeMs,
                isImeVisible = isImeVisible,
                isLauncherObstructed = isLauncherObstructed,
                lastLauncherHomeUptimeMs = lastLauncherHomeUptimeMs
            )
        ) {
            return false
        }
        val durationMs = upTimeMs - downTimeMs
        if (durationMs < 0L || durationMs > MAX_TAP_DURATION_MS) return false
        if (distancePx > touchSlopPx) return false
        return true
    }

    fun isInsideSystemBarGestureZone(
        yPx: Float,
        surfaceHeightPx: Int,
        topInsetPx: Int,
        bottomInsetPx: Int
    ): Boolean {
        if (surfaceHeightPx <= 0) return false
        if (topInsetPx > 0 && yPx < topInsetPx.toFloat()) return true
        if (bottomInsetPx > 0 && yPx > (surfaceHeightPx - bottomInsetPx).toFloat()) return true
        return false
    }

    fun isTargetAllowedOnLockScreen(target: WallpaperTapTarget): Boolean = when (target) {
        is WallpaperTapTarget.MediaControl -> true
        is WallpaperTapTarget.DockSlot,
        is WallpaperTapTarget.DockOverflow -> false
        is WallpaperTapTarget.ModuleBody -> when (target.module.type) {
            ModuleType.CLOCK,
            ModuleType.WEATHER,
            ModuleType.SYSTEM_STATS,
            ModuleType.BATTERY_CARD,
            ModuleType.MEDIA_PLAYER -> true
            ModuleType.NOTIFICATIONS,
            ModuleType.CALENDAR_DATE,
            ModuleType.QUICK_DOCK,
            ModuleType.APP_FOLDER,
            ModuleType.WEB_SHORTCUTS,
            ModuleType.GLOBAL_SEARCH -> false
        }
    }

    /**
     * Pause before the next frame of an animated background. A clear day only shifts its light rays
     * faintly, so a few frames a second look the same as sixty and cost far less. Battery saver slows
     * every background down.
     */
    fun frameDelayMs(
        bgType: BackgroundType,
        hasRipple: Boolean,
        weather: WeatherSnapshot?,
        isPowerSaving: Boolean
    ): Long {
        if (hasRipple) return 0L
        val isClearDay = bgType == BackgroundType.WEATHER_LIVE &&
            AgslShaders.weatherModeFor(weather) == AgslShaders.WEATHER_MODE_CLEAR_DAY
        return when {
            isClearDay -> CLEAR_DAY_FRAME_DELAY_MS
            isPowerSaving -> POWER_SAVER_FRAME_DELAY_MS
            else -> 0L
        }
    }

    fun shouldRunContinuousLoop(
        bgType: BackgroundType,
        hasRipple: Boolean
    ): Boolean {
        if (hasRipple) return true
        return when (bgType) {
            BackgroundType.AURORA_SHADER,
            BackgroundType.LIQUID_GLASS,
            BackgroundType.MESH_GRADIENT,
            BackgroundType.WEATHER_LIVE,
            BackgroundType.PRISM_CAUSTICS,
            BackgroundType.CYBER_TOPO,
            BackgroundType.SILK_RIBBONS -> true
            BackgroundType.OLED_PURE_BLACK,
            BackgroundType.SOLID_COLOR,
            BackgroundType.CUSTOM_IMAGE -> false
        }
    }
}

class GlassWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = GlassEngine()

    inner class GlassEngine : Engine(), Choreographer.FrameCallback {
        private val app: GlassCanvasApp by lazy { applicationContext as GlassCanvasApp }
        private val renderer by lazy { CanvasSceneRenderer(applicationContext, app.dockIconCache, onPhotoReady = ::requestRender) }
        private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }
        private val touchSlopPx by lazy { ViewConfiguration.get(applicationContext).scaledTouchSlop.toFloat() }
        private val mainHandler = Handler(Looper.getMainLooper())
        private val clockTickRunnable = Runnable {
            if (isVisible && !isRunningLoop) {
                requestRender()
                scheduleNextClockTickIfNeeded()
            }
        }
        private val deferredTelemetryStopRunnable = Runnable {
            if (!isVisible && telemetryStarted) {
                app.telemetryHub.stop()
                telemetryStarted = false
            }
        }
        private val singleFrameCallback = Choreographer.FrameCallback { frameTimeNanos ->
            singleFrameScheduled = false
            if (isVisible && !isRunningLoop) {
                drawFrame(timeSecFromFrameNanos(frameTimeNanos))
            }
        }

        // Unlocking does not always change visibility, so a still background needs its own redraw.
        private val unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (isVisible && !isRunningLoop) requestRender()
            }
        }

        private val engineScope = CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate + GlassCanvasApp.storageFailureHandler
        )
        private var stateJob: Job? = null
        private var isVisible = false
        private var isRunningLoop = false
        private var singleFrameScheduled = false
        private var telemetryStarted = false
        private var lastVisibleUptimeMs = 0L
        private var currentZoom = 0f
        private var isZoomedOut = false
        private var lastZoomSettledUptimeMs = 0L
        private var lastOffsetChangeUptimeMs = 0L
        private var isImeVisible = false
        private var systemBarTopPx = 0
        private var systemBarBottomPx = 0

        private var currentPreset: PresetConfig = BuiltInTemplates.defaultPreset()
        private var currentTelemetry: TelemetrySnapshot = TelemetrySnapshot()
        private var currentProfile: ScreenProfile = ScreenProfile.COMPACT

        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var parallaxX = 0f
        private var parallaxY = 0f
        private val startTimeNanos = System.nanoTime()
        private var activeRipple: TouchRippleState? = null
        private var downX = 0f
        private var downY = 0f
        private var isPotentialTap = false

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)
            registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), RECEIVER_NOT_EXPORTED)
            startObservingState()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceWidth = width
            surfaceHeight = height
            val density = resources.displayMetrics.density.takeIf { it > 0f } ?: 2.5f
            currentProfile = ProfileClassifier.classify(width, height, density)
            val refreshHz = displayContext?.display?.refreshRate?.takeIf { it > 1f } ?: 60f
            engineScope.launch(Dispatchers.IO) {
                app.displayInspector.recordSurfaceObservation(width, height, density, refreshHz)
            }
            if (isVisible) {
                requestRender()
                updateFrameLoopState()
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            val nextX = (xOffset - 0.5f) * 2f
            val nextY = (yOffset - 0.5f) * 2f
            if (abs(nextX - parallaxX) < OFFSET_EPSILON && abs(nextY - parallaxY) < OFFSET_EPSILON) return
            parallaxX = nextX
            parallaxY = nextY
            isPotentialTap = false
            lastOffsetChangeUptimeMs = SystemClock.uptimeMillis()
            if (isVisible) requestRender()
        }

        override fun onZoomChanged(zoom: Float) {
            super.onZoomChanged(zoom)
            val clampedZoom = zoom.coerceIn(0f, 1f)
            currentZoom = clampedZoom
            if (!isPreview) {
                LauncherOverlayTracker.recordWallpaperZoom(clampedZoom)
            }
            val nowZoomedOut = clampedZoom > WallpaperTouchGuard.ZOOM_BLOCK_THRESHOLD
            if (nowZoomedOut) {
                isZoomedOut = true
                isPotentialTap = false
            } else if (isZoomedOut) {
                isZoomedOut = false
                lastZoomSettledUptimeMs = SystemClock.uptimeMillis()
            }
        }

        override fun onApplyWindowInsets(insets: WindowInsets) {
            super.onApplyWindowInsets(insets)
            val imeVisible = insets.isVisible(WindowInsets.Type.ime())
            isImeVisible = imeVisible
            if (imeVisible) {
                isPotentialTap = false
            }
            val bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
            systemBarTopPx = bars.top.coerceAtLeast(0)
            systemBarBottomPx = bars.bottom.coerceAtLeast(0)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible == isVisible) return
            isVisible = visible
            isPotentialTap = false
            if (visible) {
                lastVisibleUptimeMs = SystemClock.uptimeMillis()
                mainHandler.removeCallbacks(deferredTelemetryStopRunnable)
                if (!telemetryStarted) {
                    app.telemetryHub.start()
                    telemetryStarted = true
                }
                updateFrameLoopState()
                if (!isRunningLoop) {
                    requestRender()
                }
            } else {
                isImeVisible = false
                stopFrameLoop()
                cancelSingleFrame()
                stopClockTicks()
                if (telemetryStarted) {
                    mainHandler.removeCallbacks(deferredTelemetryStopRunnable)
                    mainHandler.postDelayed(deferredTelemetryStopRunnable, TELEMETRY_STOP_DEBOUNCE_MS)
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            val nowUptimeMs = SystemClock.uptimeMillis()
            val hasOverlay = ForegroundOverlayTracker.hasActiveOverlay()
            val isLocked = keyguardManager?.isKeyguardLocked == true
            val launcherObstructed = if (isLocked) false else LauncherOverlayTracker.isHomeObstructed()
            val launcherHomeUptimeMs = if (isLocked) 0L else LauncherOverlayTracker.lastReturnedToHomeUptimeMs()

            if (!WallpaperTouchGuard.shouldAcceptTouchEvent(
                    isVisible = isVisible,
                    isPreview = isPreview,
                    hasActiveOverlay = hasOverlay,
                    nowUptimeMs = nowUptimeMs,
                    lastVisibleUptimeMs = lastVisibleUptimeMs,
                    pointerCount = event.pointerCount,
                    wallpaperZoom = currentZoom,
                    lastZoomSettledUptimeMs = lastZoomSettledUptimeMs,
                    lastOffsetChangeUptimeMs = lastOffsetChangeUptimeMs,
                    isImeVisible = isImeVisible,
                    isLauncherObstructed = launcherObstructed,
                    lastLauncherHomeUptimeMs = launcherHomeUptimeMs
                )
            ) {
                isPotentialTap = false
                super.onTouchEvent(event)
                return
            }

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (WallpaperTouchGuard.isInsideSystemBarGestureZone(
                            yPx = event.y,
                            surfaceHeightPx = surfaceHeight,
                            topInsetPx = systemBarTopPx,
                            bottomInsetPx = systemBarBottomPx
                        )
                    ) {
                        isPotentialTap = false
                    } else {
                        downX = event.x
                        downY = event.y
                        isPotentialTap = true
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    isPotentialTap = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isPotentialTap && hypot(event.x - downX, event.y - downY) > touchSlopPx) {
                        isPotentialTap = false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (isPotentialTap) {
                        isPotentialTap = false
                        val dist = hypot(event.x - downX, event.y - downY)
                        if (WallpaperTouchGuard.shouldAcceptTapUp(
                                isVisible = isVisible,
                                isPreview = isPreview,
                                hasActiveOverlay = hasOverlay,
                                nowUptimeMs = nowUptimeMs,
                                lastVisibleUptimeMs = lastVisibleUptimeMs,
                                pointerCount = event.pointerCount,
                                downTimeMs = event.downTime,
                                upTimeMs = event.eventTime,
                                distancePx = dist,
                                touchSlopPx = touchSlopPx,
                                wallpaperZoom = currentZoom,
                                lastZoomSettledUptimeMs = lastZoomSettledUptimeMs,
                                lastOffsetChangeUptimeMs = lastOffsetChangeUptimeMs,
                                isImeVisible = isImeVisible,
                                isLauncherObstructed = launcherObstructed,
                                lastLauncherHomeUptimeMs = launcherHomeUptimeMs
                            )
                        ) {
                            handleTap(event.x, event.y, isLocked)
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> isPotentialTap = false
            }
            super.onTouchEvent(event)
        }

        override fun onDestroy() {
            stopFrameLoop()
            cancelSingleFrame()
            stopClockTicks()
            mainHandler.removeCallbacks(deferredTelemetryStopRunnable)
            if (telemetryStarted) {
                app.telemetryHub.stop()
                telemetryStarted = false
            }
            runCatching { unregisterReceiver(unlockReceiver) }
            stateJob?.cancel()
            engineScope.cancel()
            super.onDestroy()
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!isVisible || !isRunningLoop) return
            drawFrame(timeSecFromFrameNanos(frameTimeNanos))
            if (WallpaperTouchGuard.shouldRunContinuousLoop(currentPreset.background.type, activeRipple != null)) {
                val delayMs = WallpaperTouchGuard.frameDelayMs(
                    bgType = currentPreset.background.type,
                    hasRipple = activeRipple != null,
                    weather = currentTelemetry.weather.snapshot,
                    isPowerSaving = currentTelemetry.toggleState.powerSaverEnabled
                )
                Choreographer.getInstance().postFrameCallbackDelayed(this, delayMs)
            } else {
                stopFrameLoop()
                scheduleNextClockTickIfNeeded()
            }
        }

        private fun startObservingState() {
            stateJob?.cancel()
            stateJob = engineScope.launch {
                launch {
                    app.presetRepository.activePresetFlow.collect { preset ->
                        if (preset != null) {
                            currentPreset = preset
                            if (isVisible) {
                                updateFrameLoopState()
                                requestRender()
                            }
                        }
                    }
                }
                launch {
                    app.telemetryHub.snapshotFlow.collect { snapshot ->
                        currentTelemetry = snapshot
                        if (isVisible) requestRender()
                    }
                }
                launch {
                    app.dockIconCache.versionFlow.collect {
                        if (isVisible) requestRender()
                    }
                }
            }
        }

        private fun requestRender() {
            if (!isVisible || singleFrameScheduled) return
            if (isRunningLoop) {
                drawNextLoopFrameNow()
                return
            }
            singleFrameScheduled = true
            Choreographer.getInstance().postFrameCallback(singleFrameCallback)
        }

        private fun cancelSingleFrame() {
            if (!singleFrameScheduled) return
            singleFrameScheduled = false
            Choreographer.getInstance().removeFrameCallback(singleFrameCallback)
        }

        private fun updateFrameLoopState() {
            if (!isVisible) {
                stopFrameLoop()
                cancelSingleFrame()
                stopClockTicks()
                return
            }
            if (WallpaperTouchGuard.shouldRunContinuousLoop(currentPreset.background.type, activeRipple != null)) {
                cancelSingleFrame()
                stopClockTicks()
                startFrameLoop()
            } else {
                stopFrameLoop()
                scheduleNextClockTickIfNeeded()
            }
        }

        /** The loop can be pausing between slow frames; a page swipe or a tap must not wait for it. */
        private fun drawNextLoopFrameNow() {
            Choreographer.getInstance().removeFrameCallback(this)
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun startFrameLoop() {
            if (isRunningLoop) {
                drawNextLoopFrameNow()
                return
            }
            isRunningLoop = true
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun stopFrameLoop() {
            if (!isRunningLoop) return
            isRunningLoop = false
            Choreographer.getInstance().removeFrameCallback(this)
        }

        private fun scheduleNextClockTickIfNeeded() {
            stopClockTicks()
            if (!isVisible) return
            val isLocked = keyguardManager?.isKeyguardLocked == true
            val visibleClocks = WallpaperHitTester.filterVisibleModules(
                modules = ProfileFallbackProjector.resolveModules(currentPreset, currentProfile),
                isLockScreen = isLocked
            ).filter { it.type == ModuleType.CLOCK }
            if (visibleClocks.isEmpty()) return

            val showSeconds = visibleClocks.any { it.config.showSeconds }
            val nowMs = System.currentTimeMillis()
            val delayMs = if (showSeconds) {
                (1_000L - (nowMs % 1_000L)).coerceIn(50L, 1_000L)
            } else {
                (60_000L - (nowMs % 60_000L)).coerceIn(100L, 60_000L)
            }
            mainHandler.postDelayed(clockTickRunnable, delayMs)
        }

        private fun stopClockTicks() {
            mainHandler.removeCallbacks(clockTickRunnable)
        }

        private fun drawFrame(timeSec: Float) {
            val holder = surfaceHolder ?: return
            val surface = holder.surface
            if (surface == null || !surface.isValid || surfaceWidth <= 0 || surfaceHeight <= 0) return

            val canvas = try {
                holder.lockHardwareCanvas()
            } catch (_: Throwable) {
                runCatching { holder.lockCanvas() }.getOrNull()
            } ?: return

            try {
                val ripple = activeRipple?.takeIf { timeSec - it.startTimeSec < CanvasSceneRenderer.RIPPLE_DURATION_SEC }
                activeRipple = ripple
                val density = resources.displayMetrics.density.takeIf { it > 0f } ?: 2.5f
                renderer.render(
                    canvas = canvas,
                    params = RenderSceneParams(
                        preset = currentPreset,
                        profile = currentProfile,
                        telemetry = currentTelemetry,
                        widthPx = surfaceWidth,
                        heightPx = surfaceHeight,
                        density = density,
                        timeSec = timeSec,
                        parallaxX = parallaxX,
                        parallaxY = parallaxY,
                        isLockScreen = keyguardManager?.isKeyguardLocked == true,
                        hideNotificationText = LockScreenPrivacy.shouldHideNotificationText(
                            keyguardManager,
                            contentResolver
                        ),
                        nowEpochMs = System.currentTimeMillis(),
                        ripple = ripple
                    )
                )
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun handleTap(x: Float, y: Float, isLocked: Boolean) {
            val density = resources.displayMetrics.density.takeIf { it > 0f } ?: 2.5f
            val target = WallpaperHitTester.hitTest(
                x = x,
                y = y,
                canvasW = surfaceWidth.toFloat(),
                canvasH = surfaceHeight.toFloat(),
                modules = ProfileFallbackProjector.resolveModules(currentPreset, currentProfile),
                isLockScreen = isLocked,
                density = density
            ) ?: return

            if (isLocked && !WallpaperTouchGuard.isTargetAllowedOnLockScreen(target)) return

            activeRipple = TouchRippleState(x = x, y = y, startTimeSec = currentTimeSec())
            updateFrameLoopState()
            when (target) {
                is WallpaperTapTarget.MediaControl -> handleMediaControl(target.action)
                is WallpaperTapTarget.DockSlot -> launchDockItem(target.module, target.item, x, y)
                is WallpaperTapTarget.DockOverflow -> handleDockOverflowTap(target, x, y)
                is WallpaperTapTarget.ModuleBody -> handleModuleTap(target, x, y)
            }
        }

        private fun handleMediaControl(action: MediaControlAction) {
            when (action) {
                MediaControlAction.PREVIOUS -> app.mediaSessionController.skipToPrevious()
                MediaControlAction.PLAY_PAUSE -> app.mediaSessionController.playPause()
                MediaControlAction.NEXT -> app.mediaSessionController.skipToNext()
            }
        }

        private fun launchDockItem(module: ModuleInstance, item: DockItem, tapX: Float, tapY: Float) {
            val originX = if (surfaceWidth > 0) (tapX / surfaceWidth.toFloat()).coerceIn(0f, 1f) else 0.5f
            val originY = if (surfaceHeight > 0) (tapY / surfaceHeight.toFloat()).coerceIn(0f, 1f) else 0.5f
            app.quickDockResolver.launchDockItem(
                context = applicationContext,
                item = item,
                utilityExecutor = app.dockUtilityExecutor,
                shizukuBridge = app.shizukuBridge,
                vpnActive = currentTelemetry.toggleState.vpnActive,
                moduleId = module.id,
                profileName = currentProfile.name,
                originX = originX,
                originY = originY
            )
        }

        private fun handleDockOverflowTap(target: WallpaperTapTarget.DockOverflow, tapX: Float, tapY: Float) {
            val originX = if (surfaceWidth > 0) (tapX / surfaceWidth.toFloat()).coerceIn(0f, 1f) else 0.5f
            val originY = if (surfaceHeight > 0) (tapY / surfaceHeight.toFloat()).coerceIn(0f, 1f) else 0.5f
            val intent = Intent().apply {
                setClassName(packageName, SHEET_FOLDER)
                addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_MODULE_ID, target.module.id)
                putExtra(EXTRA_PROFILE, currentProfile.name)
                putExtra(EXTRA_OVERFLOW_START_INDEX, target.startIndex)
                putExtra(EXTRA_ORIGIN_X, originX)
                putExtra(EXTRA_ORIGIN_Y, originY)
            }
            BalLaunchHelper.startActivitySafely(applicationContext, intent)
        }

        private fun handleModuleTap(target: WallpaperTapTarget.ModuleBody, tapX: Float, tapY: Float) {
            val module = target.module
            val sheetClass = sheetClassNameOrNullFor(module) ?: return
            val originX = if (surfaceWidth > 0) (tapX / surfaceWidth.toFloat()).coerceIn(0f, 1f) else 0.5f
            val originY = if (surfaceHeight > 0) (tapY / surfaceHeight.toFloat()).coerceIn(0f, 1f) else 0.5f
            val intent = Intent().apply {
                setClassName(packageName, sheetClass)
                addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_MODULE_ID, module.id)
                putExtra(EXTRA_PROFILE, currentProfile.name)
                putExtra(EXTRA_ORIGIN_X, originX)
                putExtra(EXTRA_ORIGIN_Y, originY)
            }
            BalLaunchHelper.startActivitySafely(applicationContext, intent)
        }

        private fun currentTimeSec(): Float = timeSecFromFrameNanos(System.nanoTime())

        private fun timeSecFromFrameNanos(frameTimeNanos: Long): Float =
            ((frameTimeNanos - startTimeNanos).coerceAtLeast(0L)) / 1_000_000_000f
    }

    companion object {
        private const val TELEMETRY_STOP_DEBOUNCE_MS = 2_000L
        private const val OFFSET_EPSILON = 0.001f
        const val EXTRA_MODULE_ID = "extra_module_id"
        const val EXTRA_PROFILE = "extra_profile"
        const val EXTRA_DOCK_ITEM_ID = "extra_dock_item_id"
        const val EXTRA_OVERFLOW_START_INDEX = "extra_overflow_start_index"
        const val EXTRA_ORIGIN_X = "extra_origin_x"
        const val EXTRA_ORIGIN_Y = "extra_origin_y"
        const val SHEET_NOTIFICATIONS = "com.glasscanvas.app.ui.sheets.NotificationsSheetActivity"
        const val SHEET_FOLDER = "com.glasscanvas.app.ui.sheets.FolderSheetActivity"
        const val SHEET_WEATHER = "com.glasscanvas.app.ui.sheets.WeatherForecastSheetActivity"
        const val SHEET_SYSTEM_STATS = "com.glasscanvas.app.ui.sheets.SystemStatsSheetActivity"
        const val SHEET_MEDIA_HUB = "com.glasscanvas.app.ui.sheets.MediaHubSheetActivity"
        const val SHEET_CLOCK_DETAIL = "com.glasscanvas.app.ui.sheets.ClockDetailSheetActivity"
        const val SHEET_ALARMS = "com.glasscanvas.app.ui.sheets.AlarmsSheetActivity"
        const val SHEET_NOTES = "com.glasscanvas.app.ui.sheets.NotesSheetActivity"
        const val SHEET_BATTERY = "com.glasscanvas.app.ui.sheets.BatterySheetActivity"
        const val SHEET_GLOBAL_SEARCH = "com.glasscanvas.app.ui.sheets.SearchSheetActivity"

        fun sheetClassNameOrNullFor(module: ModuleInstance): String? =
            if (module.config.popupEnabled) sheetClassNameFor(module.type) else null

        fun sheetClassNameFor(type: ModuleType): String = when (type) {
            ModuleType.NOTIFICATIONS -> SHEET_NOTIFICATIONS
            ModuleType.WEATHER -> SHEET_WEATHER
            ModuleType.APP_FOLDER,
            ModuleType.QUICK_DOCK,
            ModuleType.WEB_SHORTCUTS -> SHEET_FOLDER
            ModuleType.SYSTEM_STATS -> SHEET_SYSTEM_STATS
            ModuleType.BATTERY_CARD -> SHEET_BATTERY
            ModuleType.MEDIA_PLAYER -> SHEET_MEDIA_HUB
            ModuleType.CLOCK -> SHEET_ALARMS
            ModuleType.CALENDAR_DATE -> SHEET_CLOCK_DETAIL
            ModuleType.GLOBAL_SEARCH -> SHEET_GLOBAL_SEARCH
        }
    }
}
