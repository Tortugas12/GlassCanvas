package com.glasscanvas.app.engine

import com.glasscanvas.app.data.telemetry.WeatherCondition
import com.glasscanvas.app.data.telemetry.WeatherSnapshot
import com.glasscanvas.app.domain.model.BackgroundType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgslShadersTest {

    @Test
    fun `all shader programs declare layout(color) for color uniforms`() {
        assertEquals(7, ShaderProgram.entries.size)
        ShaderProgram.entries.forEach { program ->
            val src = AgslShaders.sourceFor(program)
            assertTrue("$program missing layout(color) uPrimary", src.contains("layout(color) uniform half4 uPrimary;"))
            assertTrue("$program missing layout(color) uSecondary", src.contains("layout(color) uniform half4 uSecondary;"))
            assertTrue("$program missing layout(color) uAccent", src.contains("layout(color) uniform half4 uAccent;"))
        }
        assertTrue(
            "WEATHER_LIVE missing uWeatherMode uniform",
            AgslShaders.sourceFor(ShaderProgram.WEATHER_LIVE).contains("uniform float uWeatherMode;")
        )
    }

    @Test
    fun `programFor maps animated shaders and returns null for static backgrounds`() {
        assertEquals(ShaderProgram.AURORA_MESH, AgslShaders.programFor(BackgroundType.AURORA_SHADER))
        assertEquals(ShaderProgram.LIQUID_GLASS_FLOW, AgslShaders.programFor(BackgroundType.LIQUID_GLASS))
        assertEquals(ShaderProgram.STARFIELD_DRIFT, AgslShaders.programFor(BackgroundType.MESH_GRADIENT))
        assertEquals(ShaderProgram.WEATHER_LIVE, AgslShaders.programFor(BackgroundType.WEATHER_LIVE))
        assertEquals(ShaderProgram.PRISM_CAUSTICS, AgslShaders.programFor(BackgroundType.PRISM_CAUSTICS))
        assertEquals(ShaderProgram.CYBER_TOPO, AgslShaders.programFor(BackgroundType.CYBER_TOPO))
        assertEquals(ShaderProgram.SILK_RIBBONS, AgslShaders.programFor(BackgroundType.SILK_RIBBONS))
        assertNull(AgslShaders.programFor(BackgroundType.OLED_PURE_BLACK))
        assertNull(AgslShaders.programFor(BackgroundType.SOLID_COLOR))
        assertNull(AgslShaders.programFor(BackgroundType.CUSTOM_IMAGE))
    }

    @Test
    fun `weatherModeFor maps weather snapshots to expected shader modes`() {
        assertEquals(0f, AgslShaders.weatherModeFor(null), 0.001f)
        assertEquals(0f, AgslShaders.weatherModeFor(snapshotWith("sun", isDay = true)), 0.001f)
        assertEquals(1f, AgslShaders.weatherModeFor(snapshotWith("moon", isDay = false)), 0.001f)
        assertEquals(2f, AgslShaders.weatherModeFor(snapshotWith("cloud", isDay = true)), 0.001f)
        assertEquals(2f, AgslShaders.weatherModeFor(snapshotWith("fog", isDay = true)), 0.001f)
        assertEquals(2f, AgslShaders.weatherModeFor(snapshotWith("partly_cloudy", isDay = true)), 0.001f)
        assertEquals(3f, AgslShaders.weatherModeFor(snapshotWith("rain", isDay = true)), 0.001f)
        assertEquals(3f, AgslShaders.weatherModeFor(snapshotWith("drizzle", isDay = true)), 0.001f)
        assertEquals(4f, AgslShaders.weatherModeFor(snapshotWith("storm", isDay = false)), 0.001f)
        assertEquals(5f, AgslShaders.weatherModeFor(snapshotWith("snow", isDay = true)), 0.001f)
    }

    private fun snapshotWith(iconKey: String, isDay: Boolean): WeatherSnapshot = WeatherSnapshot(
        locationName = "Test",
        latitude = 0.0,
        longitude = 0.0,
        temperature = 20.0,
        apparentTemperature = 20.0,
        humidityPercent = 50,
        windSpeed = 5.0,
        weatherCode = 0,
        isDay = isDay,
        condition = WeatherCondition(label = iconKey, iconKey = iconKey),
        useFahrenheit = false
    )
}
