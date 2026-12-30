package com.glasscanvas.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.glasscanvas.app.data.retryOnStorageFailure
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.batteryHistoryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "glasscanvas_battery_history"
)

@Serializable
data class BatterySample(
    val epochMs: Long,
    val percent: Int,
    val isCharging: Boolean
)

object BatteryHistoryReducer {
    const val MAX_SAMPLES = 144
    const val WINDOW_MS = 24L * 60L * 60L * 1000L
    const val MIN_INTERVAL_MS = 10L * 60L * 1000L
    const val MIN_PERCENT_DELTA = 2

    fun append(existing: List<BatterySample>, sample: BatterySample): List<BatterySample> {
        if (sample.epochMs <= 0L) return existing
        val clampedSample = sample.copy(percent = sample.percent.coerceIn(0, 100))
        val cutoff = clampedSample.epochMs - WINDOW_MS
        val pruned = existing
            .filter { it.epochMs >= cutoff && it.epochMs <= clampedSample.epochMs }
            .sortedBy { it.epochMs }

        val last = pruned.lastOrNull()
        if (last != null) {
            val elapsed = clampedSample.epochMs - last.epochMs
            val percentDelta = abs(clampedSample.percent - last.percent)
            if (elapsed < MIN_INTERVAL_MS && percentDelta < MIN_PERCENT_DELTA && clampedSample.isCharging == last.isCharging) {
                return pruned.takeLast(MAX_SAMPLES)
            }
        }

        return (pruned + clampedSample).takeLast(MAX_SAMPLES)
    }
}

class BatteryHistoryStore(
    private val dataStore: DataStore<Preferences>,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(context.applicationContext.batteryHistoryDataStore)

    private val json = Json { ignoreUnknownKeys = true }

    val samplesFlow: Flow<List<BatterySample>> = dataStore.data.map { prefs ->
        prefs[KEY_SAMPLES_JSON]?.let(::decodeSamples).orEmpty()
    }.retryOnStorageFailure()

    suspend fun recordSample(
        percent: Int,
        isCharging: Boolean,
        epochMs: Long = clockMs()
    ) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_SAMPLES_JSON]?.let(::decodeSamples).orEmpty()
            val updated = BatteryHistoryReducer.append(
                existing = current,
                sample = BatterySample(
                    epochMs = epochMs,
                    percent = percent,
                    isCharging = isCharging
                )
            )
            if (updated != current) {
                prefs[KEY_SAMPLES_JSON] = json.encodeToString(updated)
            }
        }
    }

    private fun decodeSamples(raw: String): List<BatterySample> = runCatching {
        json.decodeFromString<List<BatterySample>>(raw)
    }.getOrDefault(emptyList())

    companion object {
        private val KEY_SAMPLES_JSON = stringPreferencesKey("battery_history_samples_json")
    }
}
