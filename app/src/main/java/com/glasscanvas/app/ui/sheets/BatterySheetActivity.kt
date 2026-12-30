package com.glasscanvas.app.ui.sheets

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.prefs.BatterySample
import com.glasscanvas.app.data.telemetry.ShizukuStatus
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BatterySheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onStart() {
        super.onStart()
        app.telemetryHub.start()
        app.systemStatsProvider.refreshNow()
    }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    override fun onPause() {
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
    }

    override fun onStop() {
        app.telemetryHub.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val telemetry by app.telemetryHub.snapshotFlow.collectAsState()
            val samples by app.batteryHistoryStore.samplesFlow.collectAsState(initial = emptyList())
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = SheetColors.of(theme).accent
            val stats = telemetry.systemStats
            val powerSaverOn = telemetry.toggleState.powerSaverEnabled
            val scope = rememberCoroutineScope()

            TranslucentSheetScaffold(
                title = "Battery Manager",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY,
                headerActionLabel = "Refresh",
                onHeaderAction = { app.systemStatsProvider.refreshNow() }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Top Hero Card
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(sheetInk(0x20 / 255f), RoundedCornerShape(16.dp))
                            .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(84.dp)
                        ) {
                            val fraction = (stats.batteryPercent / 100f).coerceIn(0f, 1f)
                            val ringTrackColor = sheetInk(0x2E / 255f)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = 8.dp.toPx()
                                val inset = stroke / 2f
                                val arcSize = Size(size.width - stroke, size.height - stroke)
                                drawArc(
                                    color = ringTrackColor,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = accentColor,
                                    startAngle = -90f,
                                    sweepAngle = fraction * 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                            Text(
                                text = "${stats.batteryPercent}%",
                                color = sheetInk(),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (stats.isCharging) "Charging" else "Discharging",
                                color = sheetInk(),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.1f W • %.2f V • %.1f°C",
                                    stats.batteryWattageW,
                                    stats.batteryVoltageV,
                                    stats.batteryTempC
                                ),
                                color = sheetInk(0xCC / 255f),
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Health: ${stats.batteryHealthLabel}",
                                color = accentColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // 24-Hour Battery Graph
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(sheetInk(0x1C / 255f), RoundedCornerShape(16.dp))
                            .border(1.dp, sheetInk(0x30 / 255f), RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "24-Hour Battery History",
                                color = sheetInk(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            val delta = if (samples.size >= 2) {
                                samples.last().percent - samples.first().percent
                            } else {
                                null
                            }
                            val deltaText = when {
                                delta == null -> "--"
                                delta > 0 -> "+$delta%"
                                delta < 0 -> "$delta%"
                                else -> "0%"
                            }
                            val deltaColor = when {
                                delta == null -> sheetInk(0x99 / 255f)
                                delta > 0 -> sheetTone(Color(0xFF4ADE80))
                                delta < 0 -> sheetTone(Color(0xFFFBBF24))
                                else -> sheetInk(0x99 / 255f)
                            }
                            Text(
                                text = deltaText,
                                color = deltaColor,
                                softWrap = false,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (samples.size < 2) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                            ) {
                                Text(
                                    text = "Collecting history — updates automatically",
                                    color = sheetInk(0x99 / 255f),
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            BatteryHistoryChart(
                                samples = samples,
                                accentColor = accentColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                            )
                        }
                    }

                    // Power Saving Toggle Card
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(sheetInk(0x1C / 255f), RoundedCornerShape(16.dp))
                            .border(1.dp, sheetInk(0x30 / 255f), RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Power Saving Mode",
                                    color = sheetInk(),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (powerSaverOn) "Power Saving: ON" else "Power Saving: OFF",
                                    color = if (powerSaverOn) accentColor else sheetInk(0xB3 / 255f),
                                    fontSize = 12.sp
                                )
                            }
                            Button(
                                onClick = {
                                    if (app.shizukuBridge.status() == ShizukuStatus.READY) {
                                        scope.launch(Dispatchers.IO) {
                                            val ok = app.shizukuBridge.setPowerSaverEnabled(!powerSaverOn)
                                            if (ok) {
                                                app.systemToggleStateTracker.refreshNow()
                                            } else {
                                                BalLaunchHelper.startActivitySafely(
                                                    this@BatterySheetActivity,
                                                    Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
                                                )
                                            }
                                        }
                                    } else {
                                        BalLaunchHelper.startActivitySafely(
                                            this@BatterySheetActivity,
                                            Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (powerSaverOn) accentColor else sheetInk(0x33 / 255f),
                                    contentColor = if (powerSaverOn && !LocalSheetColors.current.isDark) {
                                        LocalSheetColors.current.onAccent
                                    } else {
                                        sheetInk()
                                    }
                                )
                            ) {
                                Text(if (powerSaverOn) "Turn Off" else "Turn On", fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val usageIntent = Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
                                if (!BalLaunchHelper.startActivitySafely(this@BatterySheetActivity, usageIntent)) {
                                    BalLaunchHelper.startActivitySafely(
                                        this@BatterySheetActivity,
                                        Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Android Battery Usage", color = sheetInk(), fontSize = 12.sp)
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun BatteryHistoryChart(
    samples: List<BatterySample>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val guideColor = sheetInk(0x22 / 255f)
    Canvas(modifier = modifier) {
        val sorted = samples.sortedBy { it.epochMs }
        if (sorted.size < 2) return@Canvas

        val padTop = 8.dp.toPx()
        val padBottom = 8.dp.toPx()
        val usableH = (size.height - padTop - padBottom).coerceAtLeast(10f)
        val minT = sorted.first().epochMs
        val maxT = sorted.last().epochMs
        val spanT = (maxT - minT).coerceAtLeast(1L).toFloat()

        // Subtle horizontal 50% & 100% guides
        drawLine(
            color = guideColor,
            start = Offset(0f, padTop + usableH * 0.5f),
            end = Offset(size.width, padTop + usableH * 0.5f),
            strokeWidth = 1.dp.toPx()
        )

        val linePath = Path()
        val fillPath = Path()

        sorted.forEachIndexed { idx, sample ->
            val x = ((sample.epochMs - minT) / spanT) * size.width
            val y = padTop + usableH * (1f - (sample.percent.coerceIn(0, 100) / 100f))
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, padTop + usableH)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        val lastX = ((sorted.last().epochMs - minT) / spanT) * size.width
        fillPath.lineTo(lastX, padTop + usableH)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.42f),
                    accentColor.copy(alpha = 0.04f)
                )
            )
        )
        drawPath(
            path = linePath,
            color = accentColor,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
