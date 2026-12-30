package com.glasscanvas.app.ui.sheets

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.CalendarAccountInfo
import com.glasscanvas.app.data.telemetry.CalendarDateMapper
import com.glasscanvas.app.data.telemetry.CalendarEventItem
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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

/** Room a day number needs, in text units so the circle grows with the text. */
private val DAY_CIRCLE_TEXT_SIZE = 22.sp

class ClockDetailSheetActivity : ComponentActivity() {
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
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = SheetColors.of(theme).accent
            val module = FolderSheetResolver.resolveFolderModule(activePreset, moduleId, profileName)
            val use24Hour = module?.config?.use24HourClock ?: false

            var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
            val today = remember(nowEpochMs / 60_000L) { LocalDate.now() }
            var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
            var selectedDate by remember { mutableStateOf(today) }

            var hasCalendarPermission by remember {
                mutableStateOf(app.calendarRepository.hasCalendarPermission())
            }
            var availableCalendars by remember { mutableStateOf<List<CalendarAccountInfo>>(emptyList()) }
            var selectedCalendarIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            var monthEvents by remember { mutableStateOf<List<CalendarEventItem>>(emptyList()) }

            val calendarPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasCalendarPermission = granted || app.calendarRepository.hasCalendarPermission()
            }

            LaunchedEffect(Unit) {
                while (true) {
                    nowEpochMs = System.currentTimeMillis()
                    delay(1_000L)
                }
            }

            LaunchedEffect(hasCalendarPermission) {
                if (hasCalendarPermission) {
                    availableCalendars = withContext(Dispatchers.IO) {
                        app.calendarRepository.getAvailableCalendars()
                    }
                } else {
                    availableCalendars = emptyList()
                    monthEvents = emptyList()
                }
            }

            LaunchedEffect(hasCalendarPermission, displayedMonth, selectedCalendarIds) {
                if (hasCalendarPermission) {
                    monthEvents = withContext(Dispatchers.IO) {
                        app.calendarRepository.getEventsForMonth(
                            month = displayedMonth,
                            selectedCalendarIds = selectedCalendarIds
                        )
                    }
                }
            }

            val eventsByDate = remember(monthEvents, displayedMonth) {
                CalendarDateMapper.expandMonthDaysWithEvents(monthEvents, displayedMonth)
            }
            val selectedDayEvents = eventsByDate[selectedDate].orEmpty()

            val state = ClockDetailFormatter.format(
                nowEpochMs = nowEpochMs,
                use24Hour = use24Hour
            )

            TranslucentSheetScaffold(
                title = "Calendar & Time",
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
                            .background(sheetInk(0x22 / 255f), RoundedCornerShape(16.dp))
                            .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(16.dp))
                            .padding(vertical = 16.dp, horizontal = 14.dp)
                    ) {
                        Text(
                            text = state.timeText,
                            color = sheetInk(),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.fullDateText,
                            color = sheetInk(0xE6 / 255f),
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
                        selectedDate = selectedDate,
                        eventsByDate = eventsByDate,
                        accentColor = accentColor,
                        onSelectDate = { selectedDate = it },
                        onPrevMonth = {
                            val nextMonth = displayedMonth.minusMonths(1)
                            displayedMonth = nextMonth
                            selectedDate = if (nextMonth == YearMonth.from(today)) today else nextMonth.atDay(1)
                        },
                        onNextMonth = {
                            val nextMonth = displayedMonth.plusMonths(1)
                            displayedMonth = nextMonth
                            selectedDate = if (nextMonth == YearMonth.from(today)) today else nextMonth.atDay(1)
                        },
                        onResetToday = {
                            displayedMonth = YearMonth.from(today)
                            selectedDate = today
                        }
                    )

                    if (!hasCalendarPermission) {
                        CalendarPermissionCard(
                            accentColor = accentColor,
                            onGrantClick = {
                                calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                            }
                        )
                    } else {
                        if (availableCalendars.isNotEmpty()) {
                            CalendarFilterChipsRow(
                                calendars = availableCalendars,
                                selectedCalendarIds = selectedCalendarIds,
                                accentColor = accentColor,
                                onToggleCalendar = { calId ->
                                    selectedCalendarIds = if (calId in selectedCalendarIds) {
                                        selectedCalendarIds - calId
                                    } else {
                                        selectedCalendarIds + calId
                                    }
                                },
                                onClearFilter = { selectedCalendarIds = emptySet() }
                            )
                        }

                        SelectedDayAgendaCard(
                            selectedDate = selectedDate,
                            today = today,
                            events = selectedDayEvents,
                            use24Hour = use24Hour,
                            accentColor = accentColor,
                            onEventClick = { event -> openCalendarEvent(event) }
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(sheetInk(0x1A / 255f), RoundedCornerShape(14.dp))
                            .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text(text = "Time Zone", color = sheetInk(0xB3 / 255f), fontSize = 12.sp)
                        Text(text = state.timezoneLabel, color = sheetInk(), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    Button(
                        onClick = { openCalendarApp(selectedDate) },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Calendar App", color = LocalSheetColors.current.onAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    @Composable
    private fun MonthCalendarCard(
        displayedMonth: YearMonth,
        today: LocalDate,
        selectedDate: LocalDate,
        eventsByDate: Map<LocalDate, List<CalendarEventItem>>,
        accentColor: Color,
        onSelectDate: (LocalDate) -> Unit,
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
        val density = LocalDensity.current
        val weekdayLetters = if (density.fontScale > 1.3f) 1 else 3
        val dayCircleSize = maxOf(28.dp, with(density) { DAY_CIRCLE_TEXT_SIZE.toDp() })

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
                TextButton(onClick = onPrevMonth) {
                    Text("<", color = sheetInk(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = monthLabel,
                        modifier = Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.Center,
                        color = sheetInk(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (displayedMonth != YearMonth.from(today)) {
                        TextButton(onClick = onResetToday) {
                            Text("Today", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, softWrap = false)
                        }
                    }
                }
                TextButton(onClick = onNextMonth) {
                    Text(">", color = sheetInk(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { day ->
                    Text(
                        text = day.take(weekdayLetters),
                        color = sheetInk(0x99 / 255f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = day }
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
                                val isSelected = cellDate == selectedDate
                                val dayEvents = eventsByDate[cellDate].orEmpty()
                                val dotColors = remember(dayEvents) {
                                    dayEvents.map { it.colorArgb }.distinct().take(3)
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectDate(cellDate) }
                                        .padding(vertical = 2.dp, horizontal = 2.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(dayCircleSize)
                                            .then(
                                                when {
                                                    isToday -> Modifier.background(accentColor, CircleShape)
                                                    isSelected -> Modifier
                                                        .background(accentColor.copy(alpha = 0.22f), CircleShape)
                                                        .border(1.dp, accentColor, CircleShape)
                                                    else -> Modifier
                                                }
                                            )
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            color = if (isToday) LocalSheetColors.current.onAccent else sheetInk(),
                                            fontSize = 12.sp,
                                            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.height(5.dp)
                                    ) {
                                        dotColors.forEach { colorArgb ->
                                            Box(
                                                modifier = Modifier
                                                    .size(4.dp)
                                                    .background(Color(colorArgb), CircleShape)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun CalendarPermissionCard(
        accentColor: Color,
        onGrantClick: () -> Unit
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(sheetInk(0x1A / 255f), RoundedCornerShape(16.dp))
                .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "Connect Personal Calendars",
                color = sheetInk(),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Grant read-only calendar access to show event dots on the month grid and view your daily agenda.",
                color = sheetInk(0xB3 / 255f),
                fontSize = 12.sp
            )
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Grant Calendar Access",
                    color = LocalSheetColors.current.onAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    @Composable
    private fun CalendarFilterChipsRow(
        calendars: List<CalendarAccountInfo>,
        selectedCalendarIds: Set<String>,
        accentColor: Color,
        onToggleCalendar: (String) -> Unit,
        onClearFilter: () -> Unit
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "all_calendars") {
                val allSelected = selectedCalendarIds.isEmpty()
                Text(
                    text = "All",
                    color = if (allSelected) accentColor else sheetInk(),
                    fontSize = 12.sp,
                    fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (allSelected) accentColor.copy(alpha = 0.24f) else sheetInk(0x1A / 255f))
                        .border(1.dp, if (allSelected) accentColor else sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
                        .clickable { onClearFilter() }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
            items(calendars, key = { it.id }) { cal ->
                val selected = cal.id in selectedCalendarIds
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) accentColor.copy(alpha = 0.24f) else sheetInk(0x1A / 255f))
                        .border(1.dp, if (selected) accentColor else sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
                        .clickable { onToggleCalendar(cal.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(Color(cal.colorArgb), CircleShape)
                    )
                    Text(
                        text = cal.displayName,
                        color = if (selected) accentColor else sheetInk(),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    @Composable
    private fun SelectedDayAgendaCard(
        selectedDate: LocalDate,
        today: LocalDate,
        events: List<CalendarEventItem>,
        use24Hour: Boolean,
        accentColor: Color,
        onEventClick: (CalendarEventItem) -> Unit
    ) {
        val headerLabel = remember(selectedDate, today) {
            val dateStr = selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
            if (selectedDate == today) "Today • $dateStr" else dateStr
        }
        val timeFormatter = remember(use24Hour) {
            DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a", Locale.getDefault())
        }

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
                    text = headerLabel,
                    color = sheetInk(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (events.isEmpty()) "Clear" else "${events.size} event${if (events.size == 1) "" else "s"}",
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (events.isEmpty()) {
                Text(
                    text = "No events scheduled for this day.",
                    color = sheetInk(0x99 / 255f),
                    fontSize = 12.sp
                )
            } else {
                events.forEach { event ->
                    val timeText = if (event.allDay) {
                        "All day"
                    } else {
                        val zone = ZoneId.systemDefault()
                        val startStr = Instant.ofEpochMilli(event.startEpochMs).atZone(zone).format(timeFormatter)
                        val endStr = Instant.ofEpochMilli(event.endEpochMs).atZone(zone).format(timeFormatter)
                        "$startStr – $endStr"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(sheetInk(0x16 / 255f))
                            .clickable { onEventClick(event) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(32.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(event.colorArgb))
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = event.title,
                                color = sheetInk(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = if (event.location.isNotBlank()) "$timeText • ${event.location}" else timeText
                            Text(
                                text = meta,
                                color = sheetInk(0xB3 / 255f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    private fun openCalendarEvent(event: CalendarEventItem) {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId)
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startEpochMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endEpochMs)
        }
        if (BalLaunchHelper.startActivitySafely(this, viewIntent)) {
            finishWithoutWindowTransition()
        }
    }

    private fun openCalendarApp(date: LocalDate) {
        val epochMs = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val timeUri = CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time")
            .appendPath(epochMs.toString())
            .build()
        val viewIntent = Intent(Intent.ACTION_VIEW, timeUri)
        if (BalLaunchHelper.startActivitySafely(this, viewIntent)) {
            finishWithoutWindowTransition()
            return
        }
        val selectorIntent = Intent.makeMainSelectorActivity(
            Intent.ACTION_MAIN,
            Intent.CATEGORY_APP_CALENDAR
        )
        if (BalLaunchHelper.startActivitySafely(this, selectorIntent)) {
            finishWithoutWindowTransition()
        }
    }
}
