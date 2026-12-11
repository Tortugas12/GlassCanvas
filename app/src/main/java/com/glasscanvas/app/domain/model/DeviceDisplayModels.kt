package com.glasscanvas.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class DisplayMetricsSnapshot(
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val refreshRateHz: Float,
    val observedAtEpochMs: Long = 0L
) {
    val isValid: Boolean
        get() = widthPx > 0 && heightPx > 0 && density > 0f && refreshRateHz > 0f
}

@Serializable
data class DeviceDisplayProfile(
    val manufacturer: String = "",
    val model: String = "",
    val isFoldable: Boolean = false,
    val hasHingeSensor: Boolean = false,
    val displayCount: Int = 1,
    val activeProfile: ScreenProfile = ScreenProfile.COMPACT,
    val compactMetrics: DisplayMetricsSnapshot? = null,
    val expandedMetrics: DisplayMetricsSnapshot? = null
) {
    fun metricsFor(profile: ScreenProfile): DisplayMetricsSnapshot? = when (profile) {
        ScreenProfile.COMPACT -> compactMetrics
        ScreenProfile.EXPANDED -> expandedMetrics
    }
}
