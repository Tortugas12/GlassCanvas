package com.glasscanvas.app.ui.editor

import android.Manifest
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.glasscanvas.app.engine.GlassHomeGuardAccessibilityService
import com.glasscanvas.app.engine.GlassWallpaperService
import com.glasscanvas.app.engine.HomeScreenGuardTracker

enum class HomeGuardStatus {
    ACTIVE,
    NEEDS_REENABLE,
    OFF
}

object ApplyWallpaperHelper {

    fun launchLiveWallpaperPicker(context: Context): Boolean {
        val component = ComponentName(context, GlassWallpaperService::class.java)
        val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        }
        return try {
            context.startActivity(directIntent)
            true
        } catch (_: ActivityNotFoundException) {
            runCatching {
                context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                true
            }.getOrDefault(false)
        }
    }

    fun openNotificationListenerSettings(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        true
    }.getOrDefault(false)

    fun openAccessibilitySettings(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        true
    }.getOrDefault(false)

    fun getHomeGuardStatus(context: Context): HomeGuardStatus {
        if (HomeScreenGuardTracker.isServiceConnected()) return HomeGuardStatus.ACTIVE
        val enabled = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull().orEmpty()
        if (enabled.isBlank()) return HomeGuardStatus.OFF
        val expected = ComponentName(context, GlassHomeGuardAccessibilityService::class.java)
        val fullFlat = expected.flattenToString()
        val shortFlat = expected.flattenToShortString()
        val className = GlassHomeGuardAccessibilityService::class.java.name
        val listedAsEnabled = enabled.split(':').any { rawEntry ->
            val entry = rawEntry.trim()
            entry.equals(fullFlat, ignoreCase = true) ||
                entry.equals(shortFlat, ignoreCase = true) ||
                entry.endsWith("/$className", ignoreCase = true) ||
                ComponentName.unflattenFromString(entry) == expected
        }
        return if (listedAsEnabled) HomeGuardStatus.NEEDS_REENABLE else HomeGuardStatus.OFF
    }

    fun isHomeGuardAccessibilityEnabled(context: Context): Boolean =
        getHomeGuardStatus(context) == HomeGuardStatus.ACTIVE

    fun hasCoarseLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
}
