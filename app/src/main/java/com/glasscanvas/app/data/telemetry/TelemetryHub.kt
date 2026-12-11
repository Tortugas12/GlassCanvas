package com.glasscanvas.app.data.telemetry

import com.glasscanvas.app.domain.model.DeviceDisplayProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class TelemetrySnapshot(
    val systemStats: SystemStatsSnapshot = SystemStatsSnapshot(),
    val weather: WeatherState = WeatherState(),
    val notifications: List<NotificationGroup> = emptyList(),
    val isNotificationListenerConnected: Boolean = false,
    val media: MediaPlaybackSnapshot = MediaPlaybackSnapshot(),
    val displayProfile: DeviceDisplayProfile = DeviceDisplayProfile()
)

class TelemetryHub(
    private val appScope: CoroutineScope,
    val displayInspector: DeviceDisplayInspector,
    val systemStatsProvider: SystemStatsProvider,
    val weatherRepository: WeatherRepository,
    val mediaSessionController: MediaSessionController
) {
    private val _snapshotFlow = MutableStateFlow(
        TelemetrySnapshot(displayProfile = displayInspector.profileFlow.value)
    )
    val snapshotFlow: StateFlow<TelemetrySnapshot> = _snapshotFlow.asStateFlow()

    private var activeClients = 0
    private var collectJob: Job? = null

    @Synchronized
    fun start() {
        activeClients += 1
        if (activeClients > 1) return

        displayInspector.inspectCurrentDisplay()
        systemStatsProvider.start(appScope)
        mediaSessionController.start()

        collectJob = appScope.launch {
            combine(
                systemStatsProvider.statsFlow,
                weatherRepository.weatherFlow,
                NotificationStore.groupsFlow,
                NotificationStore.isConnectedFlow,
                mediaSessionController.mediaFlow,
                displayInspector.profileFlow
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                TelemetrySnapshot(
                    systemStats = values[0] as SystemStatsSnapshot,
                    weather = values[1] as WeatherState,
                    notifications = values[2] as List<NotificationGroup>,
                    isNotificationListenerConnected = values[3] as Boolean,
                    media = values[4] as MediaPlaybackSnapshot,
                    displayProfile = values[5] as DeviceDisplayProfile
                )
            }.collect { snapshot ->
                _snapshotFlow.value = snapshot
            }
        }
    }

    @Synchronized
    fun stop() {
        if (activeClients <= 0) return
        activeClients -= 1
        if (activeClients > 0) return

        collectJob?.cancel()
        collectJob = null
        systemStatsProvider.stop()
        mediaSessionController.stop()
    }
}
