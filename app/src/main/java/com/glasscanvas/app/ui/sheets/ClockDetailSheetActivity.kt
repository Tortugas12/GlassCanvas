package com.glasscanvas.app.ui.sheets

import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.delay

data class ClockDetailSheetState(
    val timeText: String,
    val fullDateText: String,
    val timezoneLabel: String,
    val calendarMeta: String
)

object ClockDetailFormatter {
    fun format(
        nowEpochMs: Long,
        use24Hour: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): ClockDetailSheetState {
        val zoned = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val timePattern = if (use24Hour) "HH:mm:ss" else "h:mm:ss a"
        val timeText = zoned.format(DateTimeFormatter.ofPattern(timePattern, locale))
        val fullDateText = zoned.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", locale))
        val offsetId = zoned.offset.id.let { if (it == "Z") "UTC+00:00" else "UTC$it" }
        val tzDisplay = zoneId.getDisplayName(TextStyle.FULL, locale)
        val timezoneLabel = "$tzDisplay • ${zoneId.id} ($offsetId)"
        val weekOfYear = zoned.get(WeekFields.of(locale).weekOfWeekBasedYear())
        val calendarMeta = "Week $weekOfYear • Day ${zoned.dayOfYear} of ${zoned.toLocalDate().lengthOfYear()}"
        return ClockDetailSheetState(
            timeText = timeText,
            fullDateText = fullDateText,
            timezoneLabel = timezoneLabel,
            calendarMeta = calendarMeta
        )
    }
}

class ClockDetailSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onStart() {
        super.onStart()
        ForegroundOverlayTracker.onOverlayStarted()
    }

    override fun onStop() {
        ForegroundOverlayTracker.onOverlayStopped()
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
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = Color(theme.accentArgb.toInt())
            val module = FolderSheetResolver.resolveFolderModule(activePreset, moduleId, profileName)
            val use24Hour = module?.config?.use24HourClock ?: false

            var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    nowEpochMs = System.currentTimeMillis()
                    delay(1_000L)
                }
            }

            val state = ClockDetailFormatter.format(
                nowEpochMs = nowEpochMs,
                use24Hour = use24Hour
            )

            TranslucentSheetScaffold(
                title = "Clock & Date",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                            .padding(vertical = 20.dp, horizontal = 14.dp)
                    ) {
                        Text(
                            text = state.timeText,
                            color = Color.White,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.fullDateText,
                            color = Color(0xE6FFFFFF),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = state.calendarMeta,
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x1AFFFFFF), RoundedCornerShape(14.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text(text = "Time Zone", color = Color(0xB3FFFFFF), fontSize = 12.sp)
                        Text(text = state.timezoneLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    Button(
                        onClick = { openClockApp() },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Clock App", color = Color(0xFF0A0F1A), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    private fun openClockApp() {
        val showAlarms = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        if (BalLaunchHelper.startActivitySafely(this, showAlarms)) {
            finish()
        }
    }
}
