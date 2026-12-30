package com.glasscanvas.app.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import com.glasscanvas.app.data.telemetry.DockIconCache
import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.FontFamilyChoice
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.StatsDisplayStyle
import com.glasscanvas.app.domain.model.TextAlignChoice
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.domain.model.WeatherIconStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private const val STATS_LABEL_DP = 11f
private const val STATS_BAR_GAP_DP = 4f
private const val STATS_BAR_DP = 5f
private const val STATS_FOOTER_DP = 16f

/** Which parts of the stats card fit: the footer gives way first, then the last rows. */
internal data class StatsBarFit(val rows: Int, val showFooter: Boolean) {
    companion object {
        fun of(
            requestedRows: Int,
            wantsFooter: Boolean,
            availableHeight: Float,
            minRowHeight: Float,
            footerHeight: Float
        ): StatsBarFit {
            val fitsWithFooter = requestedRows * minRowHeight + footerHeight <= availableHeight
            val rowsThatFit = (availableHeight / minRowHeight).toInt()
            return StatsBarFit(
                rows = rowsThatFit.coerceIn(1, requestedRows.coerceAtLeast(1)),
                showFooter = wantsFooter && fitsWithFooter
            )
        }
    }
}

class ModuleContentRenderer(
    private val dockIconCache: DockIconCache? = null
) {

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tempRect = RectF()
    private val tempSrcRect = Rect()
    private val iconClipPath = Path()

    fun drawContent(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        theme: ThemeConfig,
        telemetry: TelemetrySnapshot,
        nowEpochMs: Long,
        hideNotificationText: Boolean = false
    ) {
        val override = module.styleOverride
        val primary = (override.customTextPrimaryArgb ?: theme.textPrimaryArgb).toInt()
        val secondary = (override.customTextSecondaryArgb ?: theme.textSecondaryArgb).toInt()
        val accent = (override.customAccentArgb ?: theme.accentArgb).toInt()
        val scale = (override.customFontScale ?: theme.fontScale).coerceIn(0.75f, 1.4f)
        val fontFamily = override.customFontFamily ?: theme.fontFamily
        val textAlign = override.textAlign ?: theme.textAlign

        applyFontAndAlignment(fontFamily, textAlign)

        canvas.withClip(rect.x, rect.y, rect.right, rect.bottom) {
            when (module.type) {
                ModuleType.CLOCK -> drawClock(this, module, rect, density, scale, primary, secondary, textAlign, nowEpochMs)
                ModuleType.CALENDAR_DATE -> drawCalendar(this, rect, density, scale, primary, accent, textAlign, nowEpochMs)
                ModuleType.WEATHER -> drawWeather(this, module, rect, density, scale, primary, secondary, accent, textAlign, telemetry)
                ModuleType.SYSTEM_STATS -> drawSystemStats(this, module, rect, density, theme.useDarkGlass, scale, primary, secondary, accent, telemetry)
                ModuleType.BATTERY_CARD -> drawBatteryCard(this, module, rect, density, theme.useDarkGlass, scale, primary, secondary, accent, telemetry)
                ModuleType.MEDIA_PLAYER -> drawMediaPlayer(this, module, rect, density, theme, scale, primary, secondary, accent, telemetry)
                ModuleType.NOTIFICATIONS -> drawNotifications(this, module, rect, density, scale, primary, secondary, accent, telemetry, hideNotificationText)
                ModuleType.QUICK_DOCK, ModuleType.WEB_SHORTCUTS -> drawDockGrid(this, module, rect, density, scale, primary, accent, telemetry)
                ModuleType.APP_FOLDER -> drawAppFolder(this, module, rect, density, scale, primary, secondary, accent, textAlign)
                ModuleType.GLOBAL_SEARCH -> drawGlobalSearch(this, module, rect, density, scale, primary, secondary, accent)
            }
        }
    }

    private fun applyFontAndAlignment(fontFamily: FontFamilyChoice, alignChoice: TextAlignChoice) {
        val baseTypeface = when (fontFamily) {
            FontFamilyChoice.SANS -> Typeface.SANS_SERIF
            FontFamilyChoice.SERIF -> Typeface.SERIF
            FontFamilyChoice.MONO -> Typeface.MONOSPACE
            FontFamilyChoice.ROUNDED -> Typeface.create("sans-serif-rounded", Typeface.NORMAL)
        }
        titlePaint.typeface = Typeface.create(baseTypeface, Typeface.BOLD)
        bodyPaint.typeface = Typeface.create(baseTypeface, Typeface.NORMAL)
        labelPaint.typeface = Typeface.create(baseTypeface, Typeface.BOLD)
        val paintAlign = when (alignChoice) {
            TextAlignChoice.LEFT -> Paint.Align.LEFT
            TextAlignChoice.CENTER -> Paint.Align.CENTER
            TextAlignChoice.RIGHT -> Paint.Align.RIGHT
        }
        titlePaint.textAlign = paintAlign
        bodyPaint.textAlign = paintAlign
    }

    private fun alignedX(rect: CanvasRect, pad: Float, alignChoice: TextAlignChoice): Float = when (alignChoice) {
        TextAlignChoice.LEFT -> rect.x + pad
        TextAlignChoice.CENTER -> rect.centerX
        TextAlignChoice.RIGHT -> rect.right - pad
    }

    private fun drawClock(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        scale: Float,
        primary: Int,
        secondary: Int,
        alignChoice: TextAlignChoice,
        nowEpochMs: Long
    ) {
        val pattern = when {
            module.config.use24HourClock && module.config.showSeconds -> "HH:mm:ss"
            module.config.use24HourClock -> "HH:mm"
            module.config.showSeconds -> "h:mm:ss a"
            else -> "h:mm"
        }
        val date = Date(nowEpochMs)
        val timeText = SimpleDateFormat(pattern, Locale.getDefault()).format(date)
        val dateText = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date)

        val pad = 14f * density
        val x = alignedX(rect, pad, alignChoice)
        titlePaint.color = primary
        titlePaint.textSize = (rect.height * 0.42f * scale).coerceIn(18f * density, 54f * density)
        canvas.drawText(timeText, x, rect.y + rect.height * 0.54f, titlePaint)

        bodyPaint.color = secondary
        bodyPaint.textSize = (13f * density * scale).coerceAtMost(rect.height * 0.22f)
        canvas.drawText(dateText, x, rect.y + rect.height * 0.80f, bodyPaint)
    }

    private fun drawCalendar(
        canvas: Canvas,
        rect: CanvasRect,
        density: Float,
        scale: Float,
        primary: Int,
        accent: Int,
        alignChoice: TextAlignChoice,
        nowEpochMs: Long
    ) {
        val date = Date(nowEpochMs)
        val dayName = SimpleDateFormat("EEEE", Locale.getDefault()).format(date).uppercase(Locale.getDefault())
        val dayNum = SimpleDateFormat("d", Locale.getDefault()).format(date)
        val month = SimpleDateFormat("MMMM", Locale.getDefault()).format(date)
        val pad = 14f * density
        val x = alignedX(rect, pad, alignChoice)

        bodyPaint.color = accent
        bodyPaint.textSize = 11f * density * scale
        canvas.drawText(dayName, x, rect.y + pad + 10f * density, bodyPaint)

        titlePaint.color = primary
        titlePaint.textSize = (rect.height * 0.42f * scale).coerceIn(18f * density, 44f * density)
        canvas.drawText(dayNum, x, rect.y + rect.height * 0.68f, titlePaint)

        bodyPaint.color = primary
        bodyPaint.textSize = 12f * density * scale
        canvas.drawText(month, x, rect.bottom - pad * 0.6f, bodyPaint)
    }

    private fun drawWeather(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        scale: Float,
        primary: Int,
        secondary: Int,
        accent: Int,
        alignChoice: TextAlignChoice,
        telemetry: TelemetrySnapshot
    ) {
        val pad = 14f * density
        val snap = telemetry.weather.snapshot
        val style = module.config.resolvedWeatherIconStyle()
        val x = alignedX(rect, pad, alignChoice)

        val tempLabel = if (snap != null) {
            val unit = if (snap.useFahrenheit || module.config.useFahrenheit) "°F" else "°C"
            "${snap.temperature.roundToInt()}$unit"
        } else {
            "--°"
        }
        val condLabel = snap?.condition?.label ?: if (telemetry.weather.isLoading) {
            "Loading..."
        } else if (module.config.weatherCity.isBlank() && module.config.weatherLat == null) {
            "Tap to set city"
        } else {
            "Tap for forecast"
        }
        val locLabel = module.styleOverride.customTitle?.takeIf { it.isNotBlank() }
            ?: snap?.locationName
            ?: module.config.weatherCity.ifBlank { "Weather" }

        bodyPaint.color = accent
        bodyPaint.textSize = 11f * density * scale
        canvas.drawText(truncate(locLabel, 18), x, rect.y + pad + 9f * density, bodyPaint)

        titlePaint.color = primary
        titlePaint.textSize = (rect.height * 0.34f * scale).coerceIn(16f * density, 38f * density)
        val tempBaseline = rect.y + rect.height * 0.62f

        if (style == WeatherIconStyle.NONE) {
            canvas.drawText(tempLabel, x, tempBaseline, titlePaint)
        } else {
            val tempWidth = titlePaint.measureText(tempLabel)
            val iconSize = (titlePaint.textSize * 0.95f).coerceIn(16f * density, 38f * density)
            val gap = 6f * density
            val totalW = iconSize + gap + tempWidth
            val groupLeft = when (alignChoice) {
                TextAlignChoice.LEFT -> rect.x + pad
                TextAlignChoice.CENTER -> rect.centerX - totalW / 2f
                TextAlignChoice.RIGHT -> (rect.right - pad - totalW).coerceAtLeast(rect.x + pad)
            }
            val iconCx = groupLeft + iconSize / 2f
            val iconCy = tempBaseline - titlePaint.textSize * 0.36f
            val iconKey = snap?.condition?.iconKey ?: "partly_cloudy"

            if (style == WeatherIconStyle.VECTOR) {
                WeatherSymbolRenderer.drawSymbol(
                    canvas = canvas,
                    iconKey = iconKey,
                    cx = iconCx,
                    cy = iconCy,
                    radius = iconSize * 0.5f,
                    accentArgb = accent,
                    primaryArgb = primary
                )
            } else {
                val prevAlign = labelPaint.textAlign
                val prevColor = labelPaint.color
                val prevSize = labelPaint.textSize
                labelPaint.textAlign = Paint.Align.CENTER
                labelPaint.color = primary
                labelPaint.textSize = iconSize * 0.85f
                canvas.drawText(weatherEmojiForKey(iconKey), iconCx, iconCy + labelPaint.textSize * 0.35f, labelPaint)
                labelPaint.textAlign = prevAlign
                labelPaint.color = prevColor
                labelPaint.textSize = prevSize
            }

            val prevTitleAlign = titlePaint.textAlign
            titlePaint.textAlign = Paint.Align.LEFT
            canvas.drawText(tempLabel, groupLeft + iconSize + gap, tempBaseline, titlePaint)
            titlePaint.textAlign = prevTitleAlign
        }

        bodyPaint.color = secondary
        bodyPaint.textSize = 12f * density * scale
        canvas.drawText(truncate(condLabel, 22), x, rect.bottom - pad * 0.7f, bodyPaint)
    }

    private fun weatherEmojiForKey(iconKey: String): String = when (iconKey) {
        "sun" -> "☀️"
        "moon" -> "🌙"
        "partly_cloudy", "partly_cloudy_day", "moon_cloud", "partly_cloudy_night" -> "⛅"
        "fog" -> "🌫️"
        "rain", "drizzle" -> "🌧️"
        "sleet", "snow" -> "❄️"
        "storm" -> "⛈️"
        else -> "☁️"
    }

    private fun drawSystemStats(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        useDarkGlass: Boolean,
        scale: Float,
        primary: Int,
        secondary: Int,
        accent: Int,
        telemetry: TelemetrySnapshot
    ) {
        val stats = telemetry.systemStats
        val pad = 12f * density
        val metrics = buildList {
            if (module.config.showBattery) add("BAT" to (stats.batteryPercent / 100f).coerceIn(0f, 1f))
            if (module.config.showRam) add("RAM" to (stats.ramUsedPercent / 100f).coerceIn(0f, 1f))
            if (module.config.showStorage) add("STO" to (stats.storageUsedPercent / 100f).coerceIn(0f, 1f))
        }

        if (metrics.isEmpty()) {
            val prevAlign = bodyPaint.textAlign
            bodyPaint.textAlign = Paint.Align.CENTER
            bodyPaint.color = secondary
            bodyPaint.textSize = 11.5f * density * scale
            canvas.drawText("No metrics enabled", rect.centerX, rect.centerY + 4f * density, bodyPaint)
            bodyPaint.textAlign = prevAlign
            return
        }

        val isBars = module.config.statsDisplayStyle != StatsDisplayStyle.RINGS
        val barLabelBaseline = STATS_LABEL_DP * density * scale.coerceAtLeast(1f)
        val fit = if (isBars) {
            StatsBarFit.of(
                requestedRows = metrics.size,
                wantsFooter = module.config.showThermal,
                availableHeight = rect.height - pad * 2f,
                minRowHeight = barLabelBaseline + (STATS_BAR_GAP_DP + STATS_BAR_DP) * density,
                footerHeight = STATS_FOOTER_DP * density
            )
        } else {
            StatsBarFit(rows = metrics.size, showFooter = module.config.showThermal)
        }
        val footerReserve = if (fit.showFooter) STATS_FOOTER_DP * density else 0f
        if (module.config.statsDisplayStyle == StatsDisplayStyle.RINGS) {
            val contentH = (rect.height - pad * 2f - footerReserve).coerceAtLeast(24f * density)
            val slotW = (rect.width - pad * 2f) / metrics.size
            val ringRadius = (min(slotW * 0.38f, contentH * 0.34f)).coerceIn(12f * density, 28f * density)
            val ringCy = rect.y + pad + contentH * 0.42f
            ringPaint.strokeWidth = (ringRadius * 0.22f).coerceIn(3f * density, 5.5f * density)

            val trackColor = if (useDarkGlass) {
                Color.argb(56, 255, 255, 255)
            } else {
                Color.argb(46, 15, 23, 42)
            }

            metrics.forEachIndexed { idx, (label, fraction) ->
                val cx = rect.x + pad + slotW * (idx + 0.5f)
                ringPaint.color = trackColor
                canvas.drawCircle(cx, ringCy, ringRadius, ringPaint)

                ringPaint.color = accent
                tempRect.set(cx - ringRadius, ringCy - ringRadius, cx + ringRadius, ringCy + ringRadius)
                canvas.drawArc(tempRect, -90f, fraction.coerceIn(0.02f, 1f) * 360f, false, ringPaint)

                labelPaint.color = primary
                labelPaint.textSize = (ringRadius * 0.62f).coerceIn(9.5f * density, 13f * density)
                canvas.drawText("${(fraction * 100f).roundToInt()}%", cx, ringCy + labelPaint.textSize * 0.35f, labelPaint)

                labelPaint.color = secondary
                labelPaint.textSize = 9.5f * density * scale
                canvas.drawText(label, cx, ringCy + ringRadius + 12f * density, labelPaint)
            }
        } else {
            bodyPaint.textAlign = Paint.Align.LEFT
            val rowHeight = (rect.height - pad * 2f - footerReserve) / fit.rows
            bodyPaint.textSize = STATS_LABEL_DP * density * scale

            metrics.take(fit.rows).forEachIndexed { idx, (label, fraction) ->
                val y = rect.y + pad + rowHeight * idx
                bodyPaint.color = primary
                canvas.drawText("$label ${(fraction * 100f).roundToInt()}%", rect.x + pad, y + barLabelBaseline, bodyPaint)

                val barTop = y + barLabelBaseline + STATS_BAR_GAP_DP * density
                val barH = STATS_BAR_DP * density
                val barW = (rect.width - pad * 2f).coerceAtLeast(10f)
                fillPaint.color = if (useDarkGlass) {
                    Color.argb(56, 255, 255, 255)
                } else {
                    Color.argb(46, 15, 23, 42)
                }
                tempRect.set(rect.x + pad, barTop, rect.x + pad + barW, barTop + barH)
                canvas.drawRoundRect(tempRect, barH / 2f, barH / 2f, fillPaint)

                fillPaint.color = accent
                tempRect.set(rect.x + pad, barTop, rect.x + pad + barW * fraction.coerceIn(0.02f, 1f), barTop + barH)
                canvas.drawRoundRect(tempRect, barH / 2f, barH / 2f, fillPaint)
            }
        }

        if (fit.showFooter) {
            bodyPaint.textAlign = Paint.Align.LEFT
            bodyPaint.color = secondary
            bodyPaint.textSize = 9.5f * density * scale
            canvas.drawText(
                "${stats.networkKind.name} • ${stats.thermalLevel.name}",
                rect.x + pad,
                rect.bottom - 6f * density,
                bodyPaint
            )
        }
    }

    private fun drawBatteryCard(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        useDarkGlass: Boolean,
        scale: Float,
        primary: Int,
        secondary: Int,
        accent: Int,
        telemetry: TelemetrySnapshot
    ) {
        val stats = telemetry.systemStats
        titlePaint.textAlign = Paint.Align.LEFT
        bodyPaint.textAlign = Paint.Align.LEFT
        val radius = (min(rect.width, rect.height) * 0.28f).coerceAtLeast(14f * density)
        val cx = rect.x + radius + 16f * density
        val cy = rect.centerY
        ringPaint.strokeWidth = 5f * density
        ringPaint.color = if (useDarkGlass) {
            Color.argb(56, 255, 255, 255)
        } else {
            Color.argb(46, 15, 23, 42)
        }
        canvas.drawCircle(cx, cy, radius, ringPaint)

        ringPaint.color = accent
        tempRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(tempRect, -90f, (stats.batteryPercent / 100f) * 360f, false, ringPaint)

        titlePaint.color = primary
        titlePaint.textSize = 18f * density * scale
        val tx = cx + radius + 14f * density
        canvas.drawText("${stats.batteryPercent}%", tx, cy, titlePaint)

        bodyPaint.color = secondary
        bodyPaint.textSize = 11f * density * scale
        val sub = if (module.config.showBatteryWattage && stats.batteryWattageW > 0.1f) {
            String.format(Locale.US, "%.1fW • %.0f°C", stats.batteryWattageW, stats.batteryTempC)
        } else if (stats.isCharging) {
            "Charging"
        } else {
            "Battery"
        }
        canvas.drawText(sub, tx, cy + 16f * density, bodyPaint)
    }

    private fun drawMediaPlayer(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        theme: ThemeConfig,
        scale: Float,
        primary: Int,
        secondary: Int,
        accent: Int,
        telemetry: TelemetrySnapshot
    ) {
        val media = telemetry.media
        titlePaint.textAlign = Paint.Align.LEFT
        bodyPaint.textAlign = Paint.Align.LEFT
        val pad = 12f * density
        val art = media.albumArt
        val bgArt = art?.takeIf { module.config.useAlbumArtBackground && !it.isRecycled }

        val textX: Float
        if (bgArt != null) {
            val cornerPx = (module.styleOverride.customCornerRadiusDp ?: theme.cornerRadiusDp) * density
            tempRect.set(rect.x, rect.y, rect.right, rect.bottom)
            iconClipPath.reset()
            iconClipPath.addRoundRect(tempRect, cornerPx, cornerPx, Path.Direction.CW)

            val bitmapRatio = bgArt.width.toFloat() / bgArt.height.toFloat().coerceAtLeast(1f)
            val viewRatio = rect.width / rect.height.coerceAtLeast(1f)
            if (bitmapRatio > viewRatio) {
                val srcW = (bgArt.height * viewRatio).roundToInt().coerceIn(1, bgArt.width)
                val left = ((bgArt.width - srcW) / 2).coerceAtLeast(0)
                tempSrcRect.set(left, 0, left + srcW, bgArt.height)
            } else {
                val srcH = (bgArt.width / viewRatio).roundToInt().coerceIn(1, bgArt.height)
                val top = ((bgArt.height - srcH) / 2).coerceAtLeast(0)
                tempSrcRect.set(0, top, bgArt.width, top + srcH)
            }

            canvas.withClip(iconClipPath) {
                drawBitmap(bgArt, tempSrcRect, tempRect, null)
                fillPaint.color = Color.BLACK
                fillPaint.shader = LinearGradient(
                    rect.x,
                    rect.y,
                    rect.x,
                    rect.bottom,
                    Color.argb(120, 8, 10, 16),
                    Color.argb(195, 8, 10, 16),
                    Shader.TileMode.CLAMP
                )
                drawRect(tempRect, fillPaint)
                fillPaint.shader = null
            }
            textX = rect.x + pad
        } else {
            val artSize = (min(rect.height - pad * 2f, rect.width * 0.26f)).coerceAtLeast(24f * density)
            tempRect.set(rect.x + pad, rect.y + (rect.height - artSize) / 2f, rect.x + pad + artSize, rect.y + (rect.height + artSize) / 2f)
            if (art != null && !art.isRecycled) {
                canvas.drawBitmap(art, null, tempRect, null)
            } else {
                fillPaint.color = Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawRoundRect(tempRect, 10f * density, 10f * density, fillPaint)
            }
            textX = tempRect.right + 12f * density
        }

        val mediaPrimary = if (bgArt != null) Color.WHITE else primary
        val mediaSecondary = if (bgArt != null) Color.argb(220, 241, 245, 249) else secondary

        titlePaint.color = mediaPrimary
        titlePaint.textSize = 14f * density * scale
        val title = if (media.hasActiveSession) media.title.ifBlank { "Playing Media" } else "No Active Media"
        canvas.drawText(truncate(title, 22), textX, rect.y + rect.height * 0.32f, titlePaint)

        bodyPaint.color = mediaSecondary
        bodyPaint.textSize = 11.5f * density * scale
        val artist = if (media.hasActiveSession) media.artist.ifBlank { media.packageName } else "Tap controls when playing"
        canvas.drawText(truncate(artist, 26), textX, rect.y + rect.height * 0.48f, bodyPaint)

        val controls = WallpaperHitTester.mediaControlRects(rect)
        labelPaint.color = mediaPrimary
        labelPaint.textSize = 14f * density * scale
        controls.forEach { (action, box) ->
            fillPaint.color = if (action == MediaControlAction.PLAY_PAUSE) {
                Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent))
            } else {
                Color.argb(46, 255, 255, 255)
            }
            val r = min(box.width, box.height) * 0.5f
            canvas.drawCircle(box.centerX, box.centerY, r, fillPaint)
            val glyph = when (action) {
                MediaControlAction.PREVIOUS -> "<<"
                MediaControlAction.PLAY_PAUSE -> if (media.isPlaying) "||" else ">"
                MediaControlAction.NEXT -> ">>"
            }
            canvas.drawText(glyph, box.centerX, box.centerY + 5f * density, labelPaint)
        }
    }

    private fun drawNotifications(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        scale: Float,
        primary: Int,
        secondary: Int,
        accent: Int,
        telemetry: TelemetrySnapshot,
        hideText: Boolean
    ) {
        val pad = 12f * density
        titlePaint.textAlign = Paint.Align.LEFT
        bodyPaint.textAlign = Paint.Align.LEFT
        bodyPaint.color = accent
        bodyPaint.textSize = 11f * density * scale
        val total = telemetry.notifications.sumOf { it.count }
        val header = module.styleOverride.customTitle?.takeIf { it.isNotBlank() } ?: "NOTIFICATIONS"
        canvas.drawText("$header ($total)", rect.x + pad, rect.y + pad + 9f * density, bodyPaint)

        val groups = telemetry.notifications.take(module.config.maxNotificationItems.coerceIn(1, 6))
        if (groups.isEmpty()) {
            bodyPaint.color = secondary
            bodyPaint.textSize = 12f * density * scale
            val msg = if (telemetry.isNotificationListenerConnected) "All caught up" else "Tap to enable notifications"
            canvas.drawText(msg, rect.x + pad, rect.centerY + 4f * density, bodyPaint)
            return
        }

        val startY = rect.y + pad + 22f * density
        val rowH = ((rect.bottom - startY - pad * 0.5f) / groups.size).coerceAtLeast(18f * density)
        groups.forEachIndexed { idx, group ->
            val y = startY + idx * rowH
            val topItem = group.items.firstOrNull()
            titlePaint.color = primary
            titlePaint.textSize = 12f * density * scale
            canvas.drawText("${truncate(group.appLabel, 14)} (${group.count})", rect.x + pad, y + 11f * density, titlePaint)
            if (!hideText && topItem != null && rowH >= 24f * density) {
                bodyPaint.color = secondary
                bodyPaint.textSize = 10.5f * density * scale
                canvas.drawText(truncate(topItem.title.ifBlank { topItem.text }, 28), rect.x + pad, y + 23f * density, bodyPaint)
            }
        }
    }

    private fun drawDockGrid(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        scale: Float,
        primary: Int,
        accent: Int,
        telemetry: TelemetrySnapshot
    ) {
        val items = module.config.items
        if (items.isEmpty()) {
            labelPaint.color = primary
            labelPaint.textSize = 12f * density * scale
            val emptyTitle = module.styleOverride.customTitle?.takeIf { it.isNotBlank() }
                ?: module.config.title.ifBlank { "Quick Dock" }
            canvas.drawText(emptyTitle, rect.centerX, rect.centerY + 4f * density, labelPaint)
            return
        }

        val showLabels = module.config.showDockLabels
        val layout = WallpaperHitTester.computeDockGridLayout(
            rect = rect,
            itemCount = items.size,
            requestedCols = module.config.dockColumns,
            requestedRows = module.config.dockRows,
            density = density,
            showLabels = showLabels
        )
        val labelReserve = if (showLabels) 13f * density else 0f
        val maxAutoR = 26f * density
        labelPaint.color = primary
        labelPaint.textSize = 11f * density * scale

        for (idx in 0 until layout.visibleItemCount) {
            val box = layout.slotRects[idx]
            val item = items[idx]
            val iconAreaH = (box.height - labelReserve).coerceAtLeast(12f * density)
            val r = if (module.config.dockIconSizeDp > 0f) {
                (module.config.dockIconSizeDp * 0.5f * density).coerceAtMost(min(box.width, iconAreaH) * 0.44f)
            } else {
                (min(box.width, iconAreaH) * 0.34f).coerceIn(12f * density, maxAutoR)
            }
            val cy = box.y + iconAreaH * 0.5f

            when {
                item.itemType == DockItemType.FOLDER -> {
                    drawMiniFolderPreview(canvas, box.centerX, cy, r, item.folderItems, accent, primary, density)
                }
                item.itemType == DockItemType.UTILITY && item.utilityAction != null -> {
                    val badgeCount = if (item.utilityAction == com.glasscanvas.app.domain.model.UtilityAction.OPEN_NOTIFICATIONS) {
                        telemetry.notifications.sumOf { it.count }
                    } else {
                        0
                    }
                    UtilityIconRenderer.drawUtilityTile(
                        canvas = canvas,
                        action = item.utilityAction,
                        cx = box.centerX,
                        cy = cy,
                        radius = r,
                        accentArgb = accent,
                        isActive = telemetry.toggleState.isUtilityActive(item.utilityAction),
                        density = density,
                        badgeCount = badgeCount
                    )
                }
                item.itemType == DockItemType.QS_TILE -> {
                    val iconBmp = dockIconCache?.getOrLoadIcon(item)
                    UtilityIconRenderer.drawQsTile(
                        canvas = canvas,
                        iconBitmap = iconBmp,
                        label = item.label,
                        cx = box.centerX,
                        cy = cy,
                        radius = r,
                        accentArgb = accent,
                        isActive = telemetry.toggleState.isQsTileActive(item),
                        density = density
                    )
                }
                else -> {
                    val iconBmp = dockIconCache?.getOrLoadIcon(item)
                    if (iconBmp != null && !iconBmp.isRecycled) {
                        tempRect.set(box.centerX - r, cy - r, box.centerX + r, cy + r)
                        iconClipPath.reset()
                        iconClipPath.addRoundRect(tempRect, r * 0.45f, r * 0.45f, Path.Direction.CW)
                        canvas.withSave {
                            clipPath(iconClipPath)
                            drawBitmap(iconBmp, null, tempRect, null)
                        }
                    } else {
                        fillPaint.color = Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent))
                        canvas.drawCircle(box.centerX, cy, r, fillPaint)
                        val initials = item.label.trim().take(2).uppercase(Locale.getDefault()).ifBlank { "?" }
                        labelPaint.color = primary
                        labelPaint.textSize = 11f * density * scale
                        canvas.drawText(initials, box.centerX, cy + 4f * density, labelPaint)
                    }
                }
            }

            if (showLabels) {
                val maxChars = (box.width / (6.2f * density)).toInt().coerceIn(5, 14)
                val itemLabel = item.label.ifBlank { item.utilityAction?.displayName ?: "App" }
                labelPaint.color = primary
                labelPaint.textSize = 9.5f * density * scale
                canvas.drawText(truncate(itemLabel, maxChars), box.centerX, box.bottom - 2.5f * density, labelPaint)
            }
        }

        if (layout.overflowCount > 0 && layout.slotRects.isNotEmpty()) {
            val box = layout.slotRects.last()
            val iconAreaH = (box.height - labelReserve).coerceAtLeast(12f * density)
            val r = (min(box.width, iconAreaH) * 0.34f).coerceIn(12f * density, maxAutoR)
            val cy = box.y + iconAreaH * 0.5f

            fillPaint.color = Color.argb(128, 38, 42, 52)
            canvas.drawCircle(box.centerX, cy, r, fillPaint)
            ringPaint.strokeWidth = (1.25f * density).coerceAtLeast(1f)
            ringPaint.color = Color.argb(200, Color.red(accent), Color.green(accent), Color.blue(accent))
            canvas.drawCircle(box.centerX, cy, r - ringPaint.strokeWidth * 0.5f, ringPaint)

            labelPaint.color = Color.WHITE
            labelPaint.textSize = (r * 0.72f).coerceIn(10f * density, 14f * density)
            canvas.drawText("+${layout.overflowCount}", box.centerX, cy + labelPaint.textSize * 0.35f, labelPaint)

            if (showLabels) {
                labelPaint.color = primary
                labelPaint.textSize = 9.5f * density * scale
                canvas.drawText("More", box.centerX, box.bottom - 2.5f * density, labelPaint)
            }
        }
    }

    private fun drawGlobalSearch(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        scale: Float,
        primary: Int,
        secondary: Int,
        accent: Int
    ) {
        val pad = 14f * density
        val iconR = (min(rect.height * 0.24f, 11f * density)).coerceAtLeast(8f * density)
        val iconCx = rect.x + pad + iconR
        val iconCy = rect.centerY
        UtilityIconRenderer.drawSearchGlyph(canvas, iconCx, iconCy, iconR, accent)

        val badgeR = 8f * density
        val badgeGap = 5f * density
        val badgesWidth = if (rect.width >= 210f * density) {
            (badgeR * 2f) * 3f + badgeGap * 2f + 8f * density
        } else {
            0f
        }

        val textLeft = iconCx + iconR + 10f * density
        val availableTextW = (rect.right - pad - badgesWidth - textLeft).coerceAtLeast(30f * density)
        val maxChars = (availableTextW / (6.8f * density * scale)).toInt().coerceIn(8, 38)
        val placeholder = module.styleOverride.customTitle?.takeIf { it.isNotBlank() }
            ?: module.config.searchPlaceholder.ifBlank { "Search apps, files, or Chrome..." }

        val prevAlign = bodyPaint.textAlign
        bodyPaint.textAlign = Paint.Align.LEFT
        bodyPaint.color = secondary
        bodyPaint.textSize = (13f * density * scale).coerceAtMost(rect.height * 0.42f)
        canvas.drawText(
            truncate(placeholder, maxChars),
            textLeft,
            rect.centerY + bodyPaint.textSize * 0.35f,
            bodyPaint
        )
        bodyPaint.textAlign = prevAlign

        if (badgesWidth > 0f) {
            val labels = listOf("W", "A", "F")
            var bx = rect.right - pad - badgeR
            for (i in labels.indices.reversed()) {
                fillPaint.color = Color.argb(46, 255, 255, 255)
                canvas.drawCircle(bx, rect.centerY, badgeR, fillPaint)
                labelPaint.color = primary
                labelPaint.textSize = 8.5f * density
                canvas.drawText(labels[i], bx, rect.centerY + 3f * density, labelPaint)
                bx -= (badgeR * 2f + badgeGap)
            }
        }
    }

    private fun drawAppFolder(
        canvas: Canvas,
        module: ModuleInstance,
        rect: CanvasRect,
        density: Float,
        scale: Float,
        primary: Int,
        secondary: Int,
        accent: Int,
        alignChoice: TextAlignChoice
    ) {
        val pad = 12f * density
        val previewR = min(rect.height * 0.32f, rect.width * 0.18f).coerceIn(14f * density, 26f * density)
        val previewCx = if (alignChoice == TextAlignChoice.RIGHT) {
            rect.x + pad + previewR
        } else {
            rect.right - pad - previewR
        }
        val previewCy = rect.centerY
        drawMiniFolderPreview(canvas, previewCx, previewCy, previewR, module.config.items, accent, primary, density)

        val x = if (alignChoice == TextAlignChoice.RIGHT) {
            rect.right - pad
        } else if (alignChoice == TextAlignChoice.CENTER) {
            (rect.x + previewCx - previewR - pad * 0.5f) * 0.5f + rect.x * 0.0f
            (rect.x + pad + (previewCx - previewR - pad * 0.5f)) * 0.5f
        } else {
            rect.x + pad
        }

        val folderTitle = module.styleOverride.customTitle?.takeIf { it.isNotBlank() }
            ?: module.config.folderName.ifBlank { "Folder" }
        titlePaint.color = primary
        titlePaint.textSize = 13f * density * scale
        canvas.drawText(truncate(folderTitle, 16), x, rect.y + pad + 12f * density, titlePaint)

        bodyPaint.color = secondary
        bodyPaint.textSize = 11f * density * scale
        val count = module.config.items.size
        val sub = if (count == 1) "1 item • Tap to open" else "$count items • Tap to open"
        canvas.drawText(sub, x, rect.bottom - pad * 0.7f, bodyPaint)
    }

    private fun drawMiniFolderPreview(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        subItems: List<DockItem>,
        accent: Int,
        primary: Int,
        density: Float
    ) {
        val corner = r * 0.38f
        tempRect.set(cx - r, cy - r, cx + r, cy + r)
        fillPaint.color = Color.argb(68, Color.red(accent), Color.green(accent), Color.blue(accent))
        canvas.drawRoundRect(tempRect, corner, corner, fillPaint)

        ringPaint.strokeWidth = 1f * density
        ringPaint.color = Color.argb(120, Color.red(primary), Color.green(primary), Color.blue(primary))
        canvas.drawRoundRect(tempRect, corner, corner, ringPaint)

        val innerPad = r * 0.24f
        val gap = r * 0.14f
        val cellSize = ((r * 2f - innerPad * 2f - gap) * 0.5f).coerceAtLeast(3f * density)
        val cellR = cellSize * 0.5f
        val startX = cx - r + innerPad + cellR
        val startY = cy - r + innerPad + cellR

        val preview = subItems.take(4)
        for (i in 0 until 4) {
            val col = i % 2
            val row = i / 2
            val subCx = startX + col * (cellSize + gap)
            val subCy = startY + row * (cellSize + gap)
            val subItem = preview.getOrNull(i)
            if (subItem == null) {
                fillPaint.color = Color.argb(32, Color.red(primary), Color.green(primary), Color.blue(primary))
                canvas.drawCircle(subCx, subCy, cellR * 0.72f, fillPaint)
            } else {
                val subBmp = dockIconCache?.getOrLoadIcon(subItem)
                if (subBmp != null && !subBmp.isRecycled) {
                    tempRect.set(subCx - cellR, subCy - cellR, subCx + cellR, subCy + cellR)
                    iconClipPath.reset()
                    iconClipPath.addRoundRect(tempRect, cellR * 0.4f, cellR * 0.4f, Path.Direction.CW)
                    canvas.withSave {
                        clipPath(iconClipPath)
                        drawBitmap(subBmp, null, tempRect, null)
                    }
                } else {
                    fillPaint.color = Color.argb(145, Color.red(accent), Color.green(accent), Color.blue(accent))
                    canvas.drawCircle(subCx, subCy, cellR * 0.85f, fillPaint)
                }
            }
        }
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take((maxChars - 1).coerceAtLeast(1)) + "…"
}
