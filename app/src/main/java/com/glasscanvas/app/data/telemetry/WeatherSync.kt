package com.glasscanvas.app.data.telemetry

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Keeps the forecast current while something shows it, and picks up again after an outage. */
class WeatherSync(
    private val repository: WeatherRepository,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    /** Runs until cancelled. A new place or a returning connection triggers a fetch at once. */
    suspend fun run(targets: Flow<WeatherTargetKey?>, isOnline: Flow<Boolean>) {
        repository.restoreSavedForecast()
        combine(targets.distinctUntilChanged(), isOnline.distinctUntilChanged(), ::Pair)
            .collectLatest { (target, _) ->
                if (target != null) keepFresh(target)
            }
    }

    private suspend fun keepFresh(target: WeatherTargetKey) {
        var failures = 0
        while (true) {
            val state = fetch(target) ?: return
            val failed = state.lastError != null
            failures = if (failed) failures + 1 else 0
            delay(nextDelayMs(failures, state.backoffUntilEpochMs - clockMs()))
        }
    }

    /** Returns `null` when the card has no place set, so there is nothing to keep fresh. */
    private suspend fun fetch(target: WeatherTargetKey): WeatherState? {
        if (target.lat != null && target.lon != null) {
            return repository.fetchForecast(
                latitude = target.lat,
                longitude = target.lon,
                locationName = target.city,
                useFahrenheit = target.useFahrenheit
            )
        }
        if (target.city.isBlank()) return null
        val matches = repository.searchCities(target.city) ?: return WeatherState(lastError = "No connection")
        val city = matches.firstOrNull() ?: return WeatherState(lastError = "City not found")
        return repository.fetchForecast(
            latitude = city.latitude,
            longitude = city.longitude,
            locationName = city.name,
            useFahrenheit = target.useFahrenheit
        )
    }

    companion object {
        private const val FIRST_RETRY_MS = 60_000L
        private const val MAX_RETRY_MS = 15L * 60_000L

        internal fun nextDelayMs(consecutiveFailures: Int, backoffLeftMs: Long): Long {
            if (consecutiveFailures == 0) return WeatherRepository.CACHE_TTL_MS
            val retry = (FIRST_RETRY_MS shl (consecutiveFailures - 1).coerceAtMost(4)).coerceAtMost(MAX_RETRY_MS)
            return maxOf(retry, backoffLeftMs)
        }
    }
}
