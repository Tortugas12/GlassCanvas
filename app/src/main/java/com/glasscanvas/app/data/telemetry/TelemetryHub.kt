package com.glasscanvas.app.data.telemetry

import com.glasscanvas.app.data.preset.PresetRepository
import com.glasscanvas.app.domain.model.DeviceDisplayProfile
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class TelemetrySnapshot(
    val systemStats: SystemStatsSnapshot = SystemStatsSnapshot(),
    val weather: WeatherState = WeatherState(),
    val notifications: List<NotificationGroup> = emptyList(),
    val isNotificationListenerConnected: Boolean = false,
    val media: MediaPlaybackSnapshot = MediaPlaybackSnapshot(),
    val displayProfile: DeviceDisplayProfile = DeviceDisplayProfile(),
    val toggleState: SystemToggleStateSnapshot = SystemToggleStateSnapshot()
)

data class WeatherTargetKey(
    val lat: Double?,
    val lon: Double?,
    val city: String,
    val useFahrenheit: Boolean
)

class TelemetryHub(
    private val appScope: CoroutineScope,
    val displayInspector: DeviceDisplayInspector,
    val systemStatsProvider: SystemStatsProvider,
    val weatherRepository: WeatherRepository,
    val mediaSessionController: MediaSessionController,
    private val presetRepository: PresetRepository,
    val systemToggleStateTracker: SystemToggleStateTracker? = null
) {
    private val _snapshotFlow = MutableStateFlow(
        TelemetrySnapshot(
            displayProfile = displayInspector.profileFlow.value,
            toggleState = systemToggleStateTracker?.stateFlow?.value ?: SystemToggleStateSnapshot()
        )
    )
    val snapshotFlow: StateFlow<TelemetrySnapshot> = _snapshotFlow.asStateFlow()

    private var activeClients = 0
    private var startupJob: Job? = null
    @Volatile
    private var mediaJob: Job? = null
    private var collectJob: Job? = null
    private var weatherSyncJob: Job? = null

    @Synchronized
    fun start() {
        activeClients += 1
        if (activeClients > 1) return

        startupJob?.cancel()
        startupJob = appScope.launch(Dispatchers.IO) {
            runCatching { displayInspector.inspectCurrentDisplay() }
            runCatching { systemStatsProvider.start(appScope) }
            runCatching { systemToggleStateTracker?.start() }
        }

        // Media state is confined to the main thread, where its callbacks are delivered.
        mediaJob?.cancel()
        mediaJob = appScope.launch(Dispatchers.Main) {
            NotificationStore.isConnectedFlow.collect { mediaSessionController.restart() }
        }

        val toggleFlow: StateFlow<SystemToggleStateSnapshot> =
            systemToggleStateTracker?.stateFlow ?: MutableStateFlow(SystemToggleStateSnapshot())

        collectJob = appScope.launch {
            combine(
                systemStatsProvider.statsFlow,
                weatherRepository.weatherFlow,
                NotificationStore.groupsFlow,
                NotificationStore.isConnectedFlow,
                mediaSessionController.mediaFlow,
                displayInspector.profileFlow,
                toggleFlow
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                TelemetrySnapshot(
                    systemStats = values[0] as SystemStatsSnapshot,
                    weather = values[1] as WeatherState,
                    notifications = values[2] as List<NotificationGroup>,
                    isNotificationListenerConnected = values[3] as Boolean,
                    media = values[4] as MediaPlaybackSnapshot,
                    displayProfile = values[5] as DeviceDisplayProfile,
                    toggleState = values[6] as SystemToggleStateSnapshot
                )
            }.collect { snapshot ->
                _snapshotFlow.value = snapshot
            }
        }

        weatherSyncJob = appScope.launch {
            combine(
                presetRepository.activePresetFlow,
                displayInspector.profileFlow
            ) { preset, displayProfile ->
                resolveWeatherTarget(preset, displayProfile.activeProfile)
            }
                .distinctUntilChanged()
                .collect { target ->
                    if (target == null) return@collect
                    val lat = target.lat
                    val lon = target.lon
                    if (lat != null && lon != null) {
                        weatherRepository.fetchForecast(
                            latitude = lat,
                            longitude = lon,
                            locationName = target.city,
                            useFahrenheit = target.useFahrenheit
                        )
                    } else if (target.city.isNotBlank()) {
                        val firstCity = weatherRepository.searchCities(target.city).firstOrNull()
                        if (firstCity != null) {
                            weatherRepository.fetchForecast(
                                latitude = firstCity.latitude,
                                longitude = firstCity.longitude,
                                locationName = firstCity.name,
                                useFahrenheit = target.useFahrenheit
                            )
                        }
                    }
                }
        }
    }

    @Synchronized
    fun stop() {
        if (activeClients <= 0) return
        activeClients -= 1
        if (activeClients > 0) return

        startupJob?.cancel()
        startupJob = null
        mediaJob?.cancel()
        mediaJob = null
        collectJob?.cancel()
        collectJob = null
        weatherSyncJob?.cancel()
        weatherSyncJob = null
        appScope.launch(Dispatchers.IO) {
            runCatching { systemStatsProvider.stop() }
            runCatching { systemToggleStateTracker?.stop() }
        }
        appScope.launch(Dispatchers.Main) {
            if (mediaJob == null) mediaSessionController.stop()
        }
    }

    companion object {
        fun resolveWeatherTarget(
            preset: PresetConfig?,
            activeProfile: ScreenProfile
        ): WeatherTargetKey? {
            if (preset == null) return null
            val ordered = when (activeProfile) {
                ScreenProfile.EXPANDED -> preset.expandedModules + preset.compactModules
                ScreenProfile.COMPACT -> preset.compactModules + preset.expandedModules
            }
            val visibleWeather = ordered.filter { it.visible && it.type == ModuleType.WEATHER }
            val weatherModule = visibleWeather.firstOrNull {
                it.config.weatherLat != null || it.config.weatherCity.isNotBlank()
            } ?: visibleWeather.firstOrNull() ?: return null
            return WeatherTargetKey(
                lat = weatherModule.config.weatherLat,
                lon = weatherModule.config.weatherLon,
                city = weatherModule.config.weatherCity.trim(),
                useFahrenheit = weatherModule.config.useFahrenheit
            )
        }
    }
}
