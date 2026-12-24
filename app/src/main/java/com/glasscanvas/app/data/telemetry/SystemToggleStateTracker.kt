package com.glasscanvas.app.data.telemetry

import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.UtilityAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SystemToggleStateSnapshot(
    val wifiEnabled: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val flashlightEnabled: Boolean = false,
    val vpnActive: Boolean = false,
    val dndEnabled: Boolean = false,
    val locationEnabled: Boolean = false,
    val autoRotateEnabled: Boolean = false,
    val powerSaverEnabled: Boolean = false,
    val airplaneModeEnabled: Boolean = false,
    val soundMuted: Boolean = false
) {
    fun isUtilityActive(action: UtilityAction): Boolean = when (action) {
        UtilityAction.FLASHLIGHT -> flashlightEnabled
        UtilityAction.WIFI_PANEL -> wifiEnabled
        UtilityAction.BLUETOOTH_SETTINGS -> bluetoothEnabled
        UtilityAction.VOLUME_PANEL -> soundMuted
        UtilityAction.DND_TOGGLE -> dndEnabled
        UtilityAction.LOCATION_SETTINGS -> locationEnabled
        UtilityAction.AUTO_ROTATE -> autoRotateEnabled
        UtilityAction.POWER_SAVER -> powerSaverEnabled
        UtilityAction.AIRPLANE_MODE -> airplaneModeEnabled
        UtilityAction.VPN_SETTINGS -> vpnActive
        else -> false
    }

    fun isQsTileActive(item: DockItem): Boolean =
        vpnActive && isVpnLikeTile(item.packageName ?: item.qsComponentName, item.label)

    companion object {
        private val VPN_KEYWORDS = listOf(
            "vpn",
            "tailscale",
            "windscribe",
            "wireguard",
            "mullvad",
            "proton",
            "teleport",
            "cloudflare",
            "warp",
            "nord",
            "surfshark"
        )

        fun isVpnLikeTile(packageOrComponent: String?, label: String?): Boolean {
            val haystack = "${packageOrComponent.orEmpty()} ${label.orEmpty()}".lowercase()
            return VPN_KEYWORDS.any { keyword -> haystack.contains(keyword) }
        }
    }
}

class SystemToggleStateTracker(
    context: Context,
    private val isTorchEnabledProvider: () -> Boolean
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val refreshExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val _stateFlow = MutableStateFlow(SystemToggleStateSnapshot())
    val stateFlow: StateFlow<SystemToggleStateSnapshot> = _stateFlow.asStateFlow()

    @Volatile
    private var started = false

    @Volatile
    private var callbackVpnActive: Boolean? = null

    @Volatile
    private var callbackWifiActive: Boolean? = null

    private fun scheduleRefresh() {
        refreshExecutor.execute {
            runCatching { refreshNow() }
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scheduleRefresh()
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            callbackVpnActive = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            callbackWifiActive = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            scheduleRefresh()
        }

        override fun onLost(network: Network) {
            callbackVpnActive = null
            callbackWifiActive = null
            scheduleRefresh()
        }
    }

    private val rotationObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            scheduleRefresh()
        }
    }

    @Synchronized
    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                systemReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        runCatching {
            val cm = appContext.getSystemService(ConnectivityManager::class.java)
            cm?.registerDefaultNetworkCallback(networkCallback)
        }
        runCatching {
            appContext.contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
                false,
                rotationObserver
            )
        }
        scheduleRefresh()
    }

    @Synchronized
    fun stop() {
        if (!started) return
        started = false
        runCatching { appContext.unregisterReceiver(systemReceiver) }
        runCatching {
            val cm = appContext.getSystemService(ConnectivityManager::class.java)
            cm?.unregisterNetworkCallback(networkCallback)
        }
        runCatching {
            appContext.contentResolver.unregisterContentObserver(rotationObserver)
        }
        callbackVpnActive = null
        callbackWifiActive = null
    }

    fun onTorchStateChanged(enabled: Boolean) {
        val current = _stateFlow.value
        if (current.flashlightEnabled != enabled) {
            _stateFlow.value = current.copy(flashlightEnabled = enabled)
        }
    }

    fun refreshNow(): SystemToggleStateSnapshot {
        val cm = appContext.getSystemService(ConnectivityManager::class.java)
        val activeCaps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()

        val wifiEnabled = runCatching {
            val wifiManager = appContext.getSystemService(WifiManager::class.java)
            wifiManager?.isWifiEnabled == true
        }.getOrDefault(false) ||
            (callbackWifiActive == true) ||
            (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true)

        val vpnActive = (callbackVpnActive == true) ||
            (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true)

        val bluetoothEnabled = runCatching {
            appContext.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
        }.getOrDefault(false)

        val dndEnabled = runCatching {
            val nm = appContext.getSystemService(NotificationManager::class.java)
            val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }.getOrDefault(false)

        val locationEnabled = runCatching {
            appContext.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
        }.getOrDefault(false)

        val autoRotateEnabled = runCatching {
            Settings.System.getInt(
                appContext.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                0
            ) == 1
        }.getOrDefault(false)

        val powerSaverEnabled = runCatching {
            appContext.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        }.getOrDefault(false)

        val airplaneModeEnabled = runCatching {
            Settings.Global.getInt(
                appContext.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) == 1
        }.getOrDefault(false)

        val soundMuted = runCatching {
            val am = appContext.getSystemService(AudioManager::class.java)
            val mode = am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            mode != AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)

        val snapshot = SystemToggleStateSnapshot(
            wifiEnabled = wifiEnabled,
            bluetoothEnabled = bluetoothEnabled,
            flashlightEnabled = isTorchEnabledProvider(),
            vpnActive = vpnActive,
            dndEnabled = dndEnabled,
            locationEnabled = locationEnabled,
            autoRotateEnabled = autoRotateEnabled,
            powerSaverEnabled = powerSaverEnabled,
            airplaneModeEnabled = airplaneModeEnabled,
            soundMuted = soundMuted
        )
        _stateFlow.value = snapshot
        return snapshot
    }
}
