package com.glasscanvas.app.data.telemetry

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarDateMapperTest {

    @Test
    fun `resolveEventDates maps single-day UTC all-day event without timezone off-by-one shift`() {
        val startMs = Instant.parse("2026-12-12T00:00:00Z").toEpochMilli()
        val endMs = Instant.parse("2026-12-13T00:00:00Z").toEpochMilli()

        val nyResult = CalendarDateMapper.resolveEventDates(
            startEpochMs = startMs,
            endEpochMs = endMs,
            allDay = true,
            localZone = ZoneId.of("America/New_York")
        )
        assertEquals(LocalDate.of(2026, 12, 12), nyResult.first)
        assertEquals(LocalDate.of(2026, 12, 12), nyResult.second)

        val tokyoResult = CalendarDateMapper.resolveEventDates(
            startEpochMs = startMs,
            endEpochMs = endMs,
            allDay = true,
            localZone = ZoneId.of("Asia/Tokyo")
        )
        assertEquals(LocalDate.of(2026, 12, 12), tokyoResult.first)
        assertEquals(LocalDate.of(2026, 12, 12), tokyoResult.second)
    }

    @Test
    fun `resolveEventDates maps multi-day UTC all-day event with exclusive end date`() {
        val startMs = Instant.parse("2026-12-12T00:00:00Z").toEpochMilli()
        val endMs = Instant.parse("2026-12-15T00:00:00Z").toEpochMilli()

        val (startDate, endDateInclusive) = CalendarDateMapper.resolveEventDates(
            startEpochMs = startMs,
            endEpochMs = endMs,
            allDay = true,
            localZone = ZoneId.of("America/Los_Angeles")
        )

        assertEquals(LocalDate.of(2026, 12, 12), startDate)
        assertEquals(LocalDate.of(2026, 12, 14), endDateInclusive)
    }

    @Test
    fun `resolveEventDates handles timed event ending at local midnight without spilling to next day`() {
        val zone = ZoneId.of("America/New_York")
        val startMs = LocalDate.of(2026, 12, 10).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
        val endMs = LocalDate.of(2026, 12, 11).atStartOfDay(zone).toInstant().toEpochMilli()

        val (startDate, endDateInclusive) = CalendarDateMapper.resolveEventDates(
            startEpochMs = startMs,
            endEpochMs = endMs,
            allDay = false,
            localZone = zone
        )

        assertEquals(LocalDate.of(2026, 12, 10), startDate)
        assertEquals(LocalDate.of(2026, 12, 10), endDateInclusive)
    }

    @Test
    fun `expandMonthDaysWithEvents expands multi-day spans and clips to month bounds`() {
        val month = YearMonth.of(2026, 12)
        val crossMonthEvent = CalendarEventItem(
            eventId = 1L,
            calendarId = "1",
            title = "Holiday Trip",
            startEpochMs = 0L,
            endEpochMs = 0L,
            allDay = true,
            colorArgb = 0xFF42A5F5.toInt(),
            location = "",
            startDate = LocalDate.of(2026, 11, 29),
            endDateInclusive = LocalDate.of(2026, 12, 3)
        )
        val singleDayEvent = CalendarEventItem(
            eventId = 2L,
            calendarId = "1",
            title = "Standup",
            startEpochMs = 0L,
            endEpochMs = 0L,
            allDay = false,
            colorArgb = 0xFF66BB6A.toInt(),
            location = "Room A",
            startDate = LocalDate.of(2026, 12, 3),
            endDateInclusive = LocalDate.of(2026, 12, 3)
        )
        val outOfMonthEvent = CalendarEventItem(
            eventId = 3L,
            calendarId = "1",
            title = "January Kickoff",
            startEpochMs = 0L,
            endEpochMs = 0L,
            allDay = true,
            colorArgb = 0xFFEF5350.toInt(),
            location = "",
            startDate = LocalDate.of(2027, 1, 2),
            endDateInclusive = LocalDate.of(2027, 1, 2)
        )

        val expanded = CalendarDateMapper.expandMonthDaysWithEvents(
            events = listOf(crossMonthEvent, singleDayEvent, outOfMonthEvent),
            month = month
        )

        assertFalse(expanded.containsKey(LocalDate.of(2026, 11, 30)))
        assertEquals(listOf(crossMonthEvent), expanded[LocalDate.of(2026, 12, 1)])
        assertEquals(listOf(crossMonthEvent), expanded[LocalDate.of(2026, 12, 2)])
        assertEquals(listOf(crossMonthEvent, singleDayEvent), expanded[LocalDate.of(2026, 12, 3)])
        assertTrue(expanded[LocalDate.of(2026, 12, 4)].isNullOrEmpty())
        assertFalse(expanded.containsKey(LocalDate.of(2027, 1, 2)))
    }
}
