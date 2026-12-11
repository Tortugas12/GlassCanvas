package com.glasscanvas.app.ui.sheets

import com.glasscanvas.app.data.telemetry.DailyForecastItem
import com.glasscanvas.app.data.telemetry.WeatherCondition
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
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
}
