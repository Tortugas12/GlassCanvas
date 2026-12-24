package com.glasscanvas.app.ui.sheets

import com.glasscanvas.app.data.telemetry.DailyForecastItem
import com.glasscanvas.app.data.telemetry.MediaPlaybackSnapshot
import com.glasscanvas.app.data.telemetry.NetworkKind
import com.glasscanvas.app.data.telemetry.SystemStatsSnapshot
import com.glasscanvas.app.data.telemetry.ThermalLevel
import com.glasscanvas.app.data.telemetry.WeatherCondition
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.engine.GlassWallpaperService
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetStateTest {

    @Test
    fun `sheet readability floor enforces at least 90 percent opacity`() {
        assertEquals(0.90f, SheetChromeSpec.resolvedSheetAlpha(0.18f), 0.001f)
        assertEquals(0.90f, SheetChromeSpec.resolvedSheetAlpha(0.55f), 0.001f)
        assertEquals(0.94f, SheetChromeSpec.resolvedSheetAlpha(0.94f), 0.001f)
        assertEquals(0.97f, SheetChromeSpec.resolvedSheetAlpha(1.00f), 0.001f)
    }

    @Test
    fun `notification group expand reducer toggles package membership`() {
        val initial = setOf("com.example.mail")
        val added = NotificationSheetReducer.toggleExpanded(initial, "com.example.chat")
        assertTrue("com.example.chat" in added)
        assertTrue("com.example.mail" in added)

        val removed = NotificationSheetReducer.toggleExpanded(added, "com.example.mail")
        assertFalse("com.example.mail" in removed)
        assertTrue("com.example.chat" in removed)
    }

    @Test
    fun `folder sheet resolver finds module in requested profile or falls back across profiles`() {
        val folder = ModuleInstance(
            id = "folder-1",
            type = ModuleType.APP_FOLDER,
            bounds = ModuleBounds(0.1f, 0.1f, 0.4f, 0.2f),
            config = ModuleConfig(
                folderName = "Media",
                items = listOf(DockItem("a1", "Music", packageName = "com.example.music"))
            )
        )
        val preset = PresetConfig(
            id = "p1",
            name = "Test",
            compactModules = emptyList(),
            expandedModules = listOf(folder)
        )

        val direct = FolderSheetResolver.resolveFolderModule(preset, "folder-1", ScreenProfile.EXPANDED.name)
        assertNotNull(direct)
        assertEquals("Media", direct?.config?.folderName)

        val fallback = FolderSheetResolver.resolveFolderModule(preset, "folder-1", ScreenProfile.COMPACT.name)
        assertNotNull(fallback)
        assertEquals("folder-1", fallback?.id)

        assertNull(FolderSheetResolver.resolveFolderModule(preset, "missing", ScreenProfile.COMPACT.name))
    }

    @Test
    fun `folder sheet title resolves cleanly for folder dock and web shortcuts`() {
        val dock = ModuleInstance(
            id = "dock-1",
            type = ModuleType.QUICK_DOCK,
            bounds = ModuleBounds(0f, 0.8f, 1f, 0.1f),
            config = ModuleConfig(title = "Quick Dock")
        )
        val web = ModuleInstance(
            id = "web-1",
            type = ModuleType.WEB_SHORTCUTS,
            bounds = ModuleBounds(0f, 0.5f, 0.5f, 0.2f),
            config = ModuleConfig(title = "")
        )
        val folder = ModuleInstance(
            id = "folder-1",
            type = ModuleType.APP_FOLDER,
            bounds = ModuleBounds(0f, 0.5f, 0.5f, 0.2f),
            config = ModuleConfig(folderName = "Workspace")
        )
        assertEquals("Quick Dock", FolderSheetResolver.resolveTitle(dock))
        assertEquals("Web Shortcuts", FolderSheetResolver.resolveTitle(web))
        assertEquals("Workspace", FolderSheetResolver.resolveTitle(folder))
        assertEquals("Folder", FolderSheetResolver.resolveTitle(null))
    }

    @Test
    fun `weather forecast formatter renders Celsius and Fahrenheit ranges`() {
        val day = DailyForecastItem(
            dateIso = "2026-12-12",
            weatherCode = 0,
            condition = WeatherCondition("Clear", "sun"),
            tempMax = 21.6,
            tempMin = 12.2
        )
        assertEquals("12°C / 22°C", WeatherForecastFormatter.formatRange(day, useFahrenheit = false))
        assertEquals("12°F / 22°F", WeatherForecastFormatter.formatRange(day, useFahrenheit = true))
    }

    @Test
    fun `every ModuleType routes to a card-matched translucent sheet activity`() {
        val expected = mapOf(
            ModuleType.NOTIFICATIONS to GlassWallpaperService.SHEET_NOTIFICATIONS,
            ModuleType.WEATHER to GlassWallpaperService.SHEET_WEATHER,
            ModuleType.APP_FOLDER to GlassWallpaperService.SHEET_FOLDER,
            ModuleType.QUICK_DOCK to GlassWallpaperService.SHEET_FOLDER,
            ModuleType.WEB_SHORTCUTS to GlassWallpaperService.SHEET_FOLDER,
            ModuleType.SYSTEM_STATS to GlassWallpaperService.SHEET_SYSTEM_STATS,
            ModuleType.BATTERY_CARD to GlassWallpaperService.SHEET_BATTERY,
            ModuleType.MEDIA_PLAYER to GlassWallpaperService.SHEET_MEDIA_HUB,
            ModuleType.CLOCK to GlassWallpaperService.SHEET_ALARMS,
            ModuleType.CALENDAR_DATE to GlassWallpaperService.SHEET_CLOCK_DETAIL,
            ModuleType.GLOBAL_SEARCH to GlassWallpaperService.SHEET_GLOBAL_SEARCH
        )
        assertEquals(ModuleType.entries.toSet(), expected.keys)
        for (type in ModuleType.entries) {
            assertEquals(expected[type], GlassWallpaperService.sheetClassNameFor(type))
        }
    }

    @Test
    fun `popupEnabled guard suppresses sheet launch when disabled`() {
        val enabledMod = ModuleInstance(
            id = "mod-1",
            type = ModuleType.BATTERY_CARD,
            bounds = ModuleBounds(0f, 0f, 0.5f, 0.2f),
            config = ModuleConfig(popupEnabled = true)
        )
        val disabledMod = enabledMod.copy(config = enabledMod.config.copy(popupEnabled = false))
        assertEquals(
            GlassWallpaperService.SHEET_BATTERY,
            GlassWallpaperService.sheetClassNameOrNullFor(enabledMod)
        )
        assertNull(GlassWallpaperService.sheetClassNameOrNullFor(disabledMod))
    }

    @Test
    fun `system stats sheet mapper formats battery ram storage network and thermal`() {
        val snapshot = SystemStatsSnapshot(
            batteryPercent = 82,
            isCharging = true,
            batteryWattageW = 24.5f,
            batteryTempC = 33.4f,
            ramUsedMb = 6144L,
            ramTotalMb = 12288L,
            storageUsedGb = 128.4f,
            storageTotalGb = 256.0f,
            networkKind = NetworkKind.WIFI,
            thermalLevel = ThermalLevel.LIGHT
        )
        val state = SystemStatsSheetMapper.map(snapshot)
        assertEquals("82% • Charging", state.batteryHeadline)
        assertEquals("24.5 W • 33.4°C", state.batteryDetail)
        assertEquals(0.82f, state.batteryFraction, 0.001f)
        assertEquals("6.0 / 12.0 GB (50%)", state.ramValue)
        assertEquals("128.4 / 256.0 GB (50%)", state.storageValue)
        assertEquals("Wi-Fi Connected", state.networkLabel)
        assertEquals("Light", state.thermalLabel)

        val emptyState = SystemStatsSheetMapper.map(SystemStatsSnapshot())
        assertEquals("0% • Discharging", emptyState.batteryHeadline)
        assertEquals("Unavailable", emptyState.ramValue)
        assertEquals("Unavailable", emptyState.storageValue)
        assertEquals("Offline", emptyState.networkLabel)
        assertEquals("Nominal", emptyState.thermalLabel)
    }

    @Test
    fun `media hub sheet mapper handles active playing paused and idle states`() {
        val playing = MediaHubSheetMapper.map(
            MediaPlaybackSnapshot(
                hasActiveSession = true,
                packageName = "com.spotify.music",
                title = "Midnight City",
                artist = "M83",
                album = "Hurry Up",
                isPlaying = true,
                positionMs = 65_000L,
                durationMs = 243_000L
            )
        )
        assertEquals("Midnight City", playing.title)
        assertEquals("M83 • Hurry Up", playing.subtitle)
        assertEquals("Playing", playing.statusLabel)
        assertEquals("Pause", playing.playPauseLabel)
        assertEquals("1:05 / 4:03", playing.durationLabel)
        assertTrue(playing.canControl)
        assertTrue(playing.canOpenPlayer)

        val idle = MediaHubSheetMapper.map(MediaPlaybackSnapshot())
        assertEquals("No Active Media", idle.title)
        assertEquals("Idle", idle.statusLabel)
        assertEquals("Play", idle.playPauseLabel)
        assertNull(idle.durationLabel)
        assertFalse(idle.canControl)
        assertFalse(idle.canPlayPause)
        assertFalse(idle.canOpenPlayer)

        val selectedCold = MediaHubSheetMapper.map(
            MediaPlaybackSnapshot(
                hasActiveSession = false,
                packageName = "com.apple.android.music",
                title = "Apple Music",
                artist = "Ready to play",
                isPlaying = false
            )
        )
        assertEquals("Apple Music", selectedCold.title)
        assertEquals("Ready to play", selectedCold.subtitle)
        assertEquals("Ready", selectedCold.statusLabel)
        assertEquals("Play", selectedCold.playPauseLabel)
        assertFalse(selectedCold.canControl)
        assertTrue(selectedCold.canPlayPause)
        assertTrue(selectedCold.canOpenPlayer)
    }

    @Test
    fun `sheet tap-origin clamping handles out-of-range and non-finite coordinates`() {
        assertEquals(0.0f, SheetChromeSpec.clampOrigin(-0.4f), 0.0001f)
        assertEquals(1.0f, SheetChromeSpec.clampOrigin(1.7f), 0.0001f)
        assertEquals(0.35f, SheetChromeSpec.clampOrigin(0.35f), 0.0001f)
        assertEquals(0.5f, SheetChromeSpec.clampOrigin(Float.NaN), 0.0001f)
        assertEquals(0.5f, SheetChromeSpec.clampOrigin(Float.POSITIVE_INFINITY), 0.0001f)
    }

    @Test
    fun `media source manager reducer reorders up and down safely`() {
        val initial = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), MediaSourceManagerReducer.moveUp(initial, "b"))
        assertEquals(initial, MediaSourceManagerReducer.moveUp(initial, "a"))
        assertEquals(listOf("a", "c", "b"), MediaSourceManagerReducer.moveDown(initial, "b"))
        assertEquals(initial, MediaSourceManagerReducer.moveDown(initial, "c"))
    }

    @Test
    fun `clock detail formatter formats 24h and 12h time full date and timezone`() {
        val epochMs = Instant.parse("2026-12-11T15:04:05Z").toEpochMilli()
        val utc = ZoneId.of("UTC")

        val state24 = ClockDetailFormatter.format(epochMs, use24Hour = true, zoneId = utc, locale = Locale.US)
        assertEquals("15:04:05", state24.timeText)
        assertEquals("Friday, December 11, 2026", state24.fullDateText)
        assertTrue(state24.timezoneLabel.contains("UTC"))
        assertTrue(state24.calendarMeta.contains("Day 345"))

        val state12 = ClockDetailFormatter.format(epochMs, use24Hour = false, zoneId = utc, locale = Locale.US)
        assertEquals("3:04:05 PM", state12.timeText)
    }

    @Test
    fun `alarms sheet formatter formats today tomorrow future days and countdowns`() {
        val utc = ZoneId.of("UTC")
        val now = Instant.parse("2026-12-23T22:00:00Z").toEpochMilli()
        val tomorrowAlarm = Instant.parse("2026-12-24T06:30:00Z").toEpochMilli()

        val tomorrow12 = AlarmsSheetFormatter.formatNextAlarm(
            triggerEpochMs = tomorrowAlarm,
            nowEpochMs = now,
            use24Hour = false,
            zoneId = utc,
            locale = Locale.US
        )
        assertEquals("6:30 AM", tomorrow12.timeText)
        assertTrue(tomorrow12.dayLabel.startsWith("Tomorrow"))
        assertEquals("in 8h 30m", tomorrow12.countdownLabel)

        val todayAlarm = Instant.parse("2026-12-23T22:45:00Z").toEpochMilli()
        val today24 = AlarmsSheetFormatter.formatNextAlarm(
            triggerEpochMs = todayAlarm,
            nowEpochMs = now,
            use24Hour = true,
            zoneId = utc,
            locale = Locale.US
        )
        assertEquals("22:45", today24.timeText)
        assertTrue(today24.dayLabel.startsWith("Today"))
        assertEquals("in 45m", today24.countdownLabel)

        val soonAlarm = Instant.parse("2026-12-23T22:00:30Z").toEpochMilli()
        val soon = AlarmsSheetFormatter.formatNextAlarm(
            triggerEpochMs = soonAlarm,
            nowEpochMs = now,
            use24Hour = false,
            zoneId = utc,
            locale = Locale.US
        )
        assertEquals("Ringing soon", soon.countdownLabel)
    }

    @Test
    fun `notification badge formatter hides zero and caps at 99 plus`() {
        assertNull(com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(0))
        assertNull(com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(-3))
        assertEquals("1", com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(1))
        assertEquals("42", com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(42))
        assertEquals("99", com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(99))
        assertEquals("99+", com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(100))
        assertEquals("99+", com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(250))
    }

    @Test
    fun `clock app launcher identifies Samsung Google and AOSP clock packages`() {
        assertTrue(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isAlarmNotificationPackage("com.sec.android.app.clockpackage"))
        assertTrue(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isAlarmNotificationPackage("com.google.android.deskclock"))
        assertTrue(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isAlarmNotificationPackage("com.android.deskclock"))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isAlarmNotificationPackage("com.whatsapp"))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isAlarmNotificationPackage(""))
    }

    @Test
    fun `clock alarm creator filter ignores non-clock schedulers and non-activity intents`() {
        assertTrue(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator("com.sec.android.app.clockpackage", isActivityIntent = true))
        assertTrue(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator("com.google.android.deskclock", isActivityIntent = true))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator("com.sec.android.app.clockpackage", isActivityIntent = false))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator("com.samsung.android.app.routines", isActivityIntent = true))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator("com.samsung.android.forest", isActivityIntent = true))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator("com.google.android.calendar", isActivityIntent = true))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator(null, isActivityIntent = true))
        assertFalse(com.glasscanvas.app.data.telemetry.ClockAppLauncher.isRealClockAlarmCreator("", isActivityIntent = true))
    }
}
