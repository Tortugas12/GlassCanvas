package com.glasscanvas.app

import android.app.Application
import android.util.Log
import com.glasscanvas.app.data.db.GlassCanvasDatabase
import com.glasscanvas.app.data.isStorageFailure
import com.glasscanvas.app.data.prefs.BatteryHistoryStore
import com.glasscanvas.app.data.prefs.DeviceDisplayPreferences
import com.glasscanvas.app.data.prefs.PinnedNotesStore
import com.glasscanvas.app.data.preset.PresetRepository
import com.glasscanvas.app.data.telemetry.CalendarRepository
import com.glasscanvas.app.data.telemetry.DeviceDisplayInspector
import com.glasscanvas.app.data.telemetry.DockIconCache
import com.glasscanvas.app.data.telemetry.DockUtilityExecutor
import com.glasscanvas.app.data.telemetry.FaviconFetcher
import com.glasscanvas.app.data.telemetry.FileWeatherCache
import com.glasscanvas.app.data.telemetry.GlobalSearchEngine
import com.glasscanvas.app.data.telemetry.InstalledMediaAppScanner
import com.glasscanvas.app.data.telemetry.LocationResolver
import com.glasscanvas.app.data.telemetry.MediaSessionController
import com.glasscanvas.app.data.telemetry.QsTileScanner
import com.glasscanvas.app.data.telemetry.QuickDockResolver
import com.glasscanvas.app.data.telemetry.ShizukuBridge
import com.glasscanvas.app.data.telemetry.SystemStatsProvider
import com.glasscanvas.app.data.telemetry.SystemToggleStateTracker
import com.glasscanvas.app.data.telemetry.TelemetryHub
import com.glasscanvas.app.data.telemetry.WeatherRepository
import com.glasscanvas.app.data.telemetry.networkAvailabilityFlow
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class GlassCanvasApp : Application() {
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + storageFailureHandler)

    val database: GlassCanvasDatabase by lazy {
        GlassCanvasDatabase.create(this)
    }

    val displayPreferences: DeviceDisplayPreferences by lazy {
        DeviceDisplayPreferences(this)
    }

    val pinnedNotesStore: PinnedNotesStore by lazy {
        PinnedNotesStore(this)
    }

    val batteryHistoryStore: BatteryHistoryStore by lazy {
        BatteryHistoryStore(this)
    }

    val shizukuBridge: ShizukuBridge by lazy {
        ShizukuBridge(this)
    }

    val qsTileScanner: QsTileScanner by lazy {
        QsTileScanner(this)
    }

    val presetRepository: PresetRepository by lazy {
        PresetRepository(
            presetDao = database.presetDao(),
            preferences = displayPreferences
        )
    }

    val displayInspector: DeviceDisplayInspector by lazy {
        DeviceDisplayInspector(this, displayPreferences)
    }

    val systemStatsProvider: SystemStatsProvider by lazy {
        SystemStatsProvider(this, batteryHistoryStore = batteryHistoryStore)
    }

    val weatherRepository: WeatherRepository by lazy {
        WeatherRepository(cache = FileWeatherCache(this))
    }

    val calendarRepository: CalendarRepository by lazy {
        CalendarRepository(this)
    }

    val locationResolver: LocationResolver by lazy {
        LocationResolver(this)
    }

    val installedMediaAppScanner: InstalledMediaAppScanner by lazy {
        InstalledMediaAppScanner(this)
    }

    val mediaSessionController: MediaSessionController by lazy {
        MediaSessionController(this, applicationScope)
    }

    val quickDockResolver: QuickDockResolver by lazy {
        QuickDockResolver(this)
    }

    val globalSearchEngine: GlobalSearchEngine by lazy {
        GlobalSearchEngine(this, quickDockResolver)
    }

    val faviconFetcher: FaviconFetcher by lazy {
        FaviconFetcher(this)
    }

    val dockUtilityExecutor: DockUtilityExecutor by lazy {
        DockUtilityExecutor(this, shizukuBridge = shizukuBridge)
    }

    val systemToggleStateTracker: SystemToggleStateTracker by lazy {
        SystemToggleStateTracker(
            context = this,
            isTorchEnabledProvider = { dockUtilityExecutor.isTorchEnabled() }
        ).also { tracker ->
            dockUtilityExecutor.onTorchStateChanged = { enabled ->
                tracker.onTorchStateChanged(enabled)
            }
        }
    }

    val dockIconCache: DockIconCache by lazy {
        DockIconCache(
            appScope = applicationScope,
            quickDockResolver = quickDockResolver,
            faviconFetcher = faviconFetcher,
            qsTileScanner = qsTileScanner
        )
    }

    val telemetryHub: TelemetryHub by lazy {
        TelemetryHub(
            appScope = applicationScope,
            displayInspector = displayInspector,
            systemStatsProvider = systemStatsProvider,
            weatherRepository = weatherRepository,
            mediaSessionController = mediaSessionController,
            presetRepository = presetRepository,
            systemToggleStateTracker = systemToggleStateTracker,
            networkAvailability = networkAvailabilityFlow()
        )
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        applicationScope.launch {
            while (presetRepository.ensureSeeded().isEmpty()) delay(SEED_RETRY_MS)
        }
    }

    companion object {
        private const val SEED_RETRY_MS = 10_000L

        /** Last resort for background work: a crash here would make Android remove the wallpaper. */
        val storageFailureHandler = CoroutineExceptionHandler { _, throwable ->
            if (!throwable.isStorageFailure()) throw throwable
            Log.w("GlassCanvasApp", "Storage failed in the background", throwable)
        }

        @Volatile
        private var instance: GlassCanvasApp? = null

        fun requireInstance(): GlassCanvasApp =
            checkNotNull(instance) { "GlassCanvasApp has not been initialized yet." }
    }
}
