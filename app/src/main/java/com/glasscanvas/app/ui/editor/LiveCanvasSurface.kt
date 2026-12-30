package com.glasscanvas.app.ui.editor

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.engine.CanvasSceneRenderer
import com.glasscanvas.app.engine.RenderSceneParams
import com.glasscanvas.app.engine.WallpaperTouchGuard

class LiveCanvasView(context: Context) : View(context), Choreographer.FrameCallback {
    private val renderer = CanvasSceneRenderer(
        context = context.applicationContext,
        dockIconCache = (context.applicationContext as? GlassCanvasApp)?.dockIconCache,
        onPhotoReady = ::invalidate
    )
    private var preset: PresetConfig? = null
    private var profile: ScreenProfile = ScreenProfile.COMPACT
    private var telemetry: TelemetrySnapshot = TelemetrySnapshot()
    private var cachedParams: RenderSceneParams? = null
    private var startTimeMs = SystemClock.uptimeMillis()
    private var isLoopActive = false
    private var onGeometryChanged: ((Float, Float, Float, CanvasRect) -> Unit)? = null

    init {
        setWillNotDraw(false)
    }

    fun updateScene(
        preset: PresetConfig,
        profile: ScreenProfile,
        telemetry: TelemetrySnapshot,
        onGeometry: (Float, Float, Float, CanvasRect) -> Unit
    ) {
        this.preset = preset
        this.profile = profile
        this.telemetry = telemetry
        this.onGeometryChanged = onGeometry
        rebuildParams(width, height)
        updateLoopState()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateLoopState()
    }

    override fun onDetachedFromWindow() {
        stopLoop()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildParams(w, h)
        reportGeometry(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val params = cachedParams ?: return
        params.timeSec = (SystemClock.uptimeMillis() - startTimeMs) / 1000f
        params.nowEpochMs = System.currentTimeMillis()
        renderer.render(canvas = canvas, params = params)
    }

    private fun rebuildParams(w: Int, h: Int) {
        val activePreset = preset ?: return
        if (w <= 0 || h <= 0) return
        val density = resources.displayMetrics.density.takeIf { it > 0f } ?: 2.5f
        cachedParams = RenderSceneParams(
            preset = activePreset,
            profile = profile,
            telemetry = telemetry,
            widthPx = w,
            heightPx = h,
            density = density
        )
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isLoopActive) return
        val bgType = preset?.background?.type
        if (bgType != null && WallpaperTouchGuard.shouldRunContinuousLoop(bgType, hasRipple = false)) {
            invalidate()
            val delayMs = WallpaperTouchGuard.frameDelayMs(
                bgType = bgType,
                hasRipple = false,
                weather = telemetry.weather.snapshot,
                isPowerSaving = telemetry.toggleState.powerSaverEnabled
            )
            Choreographer.getInstance().postFrameCallbackDelayed(this, delayMs)
        } else {
            stopLoop()
        }
    }

    private fun updateLoopState() {
        val bgType = preset?.background?.type
        if (isAttachedToWindow && bgType != null && WallpaperTouchGuard.shouldRunContinuousLoop(bgType, hasRipple = false)) {
            startLoop()
        } else {
            stopLoop()
        }
    }

    private fun startLoop() {
        if (isLoopActive) return
        isLoopActive = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun stopLoop() {
        if (!isLoopActive) return
        isLoopActive = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    private fun reportGeometry(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val density = resources.displayMetrics.density.takeIf { it > 0f } ?: 2.5f
        val insets = rootWindowInsets?.getInsets(android.view.WindowInsets.Type.systemBars())
        val left = (insets?.left ?: 0).toFloat()
        val top = (insets?.top ?: (24f * density).toInt()).toFloat()
        val right = (insets?.right ?: 0).toFloat()
        val bottom = (insets?.bottom ?: (24f * density).toInt()).toFloat()
        val safeArea = CanvasRect(
            x = left,
            y = top,
            width = (w - left - right).coerceAtLeast(1f),
            height = (h - top - bottom).coerceAtLeast(1f)
        )
        onGeometryChanged?.invoke(w.toFloat(), h.toFloat(), density, safeArea)
    }
}

@Composable
fun LiveCanvasSurface(
    preset: PresetConfig,
    profile: ScreenProfile,
    telemetry: TelemetrySnapshot,
    onGeometryChanged: (Float, Float, Float, CanvasRect) -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            LiveCanvasView(ctx).apply {
                updateScene(preset, profile, telemetry, onGeometryChanged)
            }
        },
        update = { view ->
            view.updateScene(preset, profile, telemetry, onGeometryChanged)
        }
    )
}
