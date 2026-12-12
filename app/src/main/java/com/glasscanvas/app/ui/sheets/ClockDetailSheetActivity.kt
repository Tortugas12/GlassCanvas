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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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
            val today = remember(nowEpochMs / 60_000L) { LocalDate.now() }
            var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }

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
                title = "Clock & Calendar",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                            .padding(vertical = 16.dp, horizontal = 14.dp)
                    ) {
                        Text(
                            text = state.timeText,
                            color = Color.White,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.fullDateText,
                            color = Color(0xE6FFFFFF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = state.calendarMeta,
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    MonthCalendarCard(
                        displayedMonth = displayedMonth,
                        today = today,
                        accentColor = accentColor,
                        onPrevMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                        onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                        onResetToday = { displayedMonth = YearMonth.from(today) }
                    )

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

    @Composable
    private fun MonthCalendarCard(
        displayedMonth: YearMonth,
        today: LocalDate,
        accentColor: Color,
        onPrevMonth: () -> Unit,
        onNextMonth: () -> Unit,
        onResetToday: () -> Unit
    ) {
        val monthLabel = remember(displayedMonth) {
            displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
        }
        val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value % 7 // Sun=0..Sat=6
        val daysInMonth = displayedMonth.lengthOfMonth()
        val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
        val weekdays = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x1AFFFFFF), RoundedCornerShape(16.dp))
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onPrevMonth) {
                    Text("<", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = monthLabel,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (displayedMonth != YearMonth.from(today)) {
                        TextButton(onClick = onResetToday) {
                            Text("Today", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                TextButton(onClick = onNextMonth) {
                    Text(">", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { day ->
                    Text(
                        text = day,
                        color = Color(0x99FFFFFF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            for (rowStart in 0 until totalCells step 7) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = rowStart + col
                        val dayNum = cellIndex - firstDayOffset + 1
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 2.dp)
                        ) {
                            if (dayNum in 1..daysInMonth) {
                                val cellDate = displayedMonth.atDay(dayNum)
                                val isToday = cellDate == today
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .then(
                                            if (isToday) {
                                                Modifier.background(accentColor, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        color = if (isToday) Color(0xFF0A0F1A) else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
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
