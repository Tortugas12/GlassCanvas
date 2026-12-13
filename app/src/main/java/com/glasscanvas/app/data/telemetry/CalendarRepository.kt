package com.glasscanvas.app.data.telemetry

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

data class CalendarAccountInfo(
    val id: String,
    val displayName: String,
    val accountName: String,
    val colorArgb: Int
)

data class CalendarEventItem(
    val eventId: Long,
    val calendarId: String,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val allDay: Boolean,
    val colorArgb: Int,
    val location: String,
    val startDate: LocalDate,
    val endDateInclusive: LocalDate
)

object CalendarDateMapper {
    fun resolveEventDates(
        startEpochMs: Long,
        endEpochMs: Long,
        allDay: Boolean,
        localZone: ZoneId = ZoneId.systemDefault()
    ): Pair<LocalDate, LocalDate> {
        if (allDay) {
            // Android CalendarContract stores all-day timestamps as UTC midnight with an exclusive end date.
            val startDate = Instant.ofEpochMilli(startEpochMs)
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
            val safeEndMs = endEpochMs.coerceAtLeast(startEpochMs)
            val rawEndDate = Instant.ofEpochMilli(safeEndMs)
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
            val endDateInclusive = if (rawEndDate.isAfter(startDate)) {
                rawEndDate.minusDays(1)
            } else {
                startDate
            }
            return startDate to endDateInclusive
        }

        val startZdt = Instant.ofEpochMilli(startEpochMs).atZone(localZone)
        val startDate = startZdt.toLocalDate()
        if (endEpochMs <= startEpochMs) {
            return startDate to startDate
        }
        val endZdt = Instant.ofEpochMilli(endEpochMs).atZone(localZone)
        val rawEndDate = endZdt.toLocalDate()
        val endDateInclusive = when {
            endZdt.toLocalTime() == LocalTime.MIDNIGHT && rawEndDate.isAfter(startDate) ->
                rawEndDate.minusDays(1)
            rawEndDate.isBefore(startDate) -> startDate
            else -> rawEndDate
        }
        return startDate to endDateInclusive
    }

    fun expandMonthDaysWithEvents(
        events: List<CalendarEventItem>,
        month: YearMonth
    ): Map<LocalDate, List<CalendarEventItem>> {
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        val result = LinkedHashMap<LocalDate, MutableList<CalendarEventItem>>()

        for (event in events) {
            if (event.endDateInclusive.isBefore(monthStart) || event.startDate.isAfter(monthEnd)) {
                continue
            }
            var cursor = if (event.startDate.isBefore(monthStart)) monthStart else event.startDate
            val lastDay = if (event.endDateInclusive.isAfter(monthEnd)) monthEnd else event.endDateInclusive
            while (!cursor.isAfter(lastDay)) {
                result.getOrPut(cursor) { mutableListOf() }.add(event)
                cursor = cursor.plusDays(1)
            }
        }
        return result
    }
}

class CalendarRepository(context: Context) {
    private val appContext = context.applicationContext

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

    fun getAvailableCalendars(): List<CalendarAccountInfo> {
        if (!hasCalendarPermission()) return emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR
        )
        val selection = "${CalendarContract.Calendars.VISIBLE} = 1"
        val sortOrder = "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"

        return runCatching {
            val calendars = mutableListOf<CalendarAccountInfo>()
            appContext.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val accountIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx).toString()
                    val accountName = cursor.getString(accountIdx).orEmpty()
                    val displayName = cursor.getString(nameIdx).orEmpty()
                        .ifBlank { accountName.ifBlank { "Calendar" } }
                    val rawColor = cursor.getInt(colorIdx)
                    val colorArgb = if (rawColor != 0) rawColor else DEFAULT_CALENDAR_COLOR_ARGB
                    calendars += CalendarAccountInfo(
                        id = id,
                        displayName = displayName,
                        accountName = accountName,
                        colorArgb = colorArgb
                    )
                }
            }
            calendars
        }.getOrDefault(emptyList())
    }

    fun getEventsForMonth(
        month: YearMonth,
        selectedCalendarIds: Set<String> = emptySet(),
        localZone: ZoneId = ZoneId.systemDefault()
    ): List<CalendarEventItem> {
        if (!hasCalendarPermission()) return emptyList()

        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        // Query with a 1-day buffer on each side to safely capture UTC all-day spans across timezones.
        val startMs = monthStart.minusDays(1).atStartOfDay(localZone).toInstant().toEpochMilli()
        val endMs = monthEnd.plusDays(2).atStartOfDay(localZone).toInstant().toEpochMilli()

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, startMs)
        ContentUris.appendId(uriBuilder, endMs)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.EVENT_LOCATION
        )
        val selection = "${CalendarContract.Instances.VISIBLE} = 1"
        val sortOrder = "${CalendarContract.Instances.BEGIN} ASC, ${CalendarContract.Instances.TITLE} ASC"

        return runCatching {
            val events = mutableListOf<CalendarEventItem>()
            appContext.contentResolver.query(
                uriBuilder.build(),
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val eventIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val calendarIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)
                val locationIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)

                while (cursor.moveToNext()) {
                    val calendarId = cursor.getLong(calendarIdIdx).toString()
                    if (selectedCalendarIds.isNotEmpty() && calendarId !in selectedCalendarIds) {
                        continue
                    }
                    val beginMs = cursor.getLong(beginIdx)
                    val rawEndMs = cursor.getLong(endIdx).coerceAtLeast(beginMs)
                    val allDay = cursor.getInt(allDayIdx) != 0
                    val (startDate, endDateInclusive) = CalendarDateMapper.resolveEventDates(
                        startEpochMs = beginMs,
                        endEpochMs = rawEndMs,
                        allDay = allDay,
                        localZone = localZone
                    )
                    if (endDateInclusive.isBefore(monthStart) || startDate.isAfter(monthEnd)) {
                        continue
                    }
                    val rawColor = cursor.getInt(colorIdx)
                    val colorArgb = if (rawColor != 0) rawColor else DEFAULT_CALENDAR_COLOR_ARGB
                    events += CalendarEventItem(
                        eventId = cursor.getLong(eventIdIdx),
                        calendarId = calendarId,
                        title = cursor.getString(titleIdx).orEmpty().ifBlank { "(No title)" },
                        startEpochMs = beginMs,
                        endEpochMs = rawEndMs,
                        allDay = allDay,
                        colorArgb = colorArgb,
                        location = cursor.getString(locationIdx).orEmpty().trim(),
                        startDate = startDate,
                        endDateInclusive = endDateInclusive
                    )
                }
            }
            events.sortedWith(
                compareBy<CalendarEventItem> { it.startDate }
                    .thenByDescending { it.allDay }
                    .thenBy { it.startEpochMs }
                    .thenBy { it.title }
            )
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val DEFAULT_CALENDAR_COLOR_ARGB: Int = 0xFF42A5F5.toInt()
    }
}
