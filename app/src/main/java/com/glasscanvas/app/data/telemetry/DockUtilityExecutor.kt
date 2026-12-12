package com.glasscanvas.app.data.telemetry

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import com.glasscanvas.app.domain.model.UtilityAction
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.GlassWallpaperService
import com.glasscanvas.app.ui.editor.EditorActivity

class DockUtilityExecutor(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraManager: CameraManager? by lazy {
        appContext.getSystemService(CameraManager::class.java)
    }

    @Volatile
    private var torchEnabled: Boolean = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchEnabled = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            torchEnabled = false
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
        UtilityAction.WIFI_PANEL -> launchWithFallback(
            primary = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
            fallback = Intent(Settings.ACTION_WIFI_SETTINGS),
            failureMessage = "Wi-Fi settings unavailable"
        )
        UtilityAction.BLUETOOTH_SETTINGS -> launchActivity(
            intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            failureMessage = "Bluetooth settings unavailable"
        )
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
