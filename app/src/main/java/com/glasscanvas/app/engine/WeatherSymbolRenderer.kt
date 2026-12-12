package com.glasscanvas.app.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object WeatherSymbolRenderer {

    private class Scratch {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        val rect = RectF()
    }

    private val scratchLocal = ThreadLocal.withInitial { Scratch() }

    private const val SUN_GOLD = 0xFFFBBF24.toInt()
    private const val SUN_CORE = 0xFFFEF08A.toInt()
    private const val MOON_SILVER = 0xFFE2E8F0.toInt()
    private const val BOLT_AMBER = 0xFFFACC15.toInt()

    fun drawSymbol(
        canvas: Canvas,
        iconKey: String,
        cx: Float,
        cy: Float,
        radius: Float,
        accentArgb: Int,
        primaryArgb: Int
    ) {
        if (radius <= 0f) return
        val s = scratchLocal.get() ?: Scratch()
        when (iconKey) {
            "sun" -> drawSun(canvas, s, cx, cy, radius)
            "moon" -> drawMoon(canvas, s, cx, cy, radius)
            "partly_cloudy", "partly_cloudy_day" -> {
                drawSun(canvas, s, cx + radius * 0.24f, cy - radius * 0.22f, radius * 0.56f)
                drawCloud(canvas, s, cx - radius * 0.08f, cy + radius * 0.16f, radius * 0.78f, primaryArgb, isStorm = false)
            }
            "moon_cloud", "partly_cloudy_night" -> {
                drawMoon(canvas, s, cx + radius * 0.26f, cy - radius * 0.22f, radius * 0.52f)
                drawCloud(canvas, s, cx - radius * 0.08f, cy + radius * 0.16f, radius * 0.78f, primaryArgb, isStorm = false)
            }
            "fog" -> {
                drawCloud(canvas, s, cx, cy - radius * 0.18f, radius * 0.74f, primaryArgb, isStorm = false)
                drawMistBars(canvas, s, cx, cy + radius * 0.34f, radius, primaryArgb)
            }
            "rain", "drizzle" -> {
                drawCloud(canvas, s, cx, cy - radius * 0.18f, radius * 0.78f, primaryArgb, isStorm = false)
                drawRainDrops(canvas, s, cx, cy + radius * 0.34f, radius, accentArgb, count = if (iconKey == "drizzle") 3 else 4)
            }
            "sleet" -> {
                drawCloud(canvas, s, cx, cy - radius * 0.18f, radius * 0.78f, primaryArgb, isStorm = false)
                drawRainDrops(canvas, s, cx - radius * 0.12f, cy + radius * 0.34f, radius * 0.9f, accentArgb, count = 2)
                drawSnowflake(canvas, s, cx + radius * 0.28f, cy + radius * 0.42f, radius * 0.18f, primaryArgb)
            }
            "snow" -> {
                drawCloud(canvas, s, cx, cy - radius * 0.20f, radius * 0.76f, primaryArgb, isStorm = false)
                val flY = cy + radius * 0.40f
                val flR = radius * 0.16f
                drawSnowflake(canvas, s, cx - radius * 0.34f, flY, flR, primaryArgb)
                drawSnowflake(canvas, s, cx, flY + radius * 0.10f, flR * 1.1f, primaryArgb)
                drawSnowflake(canvas, s, cx + radius * 0.34f, flY, flR, primaryArgb)
            }
            "storm" -> {
                drawCloud(canvas, s, cx, cy - radius * 0.22f, radius * 0.80f, primaryArgb, isStorm = true)
                drawLightningBolt(canvas, s, cx, cy + radius * 0.32f, radius * 0.56f)
                drawRainDrops(canvas, s, cx + radius * 0.30f, cy + radius * 0.34f, radius * 0.75f, accentArgb, count = 2)
            }
            "cloud" -> drawCloud(canvas, s, cx, cy + radius * 0.04f, radius * 0.86f, primaryArgb, isStorm = false)
            else -> drawCloud(canvas, s, cx, cy + radius * 0.04f, radius * 0.86f, primaryArgb, isStorm = false)
        }
    }

    private fun drawSun(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        // Soft radial halo
        s.fillPaint.shader = RadialGradient(
            cx,
            cy,
            r,
            intArrayOf(
                applyAlpha(SUN_GOLD, 0.48f),
                applyAlpha(SUN_GOLD, 0.12f),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.35f, 0.72f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, s.fillPaint)
        s.fillPaint.shader = null

        // 8 crisp rays
        s.strokePaint.color = applyAlpha(SUN_GOLD, 0.90f)
        s.strokePaint.strokeWidth = (r * 0.10f).coerceAtLeast(1.5f)
        val inner = r * 0.60f
        val outer = r * 0.88f
        for (i in 0 until 8) {
            val angle = i * (PI / 4.0)
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            canvas.drawLine(cx + dx * inner, cy + dy * inner, cx + dx * outer, cy + dy * outer, s.strokePaint)
        }

        // Warm gold disc + bright center highlight
        s.fillPaint.color = SUN_GOLD
        canvas.drawCircle(cx, cy, r * 0.46f, s.fillPaint)
        s.fillPaint.color = applyAlpha(SUN_CORE, 0.72f)
        canvas.drawCircle(cx - r * 0.10f, cy - r * 0.10f, r * 0.24f, s.fillPaint)
    }

    private fun drawMoon(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        // Soft silver glow
        s.fillPaint.shader = RadialGradient(
            cx,
            cy,
            r,
            intArrayOf(applyAlpha(MOON_SILVER, 0.28f), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, s.fillPaint)
        s.fillPaint.shader = null

        // Crescent moon via vector path (hardware-safe, no CLEAR xfermode)
        val bodyR = r * 0.56f
        s.path.reset()
        s.rect.set(cx - bodyR, cy - bodyR, cx + bodyR, cy + bodyR)
        s.path.arcTo(s.rect, 35f, 250f, true)
        val innerCx = cx + bodyR * 0.42f
        val innerCy = cy - bodyR * 0.16f
        val innerR = bodyR * 0.82f
        s.rect.set(innerCx - innerR, innerCy - innerR, innerCx + innerR, innerCy + innerR)
        s.path.arcTo(s.rect, 235f, -150f, false)
        s.path.close()
        s.fillPaint.color = MOON_SILVER
        canvas.drawPath(s.path, s.fillPaint)

        // Small stars
        drawSparkleStar(canvas, s, cx + r * 0.48f, cy - r * 0.44f, r * 0.14f, MOON_SILVER)
        drawSparkleStar(canvas, s, cx + r * 0.62f, cy + r * 0.04f, r * 0.09f, applyAlpha(MOON_SILVER, 0.80f))
    }

    private fun drawSparkleStar(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float, color: Int) {
        s.fillPaint.color = color
        s.path.reset()
        val mid = r * 0.28f
        s.path.moveTo(cx, cy - r)
        s.path.lineTo(cx + mid, cy - mid)
        s.path.lineTo(cx + r, cy)
        s.path.lineTo(cx + mid, cy + mid)
        s.path.lineTo(cx, cy + r)
        s.path.lineTo(cx - mid, cy + mid)
        s.path.lineTo(cx - r, cy)
        s.path.lineTo(cx - mid, cy - mid)
        s.path.close()
        canvas.drawPath(s.path, s.fillPaint)
    }

    private fun drawCloud(
        canvas: Canvas,
        s: Scratch,
        cx: Float,
        cy: Float,
        r: Float,
        primaryArgb: Int,
        isStorm: Boolean
    ) {
        val backAlpha = if (isStorm) 0.42f else 0.36f
        val frontAlpha = if (isStorm) 0.72f else 0.90f

        // Back shadow puff
        s.fillPaint.color = applyAlpha(primaryArgb, backAlpha)
        canvas.drawCircle(cx + r * 0.24f, cy - r * 0.18f, r * 0.36f, s.fillPaint)

        // Foreground layered puffs + flat rounded base
        s.fillPaint.color = applyAlpha(primaryArgb, frontAlpha)
        canvas.drawCircle(cx - r * 0.30f, cy + r * 0.04f, r * 0.30f, s.fillPaint)
        canvas.drawCircle(cx - r * 0.04f, cy - r * 0.12f, r * 0.38f, s.fillPaint)
        canvas.drawCircle(cx + r * 0.32f, cy + r * 0.06f, r * 0.28f, s.fillPaint)

        s.rect.set(cx - r * 0.60f, cy - r * 0.04f, cx + r * 0.60f, cy + r * 0.34f)
        canvas.drawRoundRect(s.rect, r * 0.20f, r * 0.20f, s.fillPaint)
    }

    private fun drawRainDrops(
        canvas: Canvas,
        s: Scratch,
        cx: Float,
        cy: Float,
        r: Float,
        accentArgb: Int,
        count: Int
    ) {
        s.strokePaint.color = applyAlpha(accentArgb, 0.92f)
        s.strokePaint.strokeWidth = (r * 0.11f).coerceAtLeast(1.6f)
        val spacing = r * 0.30f
        val startX = cx - spacing * (count - 1) * 0.5f
        val lenY = r * 0.28f
        val slantX = r * 0.10f
        for (i in 0 until count) {
            val x = startX + i * spacing
            val yOff = if (i % 2 == 1) r * 0.10f else 0f
            canvas.drawLine(x, cy + yOff, x - slantX, cy + yOff + lenY, s.strokePaint)
        }
    }

    private fun drawLightningBolt(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        s.path.reset()
        s.path.moveTo(cx + r * 0.08f, cy - r * 0.52f)
        s.path.lineTo(cx - r * 0.28f, cy + r * 0.04f)
        s.path.lineTo(cx + r * 0.02f, cy + r * 0.04f)
        s.path.lineTo(cx - r * 0.14f, cy + r * 0.62f)
        s.path.lineTo(cx + r * 0.32f, cy - r * 0.08f)
        s.path.lineTo(cx + r * 0.02f, cy - r * 0.08f)
        s.path.close()
        s.fillPaint.color = BOLT_AMBER
        canvas.drawPath(s.path, s.fillPaint)
    }

    private fun drawSnowflake(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float, primaryArgb: Int) {
        s.strokePaint.color = applyAlpha(primaryArgb, 0.92f)
        s.strokePaint.strokeWidth = (r * 0.24f).coerceAtLeast(1.2f)
        for (i in 0 until 3) {
            val angle = i * (PI / 3.0)
            val dx = cos(angle).toFloat() * r
            val dy = sin(angle).toFloat() * r
            canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, s.strokePaint)
        }
    }

    private fun drawMistBars(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float, primaryArgb: Int) {
        s.strokePaint.strokeWidth = (r * 0.10f).coerceAtLeast(1.5f)
        val widths = floatArrayOf(0.58f, 0.46f, 0.52f)
        val offsets = floatArrayOf(-0.04f, 0.08f, -0.02f)
        val alphas = floatArrayOf(0.72f, 0.54f, 0.38f)
        for (i in 0 until 3) {
            val y = cy + i * (r * 0.18f)
            val halfW = r * widths[i]
            val shift = r * offsets[i]
            s.strokePaint.color = applyAlpha(primaryArgb, alphas[i])
            canvas.drawLine(cx - halfW + shift, y, cx + halfW + shift, y, s.strokePaint)
        }
    }

    private fun applyAlpha(argb: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(argb), Color.green(argb), Color.blue(argb))
    }
}
