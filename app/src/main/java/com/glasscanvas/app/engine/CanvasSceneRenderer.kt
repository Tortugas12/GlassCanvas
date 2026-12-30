package com.glasscanvas.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri
import com.glasscanvas.app.data.telemetry.DockIconCache
import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.domain.layout.ProfileFallbackProjector
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

data class TouchRippleState(
    val x: Float,
    val y: Float,
    val startTimeSec: Float
)

data class RenderSceneParams(
    val preset: PresetConfig,
    val profile: ScreenProfile,
    val telemetry: TelemetrySnapshot,
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    var timeSec: Float = 0f,
    val parallaxX: Float = 0f,
    val parallaxY: Float = 0f,
    val isLockScreen: Boolean = false,
    val hideNotificationText: Boolean = false,
    var nowEpochMs: Long = System.currentTimeMillis(),
    val ripple: TouchRippleState? = null
)

private data class PhotoRequest(val uri: String, val width: Int, val height: Int)

class CanvasSceneRenderer(
    private val context: Context? = null,
    dockIconCache: DockIconCache? = null,
    /** Called on the main thread when a photo background can be drawn, so the scene needs a redraw. */
    onPhotoReady: () -> Unit = {}
) {

    private val cardRenderer = GlassCardRenderer()
    private val contentRenderer = ModuleContentRenderer(dockIconCache)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val backdropNode = RenderNode("GlassCanvasBackdrop")
    private var cachedProgram: ShaderProgram? = null
    private var cachedShader: RuntimeShader? = null
    private val photoLoad = BackgroundLoad(
        background = photoExecutor,
        deliver = { task -> mainHandler.post(task) },
        onFinished = onPhotoReady,
        load = ::decodePhoto
    )
    private val activeModuleIds = HashSet<String>()
    private val dstRect = RectF()

    fun render(canvas: Canvas, params: RenderSceneParams) {
        val w = params.widthPx.coerceAtLeast(1)
        val h = params.heightPx.coerceAtLeast(1)
        val bg = params.preset.background
        val weatherMode = AgslShaders.weatherModeFor(params.telemetry.weather.snapshot)
        val accentArgb = params.preset.theme.accentArgb.toInt()

        val activeBackdropNode: RenderNode? = if (canvas.isHardwareAccelerated) {
            backdropNode.setPosition(0, 0, w, h)
            val rec = backdropNode.beginRecording(w, h)
            drawBackground(
                canvas = rec,
                width = w.toFloat(),
                height = h.toFloat(),
                config = bg,
                timeSec = params.timeSec,
                parallaxX = params.parallaxX,
                parallaxY = params.parallaxY,
                weatherMode = weatherMode,
                accentArgb = accentArgb
            )
            backdropNode.endRecording()
            canvas.drawRenderNode(backdropNode)
            backdropNode
        } else {
            drawBackground(
                canvas = canvas,
                width = w.toFloat(),
                height = h.toFloat(),
                config = bg,
                timeSec = params.timeSec,
                parallaxX = params.parallaxX,
                parallaxY = params.parallaxY,
                weatherMode = weatherMode,
                accentArgb = accentArgb
            )
            null
        }

        val modules = WallpaperHitTester.filterVisibleModules(
            modules = ProfileFallbackProjector.resolveModules(params.preset, params.profile),
            isLockScreen = params.isLockScreen
        )
        activeModuleIds.clear()
        val skipBlur = bg.type == BackgroundType.OLED_PURE_BLACK || bg.type == BackgroundType.SOLID_COLOR
        for (module in modules) {
            activeModuleIds.add(module.id)
            val rect = module.bounds.toCanvasRect(w.toFloat(), h.toFloat())
            cardRenderer.drawCard(
                canvas = canvas,
                left = rect.x,
                top = rect.y,
                right = rect.right,
                bottom = rect.bottom,
                density = params.density,
                theme = params.preset.theme,
                override = module.styleOverride,
                backdropNode = activeBackdropNode,
                moduleId = module.id,
                skipBlur = skipBlur
            )
            contentRenderer.drawContent(
                canvas = canvas,
                module = module,
                rect = rect,
                density = params.density,
                theme = params.preset.theme,
                telemetry = params.telemetry,
                nowEpochMs = params.nowEpochMs,
                hideNotificationText = params.hideNotificationText
            )
        }
        cardRenderer.pruneNodes(activeModuleIds)

        params.ripple?.let { drawRipple(canvas, it, params.timeSec, params.density, accentArgb) }
    }

    private fun drawBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        config: BackgroundConfig,
        timeSec: Float,
        parallaxX: Float,
        parallaxY: Float,
        weatherMode: Float,
        accentArgb: Int
    ) {
        when (config.type) {
            BackgroundType.OLED_PURE_BLACK -> {
                bgPaint.shader = null
                bgPaint.color = Color.BLACK
                canvas.drawRect(0f, 0f, width, height, bgPaint)
                if (config.oledEdgeGlow) {
                    val glowColor = Color.argb(46, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb))
                    val midColor = Color.argb(14, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb))
                    bgPaint.shader = RadialGradient(
                        width * 0.5f,
                        height * 1.04f,
                        max(width, height) * 0.65f,
                        intArrayOf(glowColor, midColor, Color.TRANSPARENT),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, width, height, bgPaint)
                    bgPaint.shader = null
                }
            }
            BackgroundType.SOLID_COLOR -> {
                bgPaint.shader = null
                bgPaint.color = config.primaryColorArgb.toInt()
                canvas.drawRect(0f, 0f, width, height, bgPaint)
            }
            BackgroundType.CUSTOM_IMAGE -> {
                val photo = config.imageUri?.takeIf { it.isNotBlank() }?.let { uri ->
                    PhotoRequest(
                        uri = uri,
                        width = width.roundToInt().coerceAtLeast(1),
                        height = height.roundToInt().coerceAtLeast(1)
                    )
                }
                val bitmap = photo?.let(photoLoad::get)
                when {
                    bitmap != null -> drawCenterCropBitmap(canvas, bitmap, width, height)
                    photo == null || photoLoad.hasFailed(photo) -> drawGradientFallback(canvas, width, height, config)
                    // Black until the photo is ready, so the fallback colours don't flash first.
                    else -> canvas.drawColor(Color.BLACK)
                }
            }
            BackgroundType.AURORA_SHADER,
            BackgroundType.LIQUID_GLASS,
            BackgroundType.MESH_GRADIENT,
            BackgroundType.WEATHER_LIVE,
            BackgroundType.PRISM_CAUSTICS,
            BackgroundType.CYBER_TOPO,
            BackgroundType.SILK_RIBBONS -> {
                val program = AgslShaders.programFor(config.type)
                val shader = if (program != null && canvas.isHardwareAccelerated) {
                    obtainShader(program)
                } else {
                    null
                }
                if (shader != null) {
                    val updated = runCatching {
                        AgslShaders.updateUniforms(
                            shader = shader,
                            width = width,
                            height = height,
                            timeSec = timeSec,
                            parallaxX = parallaxX,
                            parallaxY = parallaxY,
                            config = config,
                            program = program,
                            weatherMode = weatherMode
                        )
                    }.isSuccess
                    if (updated) {
                        bgPaint.shader = shader
                        canvas.drawRect(0f, 0f, width, height, bgPaint)
                    } else {
                        bgPaint.shader = null
                        drawGradientFallback(canvas, width, height, config)
                    }
                } else {
                    drawGradientFallback(canvas, width, height, config)
                }
            }
        }

        if (config.type != BackgroundType.OLED_PURE_BLACK) {
            val dim = config.dimAlpha.coerceIn(0f, 0.85f)
            if (dim > 0.005f) {
                scrimPaint.color = Color.argb((dim * 255f).roundToInt(), 0, 0, 0)
                canvas.drawRect(0f, 0f, width, height, scrimPaint)
            }
        }
    }

    private fun obtainShader(program: ShaderProgram): RuntimeShader? {
        if (cachedProgram != program || cachedShader == null) {
            cachedProgram = program
            cachedShader = AgslShaders.createShader(program)
        }
        return cachedShader
    }

    private fun drawGradientFallback(
        canvas: Canvas,
        width: Float,
        height: Float,
        config: BackgroundConfig
    ) {
        bgPaint.shader = LinearGradient(
            0f,
            0f,
            width,
            height,
            intArrayOf(
                config.primaryColorArgb.toInt(),
                config.secondaryColorArgb.toInt(),
                config.tertiaryColorArgb.toInt()
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, bgPaint)
    }

    private fun decodePhoto(photo: PhotoRequest): Bitmap? {
        val resolver = context?.contentResolver ?: return null
        val uri = photo.uri.toUri()
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(
                srcWidth = boundsOpts.outWidth,
                srcHeight = boundsOpts.outHeight,
                reqWidth = photo.width,
                reqHeight = photo.height
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    private fun drawCenterCropBitmap(canvas: Canvas, bitmap: Bitmap, width: Float, height: Float) {
        val scale = max(width / bitmap.width.coerceAtLeast(1), height / bitmap.height.coerceAtLeast(1))
        val scaledW = bitmap.width * scale
        val scaledH = bitmap.height * scale
        val left = (width - scaledW) / 2f
        val top = (height - scaledH) / 2f
        dstRect.set(left, top, left + scaledW, top + scaledH)
        canvas.drawBitmap(bitmap, null, dstRect, null)
    }

    private fun drawRipple(
        canvas: Canvas,
        ripple: TouchRippleState,
        timeSec: Float,
        density: Float,
        accentArgb: Int
    ) {
        val elapsed = (timeSec - ripple.startTimeSec).coerceIn(0f, RIPPLE_DURATION_SEC)
        if (elapsed >= RIPPLE_DURATION_SEC) return
        val progress = elapsed / RIPPLE_DURATION_SEC
        val radius = (18f + progress * 76f) * density
        val alpha = ((1f - progress) * 165f).roundToInt().coerceIn(0, 255)
        ripplePaint.strokeWidth = 2.5f * density * (1f - progress * 0.5f)
        ripplePaint.color = Color.argb(alpha, Color.red(accentArgb), Color.green(accentArgb), Color.blue(accentArgb))
        canvas.drawCircle(ripple.x, ripple.y, radius, ripplePaint)
    }

    companion object {
        const val RIPPLE_DURATION_SEC = 0.45f
        private const val MAX_DECODED_DIMENSION_PX = 4096

        private val mainHandler = Handler(Looper.getMainLooper())

        /** One at a time: two full-size photos in memory at once could exhaust it. */
        private val photoExecutor = Executors.newSingleThreadExecutor { task ->
            Thread(task, "PhotoBackground").apply { isDaemon = true }
        }

        internal fun calculateInSampleSize(
            srcWidth: Int,
            srcHeight: Int,
            reqWidth: Int,
            reqHeight: Int,
            maxDimension: Int = MAX_DECODED_DIMENSION_PX
        ): Int {
            if (srcWidth <= 0 || srcHeight <= 0) return 1
            val safeReqW = reqWidth.coerceAtLeast(1)
            val safeReqH = reqHeight.coerceAtLeast(1)
            var sampleSize = 1
            while ((srcWidth / (sampleSize * 2)) >= safeReqW &&
                (srcHeight / (sampleSize * 2)) >= safeReqH
            ) {
                sampleSize *= 2
            }
            while (max(srcWidth, srcHeight) / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}
