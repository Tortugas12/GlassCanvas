package com.glasscanvas.app.data.telemetry

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class WeatherHttpResponse(
    val statusCode: Int,
    val body: String
)

interface WeatherHttpClient {
    suspend fun get(url: String): WeatherHttpResponse
}

class UrlConnectionWeatherClient(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : WeatherHttpClient {
    override suspend fun get(url: String): WeatherHttpResponse = withContext(ioDispatcher) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "GlassCanvas-Android/1.0")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            WeatherHttpResponse(statusCode = code, body = body)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 8_000
        const val READ_TIMEOUT_MS = 10_000
    }
}

class WeatherRepository(
    private val httpClient: WeatherHttpClient = UrlConnectionWeatherClient(),
    private val cache: WeatherCache? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val _weatherFlow = MutableStateFlow(WeatherState())
    val weatherFlow: StateFlow<WeatherState> = _weatherFlow.asStateFlow()

    private var consecutiveRateLimitErrors = 0
    private var lastRequestKey: String? = null
    private var backoffRequestKey: String? = null
    private val restoreMutex = Mutex()
    private var isRestored = false

    /** Shows the forecast saved by an earlier run until a newer one arrives. */
    suspend fun restoreSavedForecast() = restoreMutex.withLock {
        if (isRestored) return@withLock
        isRestored = true
        val saved = cache?.load() ?: return@withLock
        lastRequestKey = saved.requestKey
        _weatherFlow.update {
            it.copy(snapshot = saved.snapshot, isStale = isStale(saved.snapshot, clockMs()))
        }
    }

    private fun isStale(snapshot: WeatherSnapshot, now: Long): Boolean =
        now - snapshot.fetchedAtEpochMs > STALE_THRESHOLD_MS

    suspend fun fetchForecast(
        latitude: Double,
        longitude: Double,
        locationName: String = "",
        useFahrenheit: Boolean = false,
        forceRefresh: Boolean = false
    ): WeatherState {
        restoreSavedForecast()
        val now = clockMs()
        val requestKey = String.format(Locale.US, "%.3f,%.3f,%b", latitude, longitude, useFahrenheit)
        val currentState = _weatherFlow.value
        val cached = currentState.snapshot

        if (!forceRefresh && cached != null && lastRequestKey == requestKey) {
            val ageMs = now - cached.fetchedAtEpochMs
            if (ageMs in 0 until CACHE_TTL_MS) {
                return currentState
            }
        }

        if (now < currentState.backoffUntilEpochMs && backoffRequestKey == requestKey) {
            val updated = currentState.copy(isStale = cached != null && isStale(cached, now))
            _weatherFlow.value = updated
            return updated
        }

        _weatherFlow.value = currentState.copy(isLoading = true)
        val url = buildForecastUrl(latitude, longitude, useFahrenheit)

        val response = try {
            httpClient.get(url)
        } catch (_: IOException) {
            return handleFailure(now, requestKey, ERROR_UNREACHABLE, isRateLimit = false)
        } catch (ex: CancellationException) {
            _weatherFlow.update { it.copy(isLoading = false) }
            throw ex
        }

        if (response.statusCode == 429 || response.statusCode == 503) {
            return handleFailure(now, requestKey, ERROR_SERVICE, isRateLimit = true)
        }
        if (response.statusCode !in 200..299) {
            return handleFailure(now, requestKey, ERROR_SERVICE, isRateLimit = false)
        }

        val parsed = parseForecastResponse(
            rawBody = response.body,
            locationName = locationName.ifBlank { String.format(Locale.US, "%.2f, %.2f", latitude, longitude) },
            useFahrenheit = useFahrenheit,
            fetchedAtEpochMs = now
        ) ?: return handleFailure(now, requestKey, ERROR_SERVICE, isRateLimit = false)

        consecutiveRateLimitErrors = 0
        lastRequestKey = requestKey
        val freshState = WeatherState(
            snapshot = parsed,
            isLoading = false,
            isStale = false,
            backoffUntilEpochMs = 0L,
            lastError = null
        )
        _weatherFlow.value = freshState
        cache?.save(CachedForecast(requestKey, parsed))
        return freshState
    }

    /** Returns the matching cities, or `null` when the search could not reach the weather service. */
    suspend fun searchCities(query: String): List<GeocodingCity>? {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5"
        val response = runCatching { httpClient.get(url) }.getOrNull() ?: return null
        if (response.statusCode !in 200..299) return null

        return runCatching {
            val dto = json.decodeFromString<OpenMeteoGeocodingResponse>(response.body)
            dto.results
                .filter { it.name.isNotBlank() }
                .map {
                    GeocodingCity(
                        name = it.name,
                        latitude = it.latitude,
                        longitude = it.longitude,
                        country = it.country,
                        admin1 = it.admin1
                    )
                }
        }.getOrNull()
    }

    private fun handleFailure(now: Long, requestKey: String, error: String, isRateLimit: Boolean): WeatherState {
        val prev = _weatherFlow.value
        val backoffUntil = if (isRateLimit) {
            val stepIndex = consecutiveRateLimitErrors.coerceAtMost(BACKOFF_STEPS_MS.lastIndex)
            consecutiveRateLimitErrors += 1
            backoffRequestKey = requestKey
            now + BACKOFF_STEPS_MS[stepIndex]
        } else {
            prev.backoffUntilEpochMs
        }
        // An old forecast is worth showing, but not under the name of a different place.
        val cached = prev.snapshot?.takeIf { placeOf(lastRequestKey) == placeOf(requestKey) }
        val isStale = cached != null && isStale(cached, now)
        val next = prev.copy(
            snapshot = cached,
            isLoading = false,
            isStale = isStale,
            backoffUntilEpochMs = backoffUntil,
            lastError = error
        )
        _weatherFlow.value = next
        return next
    }

    internal fun parseForecastResponse(
        rawBody: String,
        locationName: String,
        useFahrenheit: Boolean,
        fetchedAtEpochMs: Long
    ): WeatherSnapshot? = runCatching {
        val dto = json.decodeFromString<OpenMeteoForecastResponse>(rawBody)
        val current = dto.current ?: return null
        if (current.temperature2m.isNaN()) return null

        val isDay = current.isDay == 1
        val dailyDto = dto.daily
        val dailyCount = dailyDto?.time?.size ?: 0
        val dailyList = (0 until dailyCount).mapNotNull { index ->
            val max = dailyDto?.temperature2mMax?.getOrNull(index) ?: return@mapNotNull null
            val min = dailyDto.temperature2mMin.getOrNull(index) ?: return@mapNotNull null
            val code = dailyDto.weatherCode.getOrNull(index) ?: 0
            val precip = dailyDto.precipitationProbabilityMax.getOrNull(index) ?: 0
            DailyForecastItem(
                dateIso = dailyDto.time[index],
                weatherCode = code,
                condition = WmoWeatherMapper.describe(code, isDay = true),
                tempMax = max,
                tempMin = min,
                precipitationProbMax = precip.coerceIn(0, 100)
            )
        }

        WeatherSnapshot(
            locationName = locationName,
            latitude = dto.latitude,
            longitude = dto.longitude,
            temperature = current.temperature2m,
            apparentTemperature = if (current.apparentTemperature.isNaN()) {
                current.temperature2m
            } else {
                current.apparentTemperature
            },
            humidityPercent = current.relativeHumidity2m.coerceIn(0, 100),
            windSpeed = current.windSpeed10m.coerceAtLeast(0.0),
            weatherCode = current.weatherCode,
            isDay = isDay,
            condition = WmoWeatherMapper.describe(current.weatherCode, isDay = isDay),
            useFahrenheit = useFahrenheit,
            daily = dailyList,
            fetchedAtEpochMs = fetchedAtEpochMs
        )
    }.getOrNull()

    private fun placeOf(requestKey: String?): String? = requestKey?.substringBeforeLast(',')

    companion object {
        internal const val ERROR_UNREACHABLE =
            "Can't reach the weather service. The forecast updates when you're back online."
        internal const val ERROR_SERVICE = "The weather service isn't responding properly. Trying again soon."
        const val CACHE_TTL_MS = 30L * 60L * 1000L
        const val STALE_THRESHOLD_MS = 6L * 60L * 60L * 1000L
        val BACKOFF_STEPS_MS = longArrayOf(
            15L * 60L * 1000L,
            30L * 60L * 1000L,
            60L * 60L * 1000L
        )

        fun buildForecastUrl(latitude: Double, longitude: Double, useFahrenheit: Boolean): String {
            val tempUnit = if (useFahrenheit) "fahrenheit" else "celsius"
            val windUnit = if (useFahrenheit) "mph" else "kmh"
            return String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=%.5f&longitude=%.5f" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&temperature_unit=%s&wind_speed_unit=%s&timezone=auto&forecast_days=5",
                latitude,
                longitude,
                tempUnit,
                windUnit
            )
        }
    }
}
