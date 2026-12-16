package com.glasscanvas.app.engine

import android.app.KeyguardManager
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.ViewConfiguration
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.domain.layout.ProfileClassifier
import com.glasscanvas.app.domain.layout.ProfileFallbackProjector
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.model.UtilityAction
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
    const val VISIBILITY_SETTLE_WINDOW_MS = 200L
    const val MAX_TAP_DURATION_MS = 450L
    const val ZOOM_ACTIVE_THRESHOLD = 0.15f
    const val ZOOM_RETURN_SETTLE_MS = 200L
    const val OFFSET_SCROLL_SETTLE_MS = 120L

    fun isZoomBlocking(
        currentZoom: Float,
        nowUptimeMs: Long,
        lastZoomActiveUptimeMs: Long
    ): Boolean {
        if (currentZoom > ZOOM_ACTIVE_THRESHOLD) return true
        if (lastZoomActiveUptimeMs <= 0L) return false
        val elapsed = nowUptimeMs - lastZoomActiveUptimeMs
        return elapsed in 0L until ZOOM_RETURN_SETTLE_MS
    }

    fun isScrollSettling(
        nowUptimeMs: Long,
        lastOffsetChangedUptimeMs: Long
    ): Boolean {
        if (lastOffsetChangedUptimeMs <= 0L) return false
        val elapsed = nowUptimeMs - lastOffsetChangedUptimeMs
        return elapsed in 0L until OFFSET_SCROLL_SETTLE_MS
    }

    fun shouldAcceptTouchEvent(
        isVisible: Boolean,
        isPreview: Boolean,
        hasActiveOverlay: Boolean,
        nowUptimeMs: Long,
        lastVisibleUptimeMs: Long,
        pointerCount: Int,
        currentZoom: Float = 0f,
        lastZoomActiveUptimeMs: Long = 0L,
        lastOffsetChangedUptimeMs: Long = 0L,
        isBlockedByHomeGuard: Boolean = false
    ): Boolean {
        if (!isVisible || isPreview || hasActiveOverlay || isBlockedByHomeGuard) return false
        if (pointerCount != 1) return false
        if (nowUptimeMs - lastVisibleUptimeMs < VISIBILITY_SETTLE_WINDOW_MS) return false
        if (isZoomBlocking(currentZoom, nowUptimeMs, lastZoomActiveUptimeMs)) return false
        if (isScrollSettling(nowUptimeMs, lastOffsetChangedUptimeMs)) return false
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
        currentZoom: Float = 0f,
        lastZoomActiveUptimeMs: Long = 0L,
        lastOffsetChangedUptimeMs: Long = 0L,
        isBlockedByHomeGuard: Boolean = false
    ): Boolean {
        if (!shouldAcceptTouchEvent(
                isVisible = isVisible,
                isPreview = isPreview,
                hasActiveOverlay = hasActiveOverlay,
                nowUptimeMs = nowUptimeMs,
                lastVisibleUptimeMs = lastVisibleUptimeMs,
                pointerCount = pointerCount,
                currentZoom = currentZoom,
                lastZoomActiveUptimeMs = lastZoomActiveUptimeMs,
                lastOffsetChangedUptimeMs = lastOffsetChangedUptimeMs,
                isBlockedByHomeGuard = isBlockedByHomeGuard
            )
        ) {
            return false
        }
        val durationMs = upTimeMs - downTimeMs
        if (durationMs < 0L || durationMs > MAX_TAP_DURATION_MS) return false
        if (distancePx > touchSlopPx) return false
        return true
    }

    fun shouldRunContinuousLoop(
        bgType: BackgroundType,
        hasRipple: Boolean,
        isOverlayOrLaunchPending: Boolean = false
    ): Boolean {
        if (isOverlayOrLaunchPending) return false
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
        private val renderer by lazy { CanvasSceneRenderer(applicationContext, app.dockIconCache) }
        private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }
        private val touchSlopPx by lazy { ViewConfiguration.get(applicationContext).scaledTouchSlop.toFloat() }
        private val clockHandler = Handler(Looper.getMainLooper())
        private val clockTickRunnable = Runnable {
            if (isVisible && !isRunningLoop) {
                drawFrame(currentTimeSec())
                scheduleNextClockTickIfNeeded()
            }
        }
        private val launchPendingExpiryRunnable = Runnable {
            updateFrameLoopState()
        }
        private val overlayStateListener: () -> Unit = {
            clockHandler.post { updateFrameLoopState() }
        }

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var stateJob: Job? = null
        private var isVisible = false
        private var isRunningLoop = false
        private var telemetryStarted = false
        private var lastVisibleUptimeMs = 0L

        private var currentPreset: PresetConfig = BuiltInTemplates.defaultPreset()
        private var currentTelemetry: TelemetrySnapshot = TelemetrySnapshot()
        private var currentProfile: ScreenProfile = ScreenProfile.COMPACT

        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var parallaxX = 0f
        private var parallaxY = 0f
        private var currentZoom = 0f
        private var lastZoomActiveUptimeMs = 0L
        private var lastOffsetChangedUptimeMs = 0L
        private var lastXOffset = Float.NaN
        private var lastYOffset = Float.NaN
        private var startTimeMs = SystemClock.uptimeMillis()
        private var activeRipple: TouchRippleState? = null
        private var downX = 0f
        private var downY = 0f
        private var isPotentialTap = false

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)
            ForegroundOverlayTracker.addListener(overlayStateListener)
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
            drawFrame(currentTimeSec())
            updateFrameLoopState()
        }

        override fun onZoomChanged(zoom: Float) {
            super.onZoomChanged(zoom)
            val clamped = if (zoom.isFinite()) zoom.coerceIn(0f, 1f) else 0f
            currentZoom = clamped
            if (clamped > WallpaperTouchGuard.ZOOM_ACTIVE_THRESHOLD) {
                lastZoomActiveUptimeMs = SystemClock.uptimeMillis()
                isPotentialTap = false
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
            if (!lastXOffset.isNaN() &&
                (abs(xOffset - lastXOffset) > 0.002f || abs(yOffset - lastYOffset) > 0.002f)
            ) {
                lastOffsetChangedUptimeMs = SystemClock.uptimeMillis()
                isPotentialTap = false
            }
            lastXOffset = xOffset
            lastYOffset = yOffset
            parallaxX = (xOffset - 0.5f) * 2f
            parallaxY = (yOffset - 0.5f) * 2f
            if (isVisible) drawFrame(currentTimeSec())
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisible = visible
            isPotentialTap = false
            if (visible) {
                lastVisibleUptimeMs = SystemClock.uptimeMillis()
                if (!telemetryStarted) {
                    app.telemetryHub.start()
                    telemetryStarted = true
                }
                drawFrame(currentTimeSec())
                updateFrameLoopState()
            } else {
                clockHandler.removeCallbacks(launchPendingExpiryRunnable)
                stopFrameLoop()
                stopClockTicks()
                if (telemetryStarted) {
                    app.telemetryHub.stop()
                    telemetryStarted = false
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            val nowUptimeMs = SystemClock.uptimeMillis()
            val actionMasked = event.actionMasked
            val hasOverlay = ForegroundOverlayTracker.isOverlayOrLaunchPending(nowUptimeMs) ||
                ForegroundOverlayTracker.isWithinCloseSettleWindow(nowUptimeMs)
            val blockedByHomeGuard = if (
                actionMasked == MotionEvent.ACTION_DOWN ||
                actionMasked == MotionEvent.ACTION_UP
            ) {
                HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs)
            } else {
                false
            }
            if (!WallpaperTouchGuard.shouldAcceptTouchEvent(
                    isVisible = isVisible,
                    isPreview = isPreview,
                    hasActiveOverlay = hasOverlay,
                    nowUptimeMs = nowUptimeMs,
                    lastVisibleUptimeMs = lastVisibleUptimeMs,
                    pointerCount = event.pointerCount,
                    currentZoom = currentZoom,
                    lastZoomActiveUptimeMs = lastZoomActiveUptimeMs,
                    lastOffsetChangedUptimeMs = lastOffsetChangedUptimeMs,
                    isBlockedByHomeGuard = blockedByHomeGuard
                )
            ) {
                isPotentialTap = false
                super.onTouchEvent(event)
                return
            }

            when (actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    isPotentialTap = true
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
                                currentZoom = currentZoom,
                                lastZoomActiveUptimeMs = lastZoomActiveUptimeMs,
                                lastOffsetChangedUptimeMs = lastOffsetChangedUptimeMs,
                                isBlockedByHomeGuard = blockedByHomeGuard
                            )
                        ) {
                            handleTap(event.x, event.y)
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> isPotentialTap = false
            }
            super.onTouchEvent(event)
        }

        override fun onDestroy() {
            ForegroundOverlayTracker.removeListener(overlayStateListener)
            clockHandler.removeCallbacks(launchPendingExpiryRunnable)
            stopFrameLoop()
            stopClockTicks()
            if (telemetryStarted) {
                app.telemetryHub.stop()
                telemetryStarted = false
            }
            stateJob?.cancel()
            engineScope.cancel()
            super.onDestroy()
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!isVisible || !isRunningLoop) return
            val overlayOrPending = ForegroundOverlayTracker.isOverlayOrLaunchPending()
            if (overlayOrPending) {
                stopFrameLoop()
                return
            }
            drawFrame(currentTimeSec())
            if (WallpaperTouchGuard.shouldRunContinuousLoop(
                    bgType = currentPreset.background.type,
                    hasRipple = activeRipple != null,
                    isOverlayOrLaunchPending = false
                )
            ) {
                Choreographer.getInstance().postFrameCallback(this)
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
                                drawFrame(currentTimeSec())
                                updateFrameLoopState()
                            }
                        }
                    }
                }
                launch {
                    app.telemetryHub.snapshotFlow.collect { snapshot ->
                        currentTelemetry = snapshot
                        if (isVisible) drawFrame(currentTimeSec())
                    }
                }
                launch {
                    app.dockIconCache.versionFlow.collect {
                        if (isVisible) drawFrame(currentTimeSec())
                    }
                }
            }
        }

        private fun updateFrameLoopState() {
            clockHandler.removeCallbacks(launchPendingExpiryRunnable)
            if (!isVisible) {
                stopFrameLoop()
                stopClockTicks()
                return
            }
            val overlayOrPending = ForegroundOverlayTracker.isOverlayOrLaunchPending()
            if (overlayOrPending) {
                stopFrameLoop()
                if (!ForegroundOverlayTracker.hasActiveOverlay()) {
                    clockHandler.postDelayed(
                        launchPendingExpiryRunnable,
                        ForegroundOverlayTracker.LAUNCH_PENDING_TIMEOUT_MS + 50L
                    )
                }
                return
            }
            if (WallpaperTouchGuard.shouldRunContinuousLoop(
                    bgType = currentPreset.background.type,
                    hasRipple = activeRipple != null,
                    isOverlayOrLaunchPending = false
                )
            ) {
                stopClockTicks()
                startFrameLoop()
            } else {
                stopFrameLoop()
                scheduleNextClockTickIfNeeded()
            }
        }

        private fun startFrameLoop() {
            if (isRunningLoop) return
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
            clockHandler.postDelayed(clockTickRunnable, delayMs)
        }

        private fun stopClockTicks() {
            clockHandler.removeCallbacks(clockTickRunnable)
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
                        nowEpochMs = System.currentTimeMillis(),
                        ripple = ripple
                    )
                )
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun handleTap(x: Float, y: Float) {
            val isLocked = keyguardManager?.isKeyguardLocked == true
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

            if (isPopupLaunchTarget(target)) {
                activeRipple = null
                ForegroundOverlayTracker.markLaunchPending()
                stopFrameLoop()
            } else {
                activeRipple = TouchRippleState(x = x, y = y, startTimeSec = currentTimeSec())
                updateFrameLoopState()
            }

            when (target) {
                is WallpaperTapTarget.MediaControl -> handleMediaControl(target.action)
                is WallpaperTapTarget.DockSlot -> launchDockItem(target.module, target.item, x, y)
                is WallpaperTapTarget.DockOverflow -> handleDockOverflowTap(target, x, y)
                is WallpaperTapTarget.ModuleBody -> handleModuleTap(target, x, y)
            }
        }

        private fun isPopupLaunchTarget(target: WallpaperTapTarget): Boolean = when (target) {
            is WallpaperTapTarget.DockOverflow -> true
            is WallpaperTapTarget.ModuleBody -> sheetClassNameOrNullFor(target.module) != null
            is WallpaperTapTarget.DockSlot ->
                target.item.itemType == DockItemType.FOLDER ||
                    (target.item.itemType == DockItemType.UTILITY &&
                        target.item.utilityAction?.isPopupSheetAction() == true)
            is WallpaperTapTarget.MediaControl -> false
        }

        private fun UtilityAction.isPopupSheetAction(): Boolean = when (this) {
            UtilityAction.OPEN_MEDIA_HUB,
            UtilityAction.OPEN_WEATHER,
            UtilityAction.OPEN_NOTIFICATIONS,
            UtilityAction.OPEN_SYSTEM_STATS,
            UtilityAction.OPEN_CALENDAR,
            UtilityAction.OPEN_NOTES,
            UtilityAction.OPEN_BATTERY,
            UtilityAction.OPEN_GLOBAL_SEARCH -> true
            else -> false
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
            if (!BalLaunchHelper.startActivitySafely(applicationContext, intent)) {
                ForegroundOverlayTracker.clearLaunchPending()
            }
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
            if (!BalLaunchHelper.startActivitySafely(applicationContext, intent)) {
                ForegroundOverlayTracker.clearLaunchPending()
            }
        }

        private fun currentTimeSec(): Float = (SystemClock.uptimeMillis() - startTimeMs) / 1000f
    }

    companion object {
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
            ModuleType.CLOCK,
            ModuleType.CALENDAR_DATE -> SHEET_CLOCK_DETAIL
            ModuleType.GLOBAL_SEARCH -> SHEET_GLOBAL_SEARCH
        }
    }
}
