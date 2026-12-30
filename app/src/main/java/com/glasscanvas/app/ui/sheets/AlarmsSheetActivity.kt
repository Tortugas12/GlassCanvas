package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.ClockAppLauncher
import com.glasscanvas.app.data.telemetry.NextAlarmInfo
import com.glasscanvas.app.data.telemetry.NotificationItem
import com.glasscanvas.app.data.telemetry.NotificationStore
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

data class FormattedNextAlarm(
    val timeText: String,
    val dayLabel: String,
    val countdownLabel: String
)

object AlarmsSheetFormatter {
    fun formatNextAlarm(
        triggerEpochMs: Long,
        nowEpochMs: Long,
        use24Hour: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): FormattedNextAlarm {
        val alarmZoned = Instant.ofEpochMilli(triggerEpochMs).atZone(zoneId)
        val nowZoned = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val timePattern = if (use24Hour) "HH:mm" else "h:mm a"
        val timeText = alarmZoned.format(DateTimeFormatter.ofPattern(timePattern, locale))

        val alarmDate = alarmZoned.toLocalDate()
        val today = nowZoned.toLocalDate()
        val dateSuffix = alarmZoned.format(DateTimeFormatter.ofPattern("EEE, MMM d", locale))
        val dayLabel = when (alarmDate) {
            today -> "Today • $dateSuffix"
            today.plusDays(1) -> "Tomorrow • $dateSuffix"
            else -> dateSuffix
        }

        val remainingMs = (triggerEpochMs - nowEpochMs).coerceAtLeast(0L)
        val totalMinutes = (remainingMs + 59_999L) / 60_000L
        val days = totalMinutes / (24L * 60L)
        val hours = (totalMinutes % (24L * 60L)) / 60L
        val minutes = totalMinutes % 60L
        val countdownLabel = when {
            remainingMs < 60_000L -> "Ringing soon"
            days > 0L -> "in ${days}d ${hours}h"
            hours > 0L && minutes > 0L -> "in ${hours}h ${minutes}m"
            hours > 0L -> "in ${hours}h"
            else -> "in ${minutes}m"
        }

        return FormattedNextAlarm(
            timeText = timeText,
            dayLabel = dayLabel,
            countdownLabel = countdownLabel
        )
    }
}

class AlarmsSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    override fun onPause() {
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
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
            val notificationGroups by NotificationStore.groupsFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = SheetColors.of(theme).accent
            val module = FolderSheetResolver.resolveFolderModule(activePreset, moduleId, profileName)
            val use24Hour = module?.config?.use24HourClock ?: false

            var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var nextAlarm by remember { mutableStateOf(ClockAppLauncher.readNextAlarm(this)) }
            var statusMessage by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                while (true) {
                    nowEpochMs = System.currentTimeMillis()
                    nextAlarm = ClockAppLauncher.readNextAlarm(this@AlarmsSheetActivity)
                    delay(1_000L)
                }
            }

            LaunchedEffect(statusMessage) {
                if (statusMessage != null) {
                    delay(450L)
                    nextAlarm = ClockAppLauncher.readNextAlarm(this@AlarmsSheetActivity)
                    delay(2_550L)
                    statusMessage = null
                }
            }

            val clockState = ClockDetailFormatter.format(
                nowEpochMs = nowEpochMs,
                use24Hour = use24Hour
            )
            val alarmNotifications = remember(notificationGroups) {
                notificationGroups
                    .filter { ClockAppLauncher.isAlarmNotificationPackage(it.packageName) }
                    .flatMap { it.items }
            }

            TranslucentSheetScaffold(
                title = "Alarms",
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
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(sheetInk(0x22 / 255f), RoundedCornerShape(16.dp))
                            .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(16.dp))
                            .padding(vertical = 14.dp, horizontal = 14.dp)
                    ) {
                        Text(
                            text = clockState.timeText,
                            color = sheetInk(),
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = clockState.fullDateText,
                            color = sheetInk(0xCC / 255f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    NextAlarmHeroCard(
                        nextAlarm = nextAlarm,
                        nowEpochMs = nowEpochMs,
                        use24Hour = use24Hour,
                        accentColor = accentColor,
                        onOpenAlarm = {
                            if (ClockAppLauncher.openClockApp(this@AlarmsSheetActivity)) {
                                finishWithoutWindowTransition()
                            }
                        }
                    )

                    if (alarmNotifications.isNotEmpty()) {
                        AlarmNotificationsCard(
                            items = alarmNotifications,
                            accentColor = accentColor,
                            onItemClick = { item ->
                                val pending = NotificationStore.getContentIntent(item.key)
                                val launched = (pending != null && BalLaunchHelper.sendPendingIntent(pending)) ||
                                    ClockAppLauncher.openClockApp(this@AlarmsSheetActivity)
                                if (launched) finishWithoutWindowTransition()
                            }
                        )
                    }

                    QuickSetAlarmCard(
                        accentColor = accentColor,
                        statusMessage = statusMessage,
                        onQuickOffsetMinutes = { offsetMinutes ->
                            val target = Instant.ofEpochMilli(nowEpochMs + offsetMinutes * 60_000L)
                                .atZone(ZoneId.systemDefault())
                            val ok = ClockAppLauncher.openSetAlarm(
                                context = this@AlarmsSheetActivity,
                                hour = target.hour,
                                minute = target.minute,
                                skipUi = true
                            )
                            val pattern = if (use24Hour) "HH:mm" else "h:mm a"
                            val formattedTime = target.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
                            statusMessage = if (ok) {
                                "Alarm set for $formattedTime"
                            } else {
                                "Couldn't set quick alarm"
                            }
                        },
                        onCustomAlarm = {
                            if (ClockAppLauncher.openSetAlarm(this@AlarmsSheetActivity, skipUi = false)) {
                                finishWithoutWindowTransition()
                            }
                        }
                    )

                    Button(
                        onClick = {
                            if (ClockAppLauncher.openClockApp(this@AlarmsSheetActivity)) {
                                finishWithoutWindowTransition()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Clock App", color = LocalSheetColors.current.onAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    @Composable
    private fun NextAlarmHeroCard(
        nextAlarm: NextAlarmInfo?,
        nowEpochMs: Long,
        use24Hour: Boolean,
        accentColor: Color,
        onOpenAlarm: () -> Unit
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(sheetInk(0x1A / 255f))
                .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(16.dp))
                .clickable { onOpenAlarm() }
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Next Upcoming Alarm",
                    color = sheetInk(0xB3 / 255f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (nextAlarm != null) {
                    val formatted = AlarmsSheetFormatter.formatNextAlarm(
                        triggerEpochMs = nextAlarm.triggerEpochMs,
                        nowEpochMs = nowEpochMs,
                        use24Hour = use24Hour
                    )
                    Text(
                        text = formatted.countdownLabel,
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (nextAlarm != null) {
                val formatted = AlarmsSheetFormatter.formatNextAlarm(
                    triggerEpochMs = nextAlarm.triggerEpochMs,
                    nowEpochMs = nowEpochMs,
                    use24Hour = use24Hour
                )
                Text(
                    text = formatted.timeText,
                    color = sheetInk(),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${formatted.dayLabel} • Tap to manage in Clock",
                    color = sheetInk(0xCC / 255f),
                    fontSize = 12.sp
                )
            } else {
                Text(
                    text = "No upcoming alarms scheduled",
                    color = sheetInk(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Set a quick alarm below or tap to open your Clock app.",
                    color = sheetInk(0x99 / 255f),
                    fontSize = 12.sp
                )
            }
        }
    }

    @Composable
    private fun AlarmNotificationsCard(
        items: List<NotificationItem>,
        accentColor: Color,
        onItemClick: (NotificationItem) -> Unit
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(sheetInk(0x1A / 255f), RoundedCornerShape(16.dp))
                .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "Active Clock Alerts",
                color = accentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            items.forEach { item ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(sheetInk(0x16 / 255f))
                        .clickable { onItemClick(item) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = item.title.ifBlank { item.appLabel },
                        color = sheetInk(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.text.isNotBlank()) {
                        Text(
                            text = item.text,
                            color = sheetInk(0xB3 / 255f),
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun QuickSetAlarmCard(
        accentColor: Color,
        statusMessage: String?,
        onQuickOffsetMinutes: (Int) -> Unit,
        onCustomAlarm: () -> Unit
    ) {
        val presets = remember { listOf(15 to "+15m", 30 to "+30m", 60 to "+1h") }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(sheetInk(0x1A / 255f), RoundedCornerShape(16.dp))
                .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Quick Set Alarm",
                    color = sheetInk(0xB3 / 255f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage,
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                presets.forEach { (mins, label) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.18f))
                            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable { onQuickOffsetMinutes(mins) }
                            .padding(vertical = 10.dp)
                    ) {
                        Text(
                            text = label,
                            color = sheetInk(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(sheetInk(0x1F / 255f))
                        .border(1.dp, sheetInk(0x44 / 255f), RoundedCornerShape(12.dp))
                        .clickable { onCustomAlarm() }
                        .padding(vertical = 10.dp)
                ) {
                    Text(
                        text = "New",
                        color = accentColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
