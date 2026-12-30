package com.glasscanvas.app.data.telemetry

import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherRepositoryTest {

    private val sampleForecastJson = """
        {
          "latitude": 37.7749,
          "longitude": -122.4194,
          "current": {
            "temperature_2m": 68.5,
            "apparent_temperature": 66.2,
            "relative_humidity_2m": 54,
            "weather_code": 2,
            "is_day": 1,
            "wind_speed_10m": 11.4
          },
          "daily": {
            "time": ["2026-12-11", "2026-12-12"],
            "weather_code": [2, 61],
            "temperature_2m_max": [70.0, 62.5],
            "temperature_2m_min": [52.0, 49.0],
            "precipitation_probability_max": [10, 75]
          }
        }
    """.trimIndent()

    @Test
    fun fetchForecast_parsesOpenMeteoJsonAndHonors30MinCacheTtl() = runTest {
        var now = 1_000_000L
        var calls = 0
        val client = object : WeatherHttpClient {
            override suspend fun get(url: String): WeatherHttpResponse {
                calls += 1
                return WeatherHttpResponse(200, sampleForecastJson)
            }
        }
        val repo = WeatherRepository(httpClient = client, clockMs = { now })

        val first = repo.fetchForecast(37.7749, -122.4194, "San Francisco", useFahrenheit = true)
        val snap = first.snapshot!!
        assertEquals(1, calls)
        assertEquals("San Francisco", snap.locationName)
        assertEquals(68.5, snap.temperature, 0.01)
        assertEquals("Partly Cloudy", snap.condition.label)
        assertEquals(2, snap.daily.size)
        assertEquals("Rain", snap.daily[1].condition.label)
        assertEquals(75, snap.daily[1].precipitationProbMax)

        // Within 30 minutes -> must hit cache, zero extra network calls
        now += 10L * 60L * 1000L
        val cached = repo.fetchForecast(37.7749, -122.4194, "San Francisco", useFahrenheit = true)
        assertEquals(1, calls)
        assertEquals(first.snapshot, cached.snapshot)
    }

    @Test
    fun fetchForecast_rateLimit429PreservesCacheAndAppliesExponentialBackoff() = runTest {
        var now = 1_000_000L
        var nextStatus = 200
        var calls = 0
        val client = object : WeatherHttpClient {
            override suspend fun get(url: String): WeatherHttpResponse {
                calls += 1
                return if (nextStatus == 200) {
                    WeatherHttpResponse(200, sampleForecastJson)
                } else {
                    WeatherHttpResponse(nextStatus, """{"error":true}""")
                }
            }
        }
        val repo = WeatherRepository(httpClient = client, clockMs = { now })

        val ok = repo.fetchForecast(37.7749, -122.4194, "SF")
        assertNotNull(ok.snapshot)

        // Advance past 30m TTL, receive 429 -> 15m backoff, cached snapshot preserved, not stale yet
        now += 31L * 60L * 1000L
        nextStatus = 429
        val backoff1 = repo.fetchForecast(37.7749, -122.4194, "SF")
        assertEquals(2, calls)
        assertNotNull(backoff1.snapshot)
        assertFalse(backoff1.isStale)
        assertEquals(now + 15L * 60L * 1000L, backoff1.backoffUntilEpochMs)

        // During backoff window -> must skip network call
        now += 5L * 60L * 1000L
        repo.fetchForecast(37.7749, -122.4194, "SF")
        assertEquals(2, calls)

        // Advance past 6h total age & past backoff -> 503 triggers 30m backoff + stale flag
        now += 6L * 60L * 60L * 1000L
        nextStatus = 503
        val backoff2 = repo.fetchForecast(37.7749, -122.4194, "SF")
        assertEquals(3, calls)
        assertTrue(backoff2.isStale)
        assertEquals(now + 30L * 60L * 1000L, backoff2.backoffUntilEpochMs)
    }

    @Test
    fun fetchForecast_timeoutAndMalformedJsonPreserveCachedSnapshot() = runTest {
        var now = 1_000_000L
        var mode = "ok"
        val client = object : WeatherHttpClient {
            override suspend fun get(url: String): WeatherHttpResponse = when (mode) {
                "ok" -> WeatherHttpResponse(200, sampleForecastJson)
                "timeout" -> throw IOException("SocketTimeoutException")
                else -> WeatherHttpResponse(200, "{ broken json")
            }
        }
        val repo = WeatherRepository(httpClient = client, clockMs = { now })

        val ok = repo.fetchForecast(37.7749, -122.4194, "SF")
        assertNotNull(ok.snapshot)

        now += 40L * 60L * 1000L
        mode = "timeout"
        val afterTimeout = repo.fetchForecast(37.7749, -122.4194, "SF")
        assertEquals(ok.snapshot, afterTimeout.snapshot)
        assertNotNull(afterTimeout.lastError)

        now += 40L * 60L * 1000L
        mode = "malformed"
        val afterMalformed = repo.fetchForecast(37.7749, -122.4194, "SF")
        assertEquals(ok.snapshot, afterMalformed.snapshot)
        assertNotNull(afterMalformed.lastError)
    }

    @Test
    fun wmoMapper_mapsDayNightAndSevereCodes() {
        assertEquals("sun", WmoWeatherMapper.describe(0, isDay = true).iconKey)
        assertEquals("moon", WmoWeatherMapper.describe(0, isDay = false).iconKey)
        assertEquals("Thunderstorm", WmoWeatherMapper.describe(95, isDay = true).label)
        assertEquals("Snow", WmoWeatherMapper.describe(73, isDay = true).label)
        assertEquals("Unknown", WmoWeatherMapper.describe(999, isDay = true).label)
    }

    @Test
    fun quickDockAndFaviconHelpers_supportLanAndCustomPorts() {
        assertEquals("http://192.168.1.10:8123", QuickDockResolver.normalizeWebUrl("192.168.1.10:8123"))
        assertEquals("http://homeassistant.local:8123", QuickDockResolver.normalizeWebUrl("homeassistant.local:8123"))
        assertEquals("https://github.com", QuickDockResolver.normalizeWebUrl("github.com"))
        assertNull(QuickDockResolver.normalizeWebUrl("   "))

        val candidates = FaviconFetcher.buildCandidateIconUrls("http://192.168.1.10:8123/lovelace")
        assertEquals(
            listOf(
                "http://192.168.1.10:8123/apple-touch-icon.png",
                "http://192.168.1.10:8123/favicon.ico"
            ),
            candidates
        )
        val href = FaviconFetcher.extractIconHrefFromHtml(
            """<html><head><link rel="shortcut icon" href="/static/icon.png"></head></html>"""
        )
        assertEquals("/static/icon.png", href)
    }

    @Test
    fun searchCities_and_fetchForecast_refreshesWhenCoordinatesOrUnitChange() = runTest {
        val geocodingJson = """
            {
              "results": [
                {
                  "name": "Seattle",
                  "latitude": 47.6062,
                  "longitude": -122.3321,
                  "country": "United States",
                  "admin1": "Washington"
                }
              ]
            }
        """.trimIndent()
        var now = 1_000_000L
        val requestedUrls = mutableListOf<String>()
        val client = object : WeatherHttpClient {
            override suspend fun get(url: String): WeatherHttpResponse {
                requestedUrls += url
                return if (url.contains("geocoding-api.open-meteo.com")) {
                    WeatherHttpResponse(200, geocodingJson)
                } else {
                    WeatherHttpResponse(200, sampleForecastJson)
                }
            }
        }
        val repo = WeatherRepository(httpClient = client, clockMs = { now })

        val cities = repo.searchCities("Seattle").orEmpty()
        assertEquals(1, cities.size)
        val picked = cities.first()
        assertEquals("Seattle, Washington, United States", picked.displayLabel)

        val first = repo.fetchForecast(
            latitude = picked.latitude,
            longitude = picked.longitude,
            locationName = picked.name,
            useFahrenheit = false
        )
        assertEquals("Seattle", first.snapshot?.locationName)
        assertFalse(first.snapshot?.useFahrenheit ?: true)

        // Switching unit within cache TTL must still trigger a new forecast request
        now += 60_000L
        val fahrenheit = repo.fetchForecast(
            latitude = picked.latitude,
            longitude = picked.longitude,
            locationName = picked.name,
            useFahrenheit = true
        )
        assertTrue(fahrenheit.snapshot?.useFahrenheit ?: false)

        // Switching coordinates within cache TTL must also fetch fresh forecast
        now += 60_000L
        val tokyo = repo.fetchForecast(
            latitude = 35.6762,
            longitude = 139.6503,
            locationName = "Tokyo",
            useFahrenheit = true
        )
        assertEquals("Tokyo", tokyo.snapshot?.locationName)
        assertEquals(4, requestedUrls.size)
    }

    private class MemoryCache(var saved: CachedForecast? = null) : WeatherCache {
        override suspend fun load(): CachedForecast? = saved
        override suspend fun save(forecast: CachedForecast) {
            saved = forecast
        }
    }

    private class FakeClient(private val body: String) : WeatherHttpClient {
        var calls = 0
        var isOnline = true
        var status = 200
        override suspend fun get(url: String): WeatherHttpResponse {
            calls++
            if (!isOnline) throw IOException("Unable to resolve host \"api.open-meteo.com\"")
            return WeatherHttpResponse(status, body)
        }
    }

    @Test
    fun `a saved forecast is shown after an offline restart`() = runTest {
        val cache = MemoryCache()
        val client = FakeClient(sampleForecastJson)
        WeatherRepository(client, cache, clockMs = { 1_000_000L }).fetchForecast(37.7749, -122.4194, "SF")

        client.isOnline = false
        val later = 1_000_000L + 7L * 60L * 60L * 1000L
        val restarted = WeatherRepository(client, cache, clockMs = { later })
        restarted.restoreSavedForecast()
        assertEquals("SF", restarted.weatherFlow.value.snapshot?.locationName)
        assertTrue(restarted.weatherFlow.value.isStale)

        val failed = restarted.fetchForecast(37.7749, -122.4194, "SF")
        assertNotNull(failed.snapshot)
        assertFalse(failed.lastError!!.contains("open-meteo"))
    }

    @Test
    fun `a failed fetch for a new place does not show the old place's weather`() = runTest {
        val client = FakeClient(sampleForecastJson)
        val repo = WeatherRepository(client, MemoryCache(), clockMs = { 1_000_000L })
        repo.fetchForecast(37.7749, -122.4194, "SF")
        client.isOnline = false
        assertNull(repo.fetchForecast(35.68, 139.69, "Tokyo").snapshot)
    }

    @Test
    fun `file cache survives a round trip and ignores damage`() = runTest {
        val dir = java.nio.file.Files.createTempDirectory("weather").toFile()
        try {
            val file = java.io.File(dir, "forecast.json")
            val memory = MemoryCache()
            WeatherRepository(FakeClient(sampleForecastJson), memory).fetchForecast(37.7749, -122.4194, "SF")
            assertNull(FileWeatherCache(file).load())
            FileWeatherCache(file).save(memory.saved!!)
            assertEquals(memory.saved, FileWeatherCache(file).load())
            file.writeText("{ broken")
            assertNull(FileWeatherCache(file).load())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `city search tells no matches apart from no connection`() = runTest {
        fun repoAnswering(answer: () -> WeatherHttpResponse) = WeatherRepository(
            httpClient = object : WeatherHttpClient {
                override suspend fun get(url: String): WeatherHttpResponse = answer()
            }
        )

        assertEquals(
            emptyList<GeocodingCity>(),
            repoAnswering { WeatherHttpResponse(200, "{}") }.searchCities("Xyzzy")
        )
        assertNull(repoAnswering { throw java.io.IOException("offline") }.searchCities("Berlin"))
        assertNull(repoAnswering { WeatherHttpResponse(503, "") }.searchCities("Berlin"))
    }
}
