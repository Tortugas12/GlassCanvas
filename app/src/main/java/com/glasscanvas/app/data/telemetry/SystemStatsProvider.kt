package com.glasscanvas.app.data.telemetry

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.glasscanvas.app.data.prefs.BatteryHistoryStore
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class NetworkKind {
    WIFI,
    CELLULAR,
    ETHERNET,
    OFFLINE
}

enum class ThermalLevel {
    NONE,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL
}

data class SystemStatsSnapshot(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val batteryCurrentMa: Float = 0f,
    val batteryWattageW: Float = 0f,
    val batteryVoltageV: Float = 0f,
    val batteryTempC: Float = 0f,
    val batteryHealthLabel: String = "Good",
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val storageUsedGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val networkKind: NetworkKind = NetworkKind.OFFLINE,
    val thermalLevel: ThermalLevel = ThermalLevel.NONE,
    val updatedAtEpochMs: Long = 0L
) {
    val ramUsedPercent: Int
        get() = if (ramTotalMb > 0L) ((ramUsedMb * 100L) / ramTotalMb).toInt().coerceIn(0, 100) else 0

    val storageUsedPercent: Int
        get() = if (storageTotalGb > 0f) {
            ((storageUsedGb / storageTotalGb) * 100f).roundToInt().coerceIn(0, 100)
        } else {
            0
        }
}

class SystemStatsProvider(
    context: Context,
    private val batteryHistoryStore: BatteryHistoryStore? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val appContext = context.applicationContext
    private val _statsFlow = MutableStateFlow(SystemStatsSnapshot())
    val statsFlow: StateFlow<SystemStatsSnapshot> = _statsFlow.asStateFlow()

    private var activeScope: CoroutineScope? = null
    private var pollJob: Job? = null
    private var receiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val scope = activeScope
            if (scope != null) {
                scope.launch(Dispatchers.IO) { refreshNow(intent) }
            } else {
                refreshNow(intent)
            }
        }
    }

    fun start(scope: CoroutineScope, pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS) {
        activeScope = scope
        if (pollJob?.isActive == true) return
        if (!receiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val sticky = runCatching {
                appContext.registerReceiver(batteryReceiver, filter)
            }.getOrNull()
            receiverRegistered = true
            scope.launch(Dispatchers.IO) {
                refreshNow(sticky)
            }
        }
        pollJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(pollIntervalMs)
                refreshNow(null)
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        activeScope = null
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(batteryReceiver) }
            receiverRegistered = false
        }
    }

    fun refreshNow(batteryIntent: Intent? = null): SystemStatsSnapshot {
        val stickyIntent = batteryIntent ?: runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val batteryManager = appContext.getSystemService(BatteryManager::class.java)
        val level = stickyIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = stickyIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.coerceIn(0, 100) ?: 0
        }

        val status = stickyIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val currentMicroAmps = batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE } ?: 0
        val currentMa = currentMicroAmps / 1000f
        val voltageMv = stickyIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)?.coerceAtLeast(0) ?: 0
        val voltageV = voltageMv / 1000f
        val wattageW = abs(currentMa * voltageMv) / 1_000_000f
        val tempTenthsC = stickyIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenthsC / 10f
        val healthInt = stickyIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthLabel = batteryHealthToLabel(healthInt)

        val (ramUsedMb, ramTotalMb) = readRamStats()
        val (storageUsedGb, storageTotalGb) = readStorageStats()
        val nowMs = clockMs()

        val snapshot = SystemStatsSnapshot(
            batteryPercent = percent,
            isCharging = isCharging,
            batteryCurrentMa = currentMa,
            batteryWattageW = wattageW,
            batteryVoltageV = voltageV,
            batteryTempC = tempC,
            batteryHealthLabel = healthLabel,
            ramUsedMb = ramUsedMb,
            ramTotalMb = ramTotalMb,
            storageUsedGb = storageUsedGb,
            storageTotalGb = storageTotalGb,
            networkKind = readNetworkKind(),
            thermalLevel = readThermalLevel(),
            updatedAtEpochMs = nowMs
        )
        _statsFlow.value = snapshot
        val historyStore = batteryHistoryStore
        val scope = activeScope
        if (historyStore != null && scope != null && percent in 0..100 && nowMs > 0L) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    historyStore.recordSample(
                        percent = percent,
                        isCharging = isCharging,
                        epochMs = nowMs
                    )
                }
            }
        }
        return snapshot
    }

    private fun readRamStats(): Pair<Long, Long> {
        val am = appContext.getSystemService(ActivityManager::class.java) ?: return 0L to 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val totalMb = info.totalMem / BYTES_PER_MB
        val availMb = info.availMem / BYTES_PER_MB
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        return usedMb to totalMb
    }

    private fun readStorageStats(): Pair<Float, Float> = runCatching {
        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalBytes = statFs.totalBytes.toDouble()
        val availBytes = statFs.availableBytes.toDouble()
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0.0)
        (usedBytes / BYTES_PER_GB).toFloat() to (totalBytes / BYTES_PER_GB).toFloat()
    }.getOrDefault(0f to 0f)

    private fun readNetworkKind(): NetworkKind = runCatching {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return NetworkKind.OFFLINE
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetworkKind.OFFLINE
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
            else -> NetworkKind.OFFLINE
        }
    }.getOrDefault(NetworkKind.OFFLINE)

    private fun readThermalLevel(): ThermalLevel = runCatching {
        val pm = appContext.getSystemService(PowerManager::class.java) ?: return ThermalLevel.NONE
        when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.NONE
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
            else -> ThermalLevel.CRITICAL
        }
    }.getOrDefault(ThermalLevel.NONE)

    private fun batteryHealthToLabel(health: Int): String = when (health) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
        BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
        BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
        else -> "Unknown"
    }

    companion object {
        private const val DEFAULT_POLL_INTERVAL_MS = 15_000L
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0
    }
}
