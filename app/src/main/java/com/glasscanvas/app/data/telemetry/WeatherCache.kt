package com.glasscanvas.app.data.telemetry

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The last good forecast and the request it answers. */
@Serializable
data class CachedForecast(val requestKey: String, val snapshot: WeatherSnapshot)

interface WeatherCache {
    suspend fun load(): CachedForecast?
    suspend fun save(forecast: CachedForecast)
}

/** Keeps the forecast in one file. Losing it is harmless, so failures are ignored. */
class FileWeatherCache(
    private val file: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : WeatherCache {
    /** Kept out of backups: it holds the user's place and is out of date on another phone anyway. */
    constructor(context: Context) : this(File(context.noBackupFilesDir, "weather_forecast.json"))

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(): CachedForecast? = withContext(ioDispatcher) {
        runCatching { json.decodeFromString<CachedForecast>(file.readText()) }.getOrNull()
    }

    override suspend fun save(forecast: CachedForecast) {
        withContext(ioDispatcher) {
            runCatching {
                val partial = File(file.path + ".tmp")
                partial.writeText(json.encodeToString(forecast))
                partial.renameTo(file)
            }
        }
    }
}
