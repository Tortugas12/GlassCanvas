package com.glasscanvas.app.engine

/**
 * In-memory, lock-free state holder bridging [GlassLauncherGuardService] (Layer 2)
 * and [GlassWallpaperService] (Layer 1) with zero hot-path latency on home-screen taps.
 *
 * Fail-open contract: when [isGuardConnected] is `false`, [isHomeObstructed] always returns
 * `false` so wallpaper taps can never become stuck blocked if the optional Accessibility
 * Service is disabled or disconnected.
 */
object LauncherOverlayTracker {
    @Volatile
    private var guardConnected: Boolean = false

    @Volatile
    private var homeObstructed: Boolean = false

    @Volatile
    private var lastReturnedToHomeUptimeMs: Long = 0L

    @Volatile
    private var lastStateReason: String = REASON_NOT_CONNECTED

    @Volatile
    private var lastObservedZoom: Float = 0f

    @Volatile
    private var peakObservedZoom: Float = 0f

    @Volatile
    private var lastHomePackage: String = ""

    fun onServiceConnected(homePackage: String = "") {
        guardConnected = true
        homeObstructed = false
        lastReturnedToHomeUptimeMs = 0L
        lastHomePackage = homePackage
        lastStateReason = REASON_HOME
    }

    fun onServiceDisconnected() {
        guardConnected = false
        homeObstructed = false
        lastReturnedToHomeUptimeMs = 0L
        lastStateReason = REASON_NOT_CONNECTED
    }

    fun updateHomeState(
        obstructed: Boolean,
        reason: String,
        nowUptimeMs: Long,
        homePackage: String = lastHomePackage
    ) {
        if (!guardConnected) return
        val wasObstructed = homeObstructed
        homeObstructed = obstructed
        lastStateReason = reason
        if (homePackage.isNotBlank()) {
            lastHomePackage = homePackage
        }
        if (wasObstructed && !obstructed) {
            lastReturnedToHomeUptimeMs = nowUptimeMs
        }
    }

    fun recordWallpaperZoom(zoom: Float) {
        val clamped = zoom.coerceIn(0f, 1f)
        lastObservedZoom = clamped
        if (clamped > peakObservedZoom) {
            peakObservedZoom = clamped
        }
    }

    fun resetZoomDiagnostics() {
        lastObservedZoom = 0f
        peakObservedZoom = 0f
    }

    fun isGuardConnected(): Boolean = guardConnected

    fun isHomeObstructed(): Boolean = guardConnected && homeObstructed

    fun lastReturnedToHomeUptimeMs(): Long = if (guardConnected) lastReturnedToHomeUptimeMs else 0L

    fun diagnosticsSnapshot(): TouchGuardDiagnostics = TouchGuardDiagnostics(
        isAccessibilityGuardConnected = guardConnected,
        isHomeObstructed = isHomeObstructed(),
        stateReason = lastStateReason,
        lastObservedZoom = lastObservedZoom,
        peakObservedZoom = peakObservedZoom,
        detectedHomePackage = lastHomePackage
    )

    internal fun resetForTest() {
        guardConnected = false
        homeObstructed = false
        lastReturnedToHomeUptimeMs = 0L
        lastStateReason = REASON_NOT_CONNECTED
        lastObservedZoom = 0f
        peakObservedZoom = 0f
        lastHomePackage = ""
    }

    const val REASON_NOT_CONNECTED = "Not enabled"
    const val REASON_HOME = "Home screen"
    const val REASON_HOME_UNKNOWN = "Home app unknown"
}

data class TouchGuardDiagnostics(
    val isAccessibilityGuardConnected: Boolean = false,
    val isHomeObstructed: Boolean = false,
    val stateReason: String = LauncherOverlayTracker.REASON_NOT_CONNECTED,
    val lastObservedZoom: Float = 0f,
    val peakObservedZoom: Float = 0f,
    val detectedHomePackage: String = ""
)
