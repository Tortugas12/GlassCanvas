package com.glasscanvas.app.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Typeface
import com.glasscanvas.app.domain.model.UtilityAction
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object UtilityIconRenderer {

    private class Scratch {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val path = Path()
        val rect = RectF()
    }

    private val scratchLocal = ThreadLocal.withInitial { Scratch() }

    private const val DARK_GLYPH = 0xFF10131A.toInt()
    private val INACTIVE_PILL_BG = Color.argb(128, 38, 42, 52)
    private val INACTIVE_PILL_BORDER = Color.argb(55, 255, 255, 255)
    private val INACTIVE_GLYPH = Color.argb(220, 235, 240, 250)

    private const val BADGE_FILL_ARGB = 0xFFEF4444.toInt()
    private const val BADGE_OUTLINE_ARGB = 0xCC0D111A.toInt()

    fun formatBadgeCount(count: Int): String? = when {
        count <= 0 -> null
        count > 99 -> "99+"
        else -> count.toString()
    }

    fun drawUtilityTile(
        canvas: Canvas,
        action: UtilityAction,
        cx: Float,
        cy: Float,
        radius: Float,
        accentArgb: Int,
        isActive: Boolean,
        density: Float,
        badgeCount: Int = 0
    ) {
        if (radius <= 0f) return
        val s = scratchLocal.get() ?: Scratch()
        val glyphColor = drawPillBackground(
            canvas = canvas,
            s = s,
            cx = cx,
            cy = cy,
            radius = radius,
            accentArgb = accentArgb,
            isActive = isActive,
            isPopupLauncher = action.isPopupLauncher,
            density = density
        )
        drawUtilityGlyph(
            canvas = canvas,
            s = s,
            action = action,
            cx = cx,
            cy = cy,
            iconRadius = radius * 0.50f,
            color = glyphColor
        )
        val badgeText = formatBadgeCount(badgeCount)
        if (badgeText != null) {
            drawCountBadge(
                canvas = canvas,
                s = s,
                text = badgeText,
                cx = cx + radius * 0.68f,
                cy = cy - radius * 0.68f,
                tileRadius = radius,
                density = density
            )
        }
    }

    private fun drawCountBadge(
        canvas: Canvas,
        s: Scratch,
        text: String,
        cx: Float,
        cy: Float,
        tileRadius: Float,
        density: Float
    ) {
        val textSize = (tileRadius * 0.44f).coerceIn(8.5f * density, 11.5f * density)
        s.textPaint.textSize = textSize
        s.textPaint.color = Color.WHITE
        val textW = s.textPaint.measureText(text)
        val badgeH = (textSize * 1.55f).coerceAtLeast(15f * density)
        val badgeW = maxOf(badgeH, textW + badgeH * 0.52f)
        val corner = badgeH * 0.5f

        s.rect.set(
            cx - badgeW * 0.5f,
            cy - badgeH * 0.5f,
            cx + badgeW * 0.5f,
            cy + badgeH * 0.5f
        )
        s.fillPaint.color = BADGE_FILL_ARGB
        canvas.drawRoundRect(s.rect, corner, corner, s.fillPaint)

        s.strokePaint.color = BADGE_OUTLINE_ARGB
        s.strokePaint.strokeWidth = (1.25f * density).coerceAtLeast(1f)
        canvas.drawRoundRect(s.rect, corner, corner, s.strokePaint)

        val fm = s.textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, cx, baseline, s.textPaint)
    }

    fun drawQsTile(
        canvas: Canvas,
        iconBitmap: Bitmap?,
        label: String,
        cx: Float,
        cy: Float,
        radius: Float,
        accentArgb: Int,
        isActive: Boolean,
        density: Float
    ) {
        if (radius <= 0f) return
        val s = scratchLocal.get() ?: Scratch()
        val glyphColor = drawPillBackground(
            canvas = canvas,
            s = s,
            cx = cx,
            cy = cy,
            radius = radius,
            accentArgb = accentArgb,
            isActive = isActive,
            isPopupLauncher = false,
            density = density
        )
        if (iconBitmap != null && !iconBitmap.isRecycled) {
            val iconR = radius * 0.54f
            s.rect.set(cx - iconR, cy - iconR, cx + iconR, cy + iconR)
            s.bitmapPaint.colorFilter = PorterDuffColorFilter(glyphColor, PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(iconBitmap, null, s.rect, s.bitmapPaint)
            s.bitmapPaint.colorFilter = null
        } else {
            val initials = label.trim().take(2).uppercase().ifBlank { "QS" }
            s.textPaint.color = glyphColor
            s.textPaint.textSize = (radius * 0.72f).coerceAtLeast(10f)
            canvas.drawText(initials, cx, cy + s.textPaint.textSize * 0.35f, s.textPaint)
        }
    }

    fun drawSearchGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        iconRadius: Float,
        color: Int
    ) {
        val s = scratchLocal.get() ?: Scratch()
        drawSearch(canvas, s, cx, cy, iconRadius, color)
    }

    private fun drawPillBackground(
        canvas: Canvas,
        s: Scratch,
        cx: Float,
        cy: Float,
        radius: Float,
        accentArgb: Int,
        isActive: Boolean,
        isPopupLauncher: Boolean,
        density: Float
    ): Int {
        val r = Color.red(accentArgb)
        val g = Color.green(accentArgb)
        val b = Color.blue(accentArgb)

        return when {
            isPopupLauncher -> {
                s.fillPaint.color = Color.argb(72, r, g, b)
                canvas.drawCircle(cx, cy, radius, s.fillPaint)
                s.strokePaint.color = Color.argb(215, r, g, b)
                s.strokePaint.strokeWidth = (1.25f * density).coerceAtLeast(1f)
                canvas.drawCircle(cx, cy, radius - s.strokePaint.strokeWidth * 0.5f, s.strokePaint)
                Color.WHITE
            }
            isActive -> {
                s.fillPaint.color = Color.argb(230, r, g, b)
                canvas.drawCircle(cx, cy, radius, s.fillPaint)
                contrastGlyphColor(r, g, b)
            }
            else -> {
                s.fillPaint.color = INACTIVE_PILL_BG
                canvas.drawCircle(cx, cy, radius, s.fillPaint)
                s.strokePaint.color = INACTIVE_PILL_BORDER
                s.strokePaint.strokeWidth = (1f * density).coerceAtLeast(1f)
                canvas.drawCircle(cx, cy, radius - s.strokePaint.strokeWidth * 0.5f, s.strokePaint)
                INACTIVE_GLYPH
            }
        }
    }

    private fun contrastGlyphColor(r: Int, g: Int, b: Int): Int {
        val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        return if (luma > 0.62f) DARK_GLYPH else Color.WHITE
    }

    private fun drawUtilityGlyph(
        canvas: Canvas,
        s: Scratch,
        action: UtilityAction,
        cx: Float,
        cy: Float,
        iconRadius: Float,
        color: Int
    ) {
        val sw = (iconRadius * 0.17f).coerceAtLeast(1.6f)
        s.strokePaint.color = color
        s.strokePaint.strokeWidth = sw
        s.fillPaint.color = color

        when (action) {
            UtilityAction.FLASHLIGHT -> drawFlashlight(canvas, s, cx, cy, iconRadius)
            UtilityAction.WIFI_PANEL -> drawWifi(canvas, s, cx, cy, iconRadius)
            UtilityAction.BLUETOOTH_SETTINGS -> drawBluetooth(canvas, s, cx, cy, iconRadius)
            UtilityAction.VOLUME_PANEL -> drawVolume(canvas, s, cx, cy, iconRadius)
            UtilityAction.SYSTEM_SETTINGS -> drawGear(canvas, s, cx, cy, iconRadius)
            UtilityAction.CAMERA -> drawCamera(canvas, s, cx, cy, iconRadius)
            UtilityAction.GLASS_EDITOR -> drawPencil(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_MEDIA_HUB -> drawMusicNote(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_WEATHER -> drawWeather(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_NOTIFICATIONS -> drawBell(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_SYSTEM_STATS -> drawGauge(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_CALENDAR -> drawCalendar(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_NOTES -> drawNotes(canvas, s, cx, cy, iconRadius)
            UtilityAction.DND_TOGGLE -> drawDnd(canvas, s, cx, cy, iconRadius)
            UtilityAction.LOCATION_SETTINGS -> drawLocationPin(canvas, s, cx, cy, iconRadius)
            UtilityAction.AUTO_ROTATE -> drawAutoRotate(canvas, s, cx, cy, iconRadius)
            UtilityAction.POWER_SAVER -> drawPowerSaver(canvas, s, cx, cy, iconRadius)
            UtilityAction.AIRPLANE_MODE -> drawAirplane(canvas, s, cx, cy, iconRadius)
            UtilityAction.VPN_SETTINGS -> drawVpnShield(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_BATTERY -> drawBatteryBolt(canvas, s, cx, cy, iconRadius)
            UtilityAction.OPEN_GLOBAL_SEARCH -> drawSearch(canvas, s, cx, cy, iconRadius, color)
            UtilityAction.OPEN_ALARMS -> drawAlarmClock(canvas, s, cx, cy, iconRadius)
        }
    }

    private fun drawWifi(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val baseY = cy + r * 0.52f
        canvas.drawCircle(cx, baseY, r * 0.14f, s.fillPaint)
        for (scale in listOf(0.45f, 0.78f, 1.10f)) {
            val ar = r * scale
            s.rect.set(cx - ar, baseY - ar, cx + ar, baseY + ar)
            canvas.drawArc(s.rect, -135f, 90f, false, s.strokePaint)
        }
    }

    private fun drawBluetooth(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val p = s.path
        p.reset()
        p.moveTo(cx - r * 0.38f, cy - r * 0.36f)
        p.lineTo(cx + r * 0.36f, cy + r * 0.36f)
        p.lineTo(cx, cy + r * 0.78f)
        p.lineTo(cx, cy - r * 0.78f)
        p.lineTo(cx + r * 0.36f, cy - r * 0.36f)
        p.lineTo(cx - r * 0.38f, cy + r * 0.36f)
        canvas.drawPath(p, s.strokePaint)
    }

    private fun drawFlashlight(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        // Beam rays
        canvas.drawLine(cx, cy - r * 0.85f, cx, cy - r * 0.56f, s.strokePaint)
        canvas.drawLine(cx - r * 0.44f, cy - r * 0.74f, cx - r * 0.28f, cy - r * 0.52f, s.strokePaint)
        canvas.drawLine(cx + r * 0.44f, cy - r * 0.74f, cx + r * 0.28f, cy - r * 0.52f, s.strokePaint)
        // Torch head & handle
        val p = s.path
        p.reset()
        p.moveTo(cx - r * 0.36f, cy - r * 0.32f)
        p.lineTo(cx + r * 0.36f, cy - r * 0.32f)
        p.lineTo(cx + r * 0.20f, cy + r * 0.04f)
        p.lineTo(cx + r * 0.20f, cy + r * 0.80f)
        p.lineTo(cx - r * 0.20f, cy + r * 0.80f)
        p.lineTo(cx - r * 0.20f, cy + r * 0.04f)
        p.close()
        canvas.drawPath(p, s.strokePaint)
    }

    private fun drawVpnShield(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val p = s.path
        p.reset()
        p.moveTo(cx, cy - r * 0.78f)
        p.lineTo(cx + r * 0.64f, cy - r * 0.46f)
        p.lineTo(cx + r * 0.58f, cy + r * 0.14f)
        p.quadTo(cx + r * 0.36f, cy + r * 0.62f, cx, cy + r * 0.82f)
        p.quadTo(cx - r * 0.36f, cy + r * 0.62f, cx - r * 0.58f, cy + r * 0.14f)
        p.lineTo(cx - r * 0.64f, cy - r * 0.46f)
        p.close()
        canvas.drawPath(p, s.strokePaint)
        // Keyhole dot + stem
        canvas.drawCircle(cx, cy - r * 0.08f, r * 0.14f, s.fillPaint)
        canvas.drawLine(cx, cy + r * 0.04f, cx, cy + r * 0.36f, s.strokePaint)
    }

    private fun drawDnd(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx, cy, r * 0.74f, s.strokePaint)
        canvas.drawLine(cx - r * 0.38f, cy, cx + r * 0.38f, cy, s.strokePaint)
    }

    private fun drawLocationPin(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val p = s.path
        p.reset()
        p.moveTo(cx, cy + r * 0.84f)
        p.cubicTo(cx - r * 0.68f, cy + r * 0.20f, cx - r * 0.68f, cy - r * 0.72f, cx, cy - r * 0.76f)
        p.cubicTo(cx + r * 0.68f, cy - r * 0.72f, cx + r * 0.68f, cy + r * 0.20f, cx, cy + r * 0.84f)
        p.close()
        canvas.drawPath(p, s.strokePaint)
        canvas.drawCircle(cx, cy - r * 0.16f, r * 0.20f, s.fillPaint)
    }

    private fun drawAutoRotate(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val ar = r * 0.68f
        s.rect.set(cx - ar, cy - ar, cx + ar, cy + ar)
        canvas.drawArc(s.rect, -160f, 130f, false, s.strokePaint)
        canvas.drawArc(s.rect, 20f, 130f, false, s.strokePaint)
        // Arrowheads
        val tip1X = cx + ar * cos(-30.0 * PI / 180.0).toFloat()
        val tip1Y = cy + ar * sin(-30.0 * PI / 180.0).toFloat()
        canvas.drawLine(tip1X, tip1Y, tip1X - r * 0.22f, tip1Y - r * 0.04f, s.strokePaint)
        canvas.drawLine(tip1X, tip1Y, tip1X - r * 0.02f, tip1Y - r * 0.22f, s.strokePaint)

        val tip2X = cx + ar * cos(150.0 * PI / 180.0).toFloat()
        val tip2Y = cy + ar * sin(150.0 * PI / 180.0).toFloat()
        canvas.drawLine(tip2X, tip2Y, tip2X + r * 0.22f, tip2Y + r * 0.04f, s.strokePaint)
        canvas.drawLine(tip2X, tip2Y, tip2X + r * 0.02f, tip2Y + r * 0.22f, s.strokePaint)
    }

    private fun drawPowerSaver(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        s.rect.set(cx - r * 0.44f, cy - r * 0.58f, cx + r * 0.44f, cy + r * 0.78f)
        canvas.drawRoundRect(s.rect, r * 0.16f, r * 0.16f, s.strokePaint)
        s.rect.set(cx - r * 0.18f, cy - r * 0.78f, cx + r * 0.18f, cy - r * 0.58f)
        canvas.drawRect(s.rect, s.fillPaint)
        // Leaf/plus energy mark
        val p = s.path
        p.reset()
        p.moveTo(cx - r * 0.14f, cy + r * 0.36f)
        p.quadTo(cx - r * 0.18f, cy - r * 0.14f, cx + r * 0.22f, cy - r * 0.24f)
        p.quadTo(cx + r * 0.20f, cy + r * 0.24f, cx - r * 0.14f, cy + r * 0.36f)
        canvas.drawPath(p, s.fillPaint)
    }

    private fun drawAirplane(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val p = s.path
        p.reset()
        p.moveTo(cx, cy - r * 0.84f)
        p.lineTo(cx + r * 0.14f, cy - r * 0.24f)
        p.lineTo(cx + r * 0.82f, cy + r * 0.12f)
        p.lineTo(cx + r * 0.82f, cy + r * 0.28f)
        p.lineTo(cx + r * 0.14f, cy + r * 0.12f)
        p.lineTo(cx + r * 0.12f, cy + r * 0.54f)
        p.lineTo(cx + r * 0.36f, cy + r * 0.74f)
        p.lineTo(cx + r * 0.36f, cy + r * 0.84f)
        p.lineTo(cx, cy + r * 0.72f)
        p.lineTo(cx - r * 0.36f, cy + r * 0.84f)
        p.lineTo(cx - r * 0.36f, cy + r * 0.74f)
        p.lineTo(cx - r * 0.12f, cy + r * 0.54f)
        p.lineTo(cx - r * 0.14f, cy + r * 0.12f)
        p.lineTo(cx - r * 0.82f, cy + r * 0.28f)
        p.lineTo(cx - r * 0.82f, cy + r * 0.12f)
        p.lineTo(cx - r * 0.14f, cy - r * 0.24f)
        p.close()
        canvas.drawPath(p, s.fillPaint)
    }

    private fun drawVolume(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val p = s.path
        p.reset()
        p.moveTo(cx - r * 0.68f, cy - r * 0.22f)
        p.lineTo(cx - r * 0.34f, cy - r * 0.22f)
        p.lineTo(cx + r * 0.08f, cy - r * 0.58f)
        p.lineTo(cx + r * 0.08f, cy + r * 0.58f)
        p.lineTo(cx - r * 0.34f, cy + r * 0.22f)
        p.lineTo(cx - r * 0.68f, cy + r * 0.22f)
        p.close()
        canvas.drawPath(p, s.fillPaint)
        s.rect.set(cx - r * 0.08f, cy - r * 0.38f, cx + r * 0.44f, cy + r * 0.38f)
        canvas.drawArc(s.rect, -50f, 100f, false, s.strokePaint)
        s.rect.set(cx - r * 0.10f, cy - r * 0.66f, cx + r * 0.72f, cy + r * 0.66f)
        canvas.drawArc(s.rect, -50f, 100f, false, s.strokePaint)
    }

    private fun drawGear(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx, cy, r * 0.46f, s.strokePaint)
        canvas.drawCircle(cx, cy, r * 0.18f, s.fillPaint)
        for (i in 0 until 8) {
            val angle = i * (PI / 4.0)
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            canvas.drawLine(cx + dx * r * 0.54f, cy + dy * r * 0.54f, cx + dx * r * 0.78f, cy + dy * r * 0.78f, s.strokePaint)
        }
    }

    private fun drawCamera(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        s.rect.set(cx - r * 0.74f, cy - r * 0.38f, cx + r * 0.74f, cy + r * 0.58f)
        canvas.drawRoundRect(s.rect, r * 0.18f, r * 0.18f, s.strokePaint)
        s.rect.set(cx - r * 0.26f, cy - r * 0.58f, cx + r * 0.26f, cy - r * 0.38f)
        canvas.drawRoundRect(s.rect, r * 0.08f, r * 0.08f, s.fillPaint)
        canvas.drawCircle(cx, cy + r * 0.10f, r * 0.24f, s.strokePaint)
    }

    private fun drawPencil(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val p = s.path
        p.reset()
        p.moveTo(cx - r * 0.58f, cy + r * 0.58f)
        p.lineTo(cx - r * 0.44f, cy + r * 0.12f)
        p.lineTo(cx + r * 0.34f, cy - r * 0.66f)
        p.lineTo(cx + r * 0.66f, cy - r * 0.34f)
        p.lineTo(cx - r * 0.12f, cy + r * 0.44f)
        p.close()
        canvas.drawPath(p, s.strokePaint)
    }

    private fun drawMusicNote(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx - r * 0.22f, cy + r * 0.44f, r * 0.22f, s.fillPaint)
        val p = s.path
        p.reset()
        p.moveTo(cx - r * 0.04f, cy + r * 0.44f)
        p.lineTo(cx - r * 0.04f, cy - r * 0.64f)
        p.lineTo(cx + r * 0.46f, cy - r * 0.42f)
        canvas.drawPath(p, s.strokePaint)
    }

    private fun drawWeather(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx + r * 0.22f, cy - r * 0.22f, r * 0.28f, s.strokePaint)
        s.rect.set(cx - r * 0.64f, cy - r * 0.04f, cx + r * 0.42f, cy + r * 0.58f)
        canvas.drawRoundRect(s.rect, r * 0.30f, r * 0.30f, s.fillPaint)
    }

    private fun drawBell(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val p = s.path
        p.reset()
        p.moveTo(cx - r * 0.56f, cy + r * 0.34f)
        p.lineTo(cx - r * 0.42f, cy + r * 0.14f)
        p.lineTo(cx - r * 0.42f, cy - r * 0.18f)
        p.quadTo(cx - r * 0.42f, cy - r * 0.64f, cx, cy - r * 0.64f)
        p.quadTo(cx + r * 0.42f, cy - r * 0.64f, cx + r * 0.42f, cy - r * 0.18f)
        p.lineTo(cx + r * 0.42f, cy + r * 0.14f)
        p.lineTo(cx + r * 0.56f, cy + r * 0.34f)
        p.close()
        canvas.drawPath(p, s.strokePaint)
        canvas.drawCircle(cx, cy + r * 0.58f, r * 0.12f, s.fillPaint)
    }

    private fun drawGauge(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val ar = r * 0.72f
        s.rect.set(cx - ar, cy - ar * 0.75f, cx + ar, cy + ar * 1.1f)
        canvas.drawArc(s.rect, 195f, 150f, false, s.strokePaint)
        canvas.drawCircle(cx, cy + r * 0.24f, r * 0.13f, s.fillPaint)
        canvas.drawLine(cx, cy + r * 0.24f, cx + r * 0.42f, cy - r * 0.24f, s.strokePaint)
    }

    private fun drawCalendar(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        s.rect.set(cx - r * 0.64f, cy - r * 0.50f, cx + r * 0.64f, cy + r * 0.66f)
        canvas.drawRoundRect(s.rect, r * 0.16f, r * 0.16f, s.strokePaint)
        canvas.drawLine(cx - r * 0.64f, cy - r * 0.14f, cx + r * 0.64f, cy - r * 0.14f, s.strokePaint)
        canvas.drawLine(cx - r * 0.30f, cy - r * 0.70f, cx - r * 0.30f, cy - r * 0.44f, s.strokePaint)
        canvas.drawLine(cx + r * 0.30f, cy - r * 0.70f, cx + r * 0.30f, cy - r * 0.44f, s.strokePaint)
        canvas.drawCircle(cx - r * 0.24f, cy + r * 0.22f, r * 0.09f, s.fillPaint)
        canvas.drawCircle(cx + r * 0.24f, cy + r * 0.22f, r * 0.09f, s.fillPaint)
    }

    private fun drawNotes(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        s.rect.set(cx - r * 0.56f, cy - r * 0.68f, cx + r * 0.56f, cy + r * 0.68f)
        canvas.drawRoundRect(s.rect, r * 0.16f, r * 0.16f, s.strokePaint)
        canvas.drawLine(cx - r * 0.30f, cy - r * 0.24f, cx + r * 0.30f, cy - r * 0.24f, s.strokePaint)
        canvas.drawLine(cx - r * 0.30f, cy + r * 0.06f, cx + r * 0.30f, cy + r * 0.06f, s.strokePaint)
        canvas.drawLine(cx - r * 0.30f, cy + r * 0.36f, cx + r * 0.10f, cy + r * 0.36f, s.strokePaint)
    }

    private fun drawBatteryBolt(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        s.rect.set(cx - r * 0.46f, cy - r * 0.54f, cx + r * 0.46f, cy + r * 0.76f)
        canvas.drawRoundRect(s.rect, r * 0.16f, r * 0.16f, s.strokePaint)
        s.rect.set(cx - r * 0.18f, cy - r * 0.74f, cx + r * 0.18f, cy - r * 0.54f)
        canvas.drawRect(s.rect, s.fillPaint)
        val p = s.path
        p.reset()
        p.moveTo(cx + r * 0.08f, cy - r * 0.28f)
        p.lineTo(cx - r * 0.20f, cy + r * 0.14f)
        p.lineTo(cx + r * 0.02f, cy + r * 0.14f)
        p.lineTo(cx - r * 0.08f, cy + r * 0.54f)
        p.lineTo(cx + r * 0.22f, cy + r * 0.04f)
        p.lineTo(cx, cy + r * 0.04f)
        p.close()
        canvas.drawPath(p, s.fillPaint)
    }

    private fun drawSearch(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float, color: Int) {
        s.strokePaint.color = color
        s.strokePaint.strokeWidth = (r * 0.20f).coerceAtLeast(1.8f)
        val lensCx = cx - r * 0.14f
        val lensCy = cy - r * 0.14f
        val lensR = r * 0.48f
        canvas.drawCircle(lensCx, lensCy, lensR, s.strokePaint)
        val startOffset = lensR * 0.72f
        canvas.drawLine(
            lensCx + startOffset,
            lensCy + startOffset,
            cx + r * 0.72f,
            cy + r * 0.72f,
            s.strokePaint
        )
    }

    private fun drawAlarmClock(canvas: Canvas, s: Scratch, cx: Float, cy: Float, r: Float) {
        val dialR = r * 0.64f
        val dialCy = cy + r * 0.08f
        canvas.drawCircle(cx, dialCy, dialR, s.strokePaint)
        // Top alarm bells
        canvas.drawLine(cx - r * 0.70f, cy - r * 0.50f, cx - r * 0.36f, cy - r * 0.76f, s.strokePaint)
        canvas.drawLine(cx + r * 0.36f, cy - r * 0.76f, cx + r * 0.70f, cy - r * 0.50f, s.strokePaint)
        // Clock hands
        canvas.drawLine(cx, dialCy, cx, dialCy - dialR * 0.54f, s.strokePaint)
        canvas.drawLine(cx, dialCy, cx + dialR * 0.42f, dialCy + dialR * 0.24f, s.strokePaint)
    }
}
