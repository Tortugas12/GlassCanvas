package com.glasscanvas.app.data.telemetry

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import com.glasscanvas.app.domain.model.UtilityAction
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.GlassWallpaperService
import com.glasscanvas.app.ui.editor.EditorActivity
import java.util.concurrent.Executors

class DockUtilityExecutor(
    context: Context,
    private val shizukuBridge: ShizukuBridge? = null
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val shellExecutor = Executors.newSingleThreadExecutor()
    private val cameraManager: CameraManager? by lazy {
        appContext.getSystemService(CameraManager::class.java)
    }

    @Volatile
    private var torchEnabled: Boolean = false

    @Volatile
    var onTorchStateChanged: ((Boolean) -> Unit)? = null

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchEnabled = enabled
            onTorchStateChanged?.invoke(enabled)
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            torchEnabled = false
            onTorchStateChanged?.invoke(false)
        }
    }

    init {
        runCatching {
            cameraManager?.registerTorchCallback(torchCallback, mainHandler)
        }
    }

    fun isTorchEnabled(): Boolean = torchEnabled

    fun execute(
        action: UtilityAction,
        originX: Float = 0.5f,
        originY: Float = 0.5f
    ): Boolean = when (action) {
        UtilityAction.FLASHLIGHT -> toggleFlashlight()
        UtilityAction.WIFI_PANEL -> toggleWifiOrOpenPanel()
        UtilityAction.BLUETOOTH_SETTINGS -> toggleBluetoothOrOpenSettings()
        UtilityAction.VOLUME_PANEL -> {
            val launched = BalLaunchHelper.startActivitySafely(
                appContext,
                Intent(Settings.Panel.ACTION_VOLUME)
            )
            if (launched) {
                true
            } else {
                val adjusted = runCatching {
                    val audio = appContext.getSystemService(AudioManager::class.java)
                    audio?.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_SAME,
                        AudioManager.FLAG_SHOW_UI
                    )
                    audio != null
                }.getOrDefault(false)
                if (!adjusted) showToast("Volume panel unavailable")
                adjusted
            }
        }
        UtilityAction.SYSTEM_SETTINGS -> launchActivity(
            intent = Intent(Settings.ACTION_SETTINGS),
            failureMessage = "Settings unavailable"
        )
        UtilityAction.CAMERA -> launchActivity(
            intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            failureMessage = "Camera unavailable"
        )
        UtilityAction.GLASS_EDITOR -> launchActivity(
            intent = Intent(appContext, EditorActivity::class.java),
            failureMessage = "Editor unavailable"
        )
        UtilityAction.OPEN_MEDIA_HUB -> launchSheet(GlassWallpaperService.SHEET_MEDIA_HUB, originX, originY)
        UtilityAction.OPEN_WEATHER -> launchSheet(GlassWallpaperService.SHEET_WEATHER, originX, originY)
        UtilityAction.OPEN_NOTIFICATIONS -> launchSheet(GlassWallpaperService.SHEET_NOTIFICATIONS, originX, originY)
        UtilityAction.OPEN_SYSTEM_STATS -> launchSheet(GlassWallpaperService.SHEET_SYSTEM_STATS, originX, originY)
        UtilityAction.OPEN_CALENDAR -> launchSheet(GlassWallpaperService.SHEET_CLOCK_DETAIL, originX, originY)
        UtilityAction.OPEN_NOTES -> launchSheet(GlassWallpaperService.SHEET_NOTES, originX, originY)
        UtilityAction.DND_TOGGLE -> toggleDndOrOpenSettings()
        UtilityAction.LOCATION_SETTINGS -> launchActivity(
            intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            failureMessage = "Location settings unavailable"
        )
        UtilityAction.AUTO_ROTATE -> toggleAutoRotateOrOpenSettings()
        UtilityAction.POWER_SAVER -> togglePowerSaverOrOpenSettings()
        UtilityAction.AIRPLANE_MODE -> launchActivity(
            intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS),
            failureMessage = "Airplane mode settings unavailable"
        )
        UtilityAction.VPN_SETTINGS -> launchActivity(
            intent = Intent(Settings.ACTION_VPN_SETTINGS),
            failureMessage = "VPN settings unavailable"
        )
        UtilityAction.OPEN_BATTERY -> launchSheet(GlassWallpaperService.SHEET_BATTERY, originX, originY)
        UtilityAction.OPEN_GLOBAL_SEARCH -> launchSheet(GlassWallpaperService.SHEET_GLOBAL_SEARCH, originX, originY)
        UtilityAction.OPEN_ALARMS -> launchSheet(GlassWallpaperService.SHEET_ALARMS, originX, originY)
    }

    private fun toggleWifiOrOpenPanel(): Boolean {
        val bridge = shizukuBridge
        if (bridge != null && bridge.status() == ShizukuStatus.READY) {
            val currentlyEnabled = runCatching {
                appContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true
            }.getOrDefault(false)
            shellExecutor.execute {
                val ok = bridge.setWifiEnabled(!currentlyEnabled)
                if (!ok) {
                    mainHandler.post {
                        launchWithFallback(
                            primary = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                            fallback = Intent(Settings.ACTION_WIFI_SETTINGS),
                            failureMessage = "Wi-Fi settings unavailable"
                        )
                    }
                }
            }
            return true
        }
        return launchWithFallback(
            primary = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
            fallback = Intent(Settings.ACTION_WIFI_SETTINGS),
            failureMessage = "Wi-Fi settings unavailable"
        )
    }

    private fun toggleBluetoothOrOpenSettings(): Boolean {
        val bridge = shizukuBridge
        if (bridge != null && bridge.status() == ShizukuStatus.READY) {
            val currentlyEnabled = runCatching {
                appContext.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
            }.getOrDefault(false)
            shellExecutor.execute {
                val ok = bridge.setBluetoothEnabled(!currentlyEnabled)
                if (!ok) {
                    mainHandler.post {
                        launchActivity(
                            intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
                            failureMessage = "Bluetooth settings unavailable"
                        )
                    }
                }
            }
            return true
        }
        return launchActivity(
            intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            failureMessage = "Bluetooth settings unavailable"
        )
    }

    private fun toggleDndOrOpenSettings(): Boolean {
        val nm = appContext.getSystemService(NotificationManager::class.java)
        if (nm != null && nm.isNotificationPolicyAccessGranted) {
            val currentlyOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            val nextFilter = if (currentlyOn) {
                NotificationManager.INTERRUPTION_FILTER_ALL
            } else {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            }
            val toggled = runCatching {
                nm.setInterruptionFilter(nextFilter)
                true
            }.getOrDefault(false)
            if (toggled) return true
        }
        return launchWithFallback(
            primary = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
            fallback = Intent(Settings.ACTION_SOUND_SETTINGS),
            failureMessage = "Do Not Disturb settings unavailable"
        )
    }

    private fun toggleAutoRotateOrOpenSettings(): Boolean {
        val currentlyOn = runCatching {
            Settings.System.getInt(appContext.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }.getOrDefault(false)
        val nextEnabled = !currentlyOn

        if (Settings.System.canWrite(appContext)) {
            val written = runCatching {
                Settings.System.putInt(
                    appContext.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION,
                    if (nextEnabled) 1 else 0
                )
            }.getOrDefault(false)
            if (written) return true
        }

        val bridge = shizukuBridge
        if (bridge != null && bridge.status() == ShizukuStatus.READY) {
            shellExecutor.execute {
                val ok = bridge.setAutoRotateEnabled(nextEnabled)
                if (!ok) {
                    mainHandler.post {
                        launchActivity(
                            intent = Intent(Settings.ACTION_DISPLAY_SETTINGS),
                            failureMessage = "Display settings unavailable"
                        )
                    }
                }
            }
            return true
        }
        return launchWithFallback(
            primary = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${appContext.packageName}".toUri()),
            fallback = Intent(Settings.ACTION_DISPLAY_SETTINGS),
            failureMessage = "Display settings unavailable"
        )
    }

    private fun togglePowerSaverOrOpenSettings(): Boolean {
        val bridge = shizukuBridge
        if (bridge != null && bridge.status() == ShizukuStatus.READY) {
            val currentlyOn = runCatching {
                appContext.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
            }.getOrDefault(false)
            shellExecutor.execute {
                val ok = bridge.setPowerSaverEnabled(!currentlyOn)
                if (!ok) {
                    mainHandler.post {
                        launchActivity(
                            intent = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
                            failureMessage = "Battery Saver settings unavailable"
                        )
                    }
                }
            }
            return true
        }
        return launchActivity(
            intent = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
            failureMessage = "Battery Saver settings unavailable"
        )
    }

    private fun launchSheet(className: String, originX: Float, originY: Float): Boolean {
        val intent = Intent().apply {
            setClassName(appContext.packageName, className)
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            putExtra(GlassWallpaperService.EXTRA_ORIGIN_X, originX)
            putExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, originY)
        }
        return BalLaunchHelper.startActivitySafely(appContext, intent)
    }

    private fun toggleFlashlight(): Boolean {
        val manager = cameraManager
        if (manager == null) {
            showToast("Flashlight unavailable")
            return false
        }
        val cameraId = findFlashCameraId(manager)
        if (cameraId == null) {
            showToast("Flashlight unavailable on this device")
            return false
        }
        val nextState = !torchEnabled
        val ok = runCatching {
            manager.setTorchMode(cameraId, nextState)
            torchEnabled = nextState
            onTorchStateChanged?.invoke(nextState)
            true
        }.getOrDefault(false)
        if (!ok) {
            showToast("Unable to toggle flashlight")
        }
        return ok
    }

    private fun findFlashCameraId(manager: CameraManager): String? = runCatching {
        val ids = manager.cameraIdList
        val backWithFlash = ids.firstOrNull { id ->
            val chars = manager.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
        }
        backWithFlash ?: ids.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    private fun launchWithFallback(
        primary: Intent,
        fallback: Intent,
        failureMessage: String
    ): Boolean {
        if (BalLaunchHelper.startActivitySafely(appContext, primary)) return true
        return launchActivity(fallback, failureMessage)
    }

    private fun launchActivity(intent: Intent, failureMessage: String): Boolean {
        val ok = BalLaunchHelper.startActivitySafely(appContext, intent)
        if (!ok) showToast(failureMessage)
        return ok
    }

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        }
    }
}
