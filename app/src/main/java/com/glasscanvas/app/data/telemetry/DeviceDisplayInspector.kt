package com.glasscanvas.app.data.telemetry

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.glasscanvas.app.data.prefs.DisplayPreferencesStore
import com.glasscanvas.app.domain.layout.ProfileClassifier
import com.glasscanvas.app.domain.model.DeviceDisplayProfile
import com.glasscanvas.app.domain.model.DisplayMetricsSnapshot
import com.glasscanvas.app.domain.model.ScreenProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

class DeviceDisplayInspector(
    private val context: Context,
    private val preferences: DisplayPreferencesStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val appContext = context.applicationContext
    private val _profileFlow = MutableStateFlow(readInitialProfile())
    val profileFlow: StateFlow<DeviceDisplayProfile> = _profileFlow.asStateFlow()

    @Volatile
    private var observedFoldingFeature: Boolean = false

    fun inspectCurrentDisplay(): DeviceDisplayProfile {
        val current = readInitialProfile()
        val prev = _profileFlow.value
        val merged = current.copy(
            isFoldable = current.isFoldable || prev.isFoldable || observedFoldingFeature,
            compactMetrics = current.compactMetrics ?: prev.compactMetrics,
            expandedMetrics = current.expandedMetrics ?: prev.expandedMetrics
        )
        _profileFlow.value = merged
        return merged
    }

    fun observeFoldingFeatures(activity: Activity): Flow<Boolean> =
        WindowInfoTracker.getOrCreate(activity)
            .windowLayoutInfo(activity)
            .map { info -> info.displayFeatures.any { it is FoldingFeature } }
            .onEach { hasFold ->
                if (hasFold) {
                    observedFoldingFeature = true
                    _profileFlow.value = _profileFlow.value.copy(isFoldable = true)
                }
            }

    suspend fun recordSurfaceObservation(
        widthPx: Int,
        heightPx: Int,
        density: Float,
        refreshRateHz: Float
    ): ScreenProfile {
        val safeRefresh = if (refreshRateHz > 1f) refreshRateHz else 60f
        val profile = ProfileClassifier.classify(widthPx, heightPx, density)
        val snapshot = DisplayMetricsSnapshot(
            widthPx = widthPx,
            heightPx = heightPx,
            density = density,
            refreshRateHz = safeRefresh,
            observedAtEpochMs = clockMs()
        )
        if (snapshot.isValid) {
            preferences.recordObservedMetrics(profile, snapshot)
            val prev = _profileFlow.value
            val updated = when (profile) {
                ScreenProfile.COMPACT -> prev.copy(
                    activeProfile = profile,
                    compactMetrics = snapshot,
                    isFoldable = prev.isFoldable || prev.expandedMetrics != null
                )
                ScreenProfile.EXPANDED -> prev.copy(
                    activeProfile = profile,
                    expandedMetrics = snapshot,
                    isFoldable = prev.isFoldable || prev.compactMetrics != null
                )
            }
            _profileFlow.value = updated
        }
        return profile
    }

    private fun readInitialProfile(): DeviceDisplayProfile {
        val pm = appContext.packageManager
        val hasHinge = runCatching {
            pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
        }.getOrDefault(false)

        val dm = appContext.getSystemService(DisplayManager::class.java)
        val displays = runCatching { dm?.displays?.toList().orEmpty() }.getOrDefault(emptyList())
        val defaultDisplay = displays.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }
            ?: displays.firstOrNull()

        val density = appContext.resources.displayMetrics.density.takeIf { it > 0f } ?: 2.5f
        val mode = defaultDisplay?.mode
        val widthPx = mode?.physicalWidth ?: appContext.resources.displayMetrics.widthPixels
        val heightPx = mode?.physicalHeight ?: appContext.resources.displayMetrics.heightPixels
        val refreshHz = mode?.refreshRate?.takeIf { it > 1f } ?: 60f

        val activeProfile = ProfileClassifier.classify(widthPx, heightPx, density)
        val currentSnapshot = DisplayMetricsSnapshot(
            widthPx = widthPx,
            heightPx = heightPx,
            density = density,
            refreshRateHz = refreshHz,
            observedAtEpochMs = clockMs()
        ).takeIf { it.isValid }

        val multiBuiltInDisplay = displays.size > 1
        val isFoldable = hasHinge || observedFoldingFeature || multiBuiltInDisplay

        return DeviceDisplayProfile(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            isFoldable = isFoldable,
            hasHingeSensor = hasHinge,
            displayCount = displays.size.coerceAtLeast(1),
            activeProfile = activeProfile,
            compactMetrics = if (activeProfile == ScreenProfile.COMPACT) currentSnapshot else null,
            expandedMetrics = if (activeProfile == ScreenProfile.EXPANDED) currentSnapshot else null
        )
    }
}
