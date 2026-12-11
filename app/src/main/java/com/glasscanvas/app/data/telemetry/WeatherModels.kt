package com.glasscanvas.app.data.telemetry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WeatherCondition(
    val label: String,
    val iconKey: String
)

@Serializable
data class DailyForecastItem(
    val dateIso: String,
    val weatherCode: Int,
    val condition: WeatherCondition,
    val tempMax: Double,
    val tempMin: Double,
    val precipitationProbMax: Int = 0
)

@Serializable
data class WeatherSnapshot(
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val temperature: Double,
    val apparentTemperature: Double,
    val humidityPercent: Int,
    val windSpeed: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val condition: WeatherCondition,
    val useFahrenheit: Boolean,
    val daily: List<DailyForecastItem> = emptyList(),
    val fetchedAtEpochMs: Long = 0L
)

@Serializable
data class GeocodingCity(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String = "",
    val admin1: String = ""
) {
    val displayLabel: String
        get() = listOf(name, admin1, country).filter { it.isNotBlank() }.joinToString(", ")
}

data class WeatherState(
    val snapshot: WeatherSnapshot? = null,
    val isLoading: Boolean = false,
    val isStale: Boolean = false,
    val backoffUntilEpochMs: Long = 0L,
    val lastError: String? = null
)

@Serializable
internal data class OpenMeteoForecastResponse(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val current: OpenMeteoCurrentDto? = null,
    val daily: OpenMeteoDailyDto? = null
)

@Serializable
internal data class OpenMeteoCurrentDto(
    @SerialName("temperature_2m") val temperature2m: Double = Double.NaN,
    @SerialName("apparent_temperature") val apparentTemperature: Double = Double.NaN,
    @SerialName("relative_humidity_2m") val relativeHumidity2m: Int = 0,
    @SerialName("weather_code") val weatherCode: Int = 0,
    @SerialName("is_day") val isDay: Int = 1,
    @SerialName("wind_speed_10m") val windSpeed10m: Double = 0.0
)

@Serializable
internal data class OpenMeteoDailyDto(
    val time: List<String> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
    @SerialName("temperature_2m_max") val temperature2mMax: List<Double> = emptyList(),
    @SerialName("temperature_2m_min") val temperature2mMin: List<Double> = emptyList(),
    @SerialName("precipitation_probability_max") val precipitationProbabilityMax: List<Int> = emptyList()
)

@Serializable
internal data class OpenMeteoGeocodingResponse(
    val results: List<OpenMeteoGeocodingResultDto> = emptyList()
)

@Serializable
internal data class OpenMeteoGeocodingResultDto(
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val country: String = "",
    val admin1: String = ""
)

object WmoWeatherMapper {
    fun describe(code: Int, isDay: Boolean = true): WeatherCondition = when (code) {
        0 -> WeatherCondition("Clear", if (isDay) "sun" else "moon")
        1 -> WeatherCondition("Mostly Clear", if (isDay) "partly_cloudy" else "moon_cloud")
        2 -> WeatherCondition("Partly Cloudy", if (isDay) "partly_cloudy" else "moon_cloud")
        3 -> WeatherCondition("Overcast", "cloud")
        45, 48 -> WeatherCondition("Fog", "fog")
        51, 53, 55 -> WeatherCondition("Drizzle", "drizzle")
        56, 57 -> WeatherCondition("Freezing Drizzle", "sleet")
        61, 63, 65 -> WeatherCondition("Rain", "rain")
        66, 67 -> WeatherCondition("Freezing Rain", "sleet")
        71, 73, 75, 77 -> WeatherCondition("Snow", "snow")
        80, 81, 82 -> WeatherCondition("Rain Showers", "rain")
        85, 86 -> WeatherCondition("Snow Showers", "snow")
        95 -> WeatherCondition("Thunderstorm", "storm")
        96, 99 -> WeatherCondition("Hail Storm", "storm")
        else -> WeatherCondition("Unknown", "cloud")
    }
}
