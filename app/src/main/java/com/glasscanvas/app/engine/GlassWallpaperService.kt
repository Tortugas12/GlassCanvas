package com.glasscanvas.app.engine

import android.app.KeyguardManager
import android.content.Intent
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.ViewConfiguration
import androidx.core.net.toUri
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.QuickDockResolver
import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.domain.layout.ProfileClassifier
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.template.BuiltInTemplates
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class GlassWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = GlassEngine()

    inner class GlassEngine : Engine(), Choreographer.FrameCallback {
        private val app: GlassCanvasApp by lazy { applicationContext as GlassCanvasApp }
        private val renderer by lazy { CanvasSceneRenderer(applicationContext) }
        private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }
        private val touchSlopPx by lazy { ViewConfiguration.get(applicationContext).scaledTouchSlop.toFloat() }

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var stateJob: Job? = null
        private var isVisible = false
        private var isRunningLoop = false
        private var telemetryStarted = false

        private var currentPreset: PresetConfig = BuiltInTemplates.defaultPreset()
        private var currentTelemetry: TelemetrySnapshot = TelemetrySnapshot()
        private var currentProfile: ScreenProfile = ScreenProfile.COMPACT

        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var parallaxX = 0f
        private var parallaxY = 0f
        private var startTimeMs = SystemClock.uptimeMillis()
        private var activeRipple: TouchRippleState? = null
        private var downX = 0f
        private var downY = 0f
        private var isPotentialTap = false

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)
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
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            parallaxX = (xOffset - 0.5f) * 2f
            parallaxY = (yOffset - 0.5f) * 2f
            if (isVisible) drawFrame(currentTimeSec())
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisible = visible
            if (visible) {
                if (!telemetryStarted) {
                    app.telemetryHub.start()
                    telemetryStarted = true
                }
                startFrameLoop()
            } else {
                stopFrameLoop()
                if (telemetryStarted) {
                    app.telemetryHub.stop()
                    telemetryStarted = false
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    isPotentialTap = true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isPotentialTap && hypot(event.x - downX, event.y - downY) > touchSlopPx) {
                        isPotentialTap = false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (isPotentialTap) {
                        isPotentialTap = false
                        handleTap(event.x, event.y)
                    }
                }
                MotionEvent.ACTION_CANCEL -> isPotentialTap = false
            }
            super.onTouchEvent(event)
        }

        override fun onDestroy() {
            stopFrameLoop()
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
            drawFrame(currentTimeSec())
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun startObservingState() {
            stateJob?.cancel()
            stateJob = engineScope.launch {
                launch {
                    app.presetRepository.activePresetFlow.collect { preset ->
                        if (preset != null) {
                            currentPreset = preset
                            if (isVisible) drawFrame(currentTimeSec())
                        }
                    }
                }
                launch {
                    app.telemetryHub.snapshotFlow.collect { snapshot ->
                        currentTelemetry = snapshot
                        if (isVisible) drawFrame(currentTimeSec())
                    }
                }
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
            val target = WallpaperHitTester.hitTest(
                x = x,
                y = y,
                canvasW = surfaceWidth.toFloat(),
                canvasH = surfaceHeight.toFloat(),
                modules = currentPreset.modulesFor(currentProfile),
                isLockScreen = isLocked
            ) ?: return

            activeRipple = TouchRippleState(x = x, y = y, startTimeSec = currentTimeSec())
            when (target) {
                is WallpaperTapTarget.MediaControl -> handleMediaControl(target.action)
                is WallpaperTapTarget.DockSlot -> launchDockItem(target.item)
                is WallpaperTapTarget.ModuleBody -> handleModuleTap(target)
            }
        }

        private fun handleMediaControl(action: MediaControlAction) {
            when (action) {
                MediaControlAction.PREVIOUS -> app.mediaSessionController.skipToPrevious()
                MediaControlAction.PLAY_PAUSE -> app.mediaSessionController.playPause()
                MediaControlAction.NEXT -> app.mediaSessionController.skipToNext()
            }
        }

        private fun launchDockItem(item: DockItem) {
            val pkg = item.packageName?.takeIf { it.isNotBlank() }
            if (pkg != null) {
                app.quickDockResolver.buildLaunchIntent(pkg)?.let { intent ->
                    BalLaunchHelper.startActivitySafely(applicationContext, intent)
                }
                return
            }
            val url = item.url?.let { QuickDockResolver.normalizeWebUrl(it) } ?: return
            val viewIntent = Intent(Intent.ACTION_VIEW, url.toUri())
            BalLaunchHelper.startActivitySafely(applicationContext, viewIntent)
        }

        private fun handleModuleTap(target: WallpaperTapTarget.ModuleBody) {
            val module = target.module
            val intent = Intent().apply {
                setClassName(packageName, sheetClassNameFor(module.type))
                addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_MODULE_ID, module.id)
                putExtra(EXTRA_PROFILE, currentProfile.name)
            }
            BalLaunchHelper.startActivitySafely(applicationContext, intent)
        }

        private fun currentTimeSec(): Float = (SystemClock.uptimeMillis() - startTimeMs) / 1000f
    }

    companion object {
        const val EXTRA_MODULE_ID = "extra_module_id"
        const val EXTRA_PROFILE = "extra_profile"
        const val SHEET_NOTIFICATIONS = "com.glasscanvas.app.ui.sheets.NotificationsSheetActivity"
        const val SHEET_FOLDER = "com.glasscanvas.app.ui.sheets.FolderSheetActivity"
        const val SHEET_WEATHER = "com.glasscanvas.app.ui.sheets.WeatherForecastSheetActivity"
        const val SHEET_SYSTEM_STATS = "com.glasscanvas.app.ui.sheets.SystemStatsSheetActivity"
        const val SHEET_MEDIA_HUB = "com.glasscanvas.app.ui.sheets.MediaHubSheetActivity"
        const val SHEET_CLOCK_DETAIL = "com.glasscanvas.app.ui.sheets.ClockDetailSheetActivity"

        fun sheetClassNameFor(type: ModuleType): String = when (type) {
            ModuleType.NOTIFICATIONS -> SHEET_NOTIFICATIONS
            ModuleType.WEATHER -> SHEET_WEATHER
            ModuleType.APP_FOLDER,
            ModuleType.QUICK_DOCK,
            ModuleType.WEB_SHORTCUTS -> SHEET_FOLDER
            ModuleType.SYSTEM_STATS,
            ModuleType.BATTERY_CARD -> SHEET_SYSTEM_STATS
            ModuleType.MEDIA_PLAYER -> SHEET_MEDIA_HUB
            ModuleType.CLOCK,
            ModuleType.CALENDAR_DATE -> SHEET_CLOCK_DETAIL
        }
    }
}
