package com.glasscanvas.app.data.telemetry

import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TelemetryHubWeatherTargetTest {

    @Test
    fun `expanded profile weather city wins over unconfigured compact weather module`() {
        val preset = PresetConfig(
            id = "test-preset",
            name = "Test",
            compactModules = listOf(
                ModuleInstance(
                    id = "c-weather",
                    type = ModuleType.WEATHER,
                    bounds = ModuleBounds(0f, 0f, 0.5f, 0.2f),
                    config = ModuleConfig(weatherCity = "", useFahrenheit = false)
                )
            ),
            expandedModules = listOf(
                ModuleInstance(
                    id = "e-weather",
                    type = ModuleType.WEATHER,
                    bounds = ModuleBounds(0f, 0f, 0.5f, 0.2f),
                    config = ModuleConfig(
                        weatherCity = "Tokyo",
                        weatherLat = 35.6762,
                        weatherLon = 139.6503,
                        useFahrenheit = false
                    )
                )
            )
        )

        val expandedTarget = TelemetryHub.resolveWeatherTarget(preset, ScreenProfile.EXPANDED)
        assertNotNull(expandedTarget)
        assertEquals(
            WeatherTargetKey(lat = 35.6762, lon = 139.6503, city = "Tokyo", useFahrenheit = false),
            expandedTarget
        )
    }

    @Test
    fun `active profile weather city wins when both profiles are configured`() {
        val preset = PresetConfig(
            id = "test-preset-both",
            name = "Test Both",
            compactModules = listOf(
                ModuleInstance(
                    id = "c-weather",
                    type = ModuleType.WEATHER,
                    bounds = ModuleBounds(0f, 0f, 0.5f, 0.2f),
                    config = ModuleConfig(
                        weatherCity = "Seattle",
                        weatherLat = 47.6062,
                        weatherLon = -122.3321,
                        useFahrenheit = true
                    )
                )
            ),
            expandedModules = listOf(
                ModuleInstance(
                    id = "e-weather",
                    type = ModuleType.WEATHER,
                    bounds = ModuleBounds(0f, 0f, 0.5f, 0.2f),
                    config = ModuleConfig(
                        weatherCity = "Tokyo",
                        weatherLat = 35.6762,
                        weatherLon = 139.6503,
                        useFahrenheit = false
                    )
                )
            )
        )

        assertEquals(
            WeatherTargetKey(lat = 47.6062, lon = -122.3321, city = "Seattle", useFahrenheit = true),
            TelemetryHub.resolveWeatherTarget(preset, ScreenProfile.COMPACT)
        )
        assertEquals(
            WeatherTargetKey(lat = 35.6762, lon = 139.6503, city = "Tokyo", useFahrenheit = false),
            TelemetryHub.resolveWeatherTarget(preset, ScreenProfile.EXPANDED)
        )
    }
}
