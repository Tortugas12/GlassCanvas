package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.NetworkKind
import com.glasscanvas.app.data.telemetry.SystemStatsSnapshot
import com.glasscanvas.app.data.telemetry.ThermalLevel
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.util.Locale

data class SystemStatsSheetState(
    val batteryHeadline: String,
    val batteryDetail: String,
    val batteryFraction: Float,
    val ramValue: String,
    val ramFraction: Float,
    val storageValue: String,
    val storageFraction: Float,
    val networkLabel: String,
    val thermalLabel: String
)

object SystemStatsSheetMapper {
    fun map(stats: SystemStatsSnapshot): SystemStatsSheetState {
        val chargeState = if (stats.isCharging) "Charging" else "Discharging"
        val batteryHeadline = "${stats.batteryPercent}% • $chargeState"
        val batteryDetail = String.format(
            Locale.US,
            "%.1f W • %.1f°C",
            stats.batteryWattageW,
            stats.batteryTempC
        )
        val ramValue = if (stats.ramTotalMb > 0L) {
            String.format(
                Locale.US,
                "%.1f / %.1f GB (%d%%)",
                stats.ramUsedMb / 1024f,
                stats.ramTotalMb / 1024f,
                stats.ramUsedPercent
            )
        } else {
            "Unavailable"
        }
        val storageValue = if (stats.storageTotalGb > 0f) {
            String.format(
                Locale.US,
                "%.1f / %.1f GB (%d%%)",
                stats.storageUsedGb,
                stats.storageTotalGb,
                stats.storageUsedPercent
            )
        } else {
            "Unavailable"
        }
        return SystemStatsSheetState(
            batteryHeadline = batteryHeadline,
            batteryDetail = batteryDetail,
            batteryFraction = (stats.batteryPercent / 100f).coerceIn(0f, 1f),
            ramValue = ramValue,
            ramFraction = (stats.ramUsedPercent / 100f).coerceIn(0f, 1f),
            storageValue = storageValue,
            storageFraction = (stats.storageUsedPercent / 100f).coerceIn(0f, 1f),
            networkLabel = when (stats.networkKind) {
                NetworkKind.WIFI -> "Wi-Fi Connected"
                NetworkKind.CELLULAR -> "Cellular Data"
                NetworkKind.ETHERNET -> "Ethernet"
                NetworkKind.OFFLINE -> "Offline"
            },
            thermalLabel = when (stats.thermalLevel) {
                ThermalLevel.NONE -> "Nominal"
                ThermalLevel.LIGHT -> "Light"
                ThermalLevel.MODERATE -> "Moderate"
                ThermalLevel.SEVERE -> "Severe"
                ThermalLevel.CRITICAL -> "Critical"
            }
        )
    }
}

class SystemStatsSheetActivity : ComponentActivity() {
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

        val moduleId = intent.getStringExtra(GlassWallpaperService.EXTRA_MODULE_ID)
        val profileName = intent.getStringExtra(GlassWallpaperService.EXTRA_PROFILE)
        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val telemetry by app.telemetryHub.snapshotFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = SheetColors.of(theme).accent
            val module = FolderSheetResolver.resolveFolderModule(activePreset, moduleId, profileName)
            val title = if (module?.type == ModuleType.BATTERY_CARD) "Battery & System" else "System Stats"
            val state = SystemStatsSheetMapper.map(telemetry.systemStats)

            TranslucentSheetScaffold(
                title = title,
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY,
                headerActionLabel = "Refresh",
                onHeaderAction = { app.systemStatsProvider.refreshNow() }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricBarCard(
                        label = "Battery",
                        headline = state.batteryHeadline,
                        detail = state.batteryDetail,
                        progress = state.batteryFraction,
                        accentColor = accentColor
                    )
                    MetricBarCard(
                        label = "Memory (RAM)",
                        headline = state.ramValue,
                        detail = null,
                        progress = state.ramFraction,
                        accentColor = accentColor
                    )
                    MetricBarCard(
                        label = "Storage",
                        headline = state.storageValue,
                        detail = null,
                        progress = state.storageFraction,
                        accentColor = accentColor
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatusChipCard(
                            label = "Network",
                            value = state.networkLabel,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChipCard(
                            label = "Thermal",
                            value = state.thermalLabel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBarCard(
    label: String,
    headline: String,
    detail: String?,
    progress: Float,
    accentColor: Color
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(sheetInk(0x20 / 255f), RoundedCornerShape(14.dp))
            .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = label, color = sheetInk(0xB3 / 255f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (detail != null) {
                Text(text = detail, color = sheetInk(0xCC / 255f), fontSize = 12.sp)
            }
        }
        Text(text = headline, color = sheetInk(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        LinearProgressIndicator(
            progress = { progress },
            color = accentColor,
            trackColor = sheetInk(0x2E / 255f),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun StatusChipCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .background(sheetInk(0x1C / 255f), RoundedCornerShape(14.dp))
            .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(text = label, color = sheetInk(0xB3 / 255f), fontSize = 12.sp)
        Text(text = value, color = sheetInk(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
