package com.glasscanvas.app.data.telemetry

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val cityName: String
)

class LocationResolver(context: Context) {
    private val appContext = context.applicationContext

    fun hasCoarseLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun resolveCurrentLocation(): ResolvedLocation? = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext null
        }

        val manager = appContext.getSystemService(LocationManager::class.java) ?: return@withContext null
        val location = fetchBestLocation(manager) ?: return@withContext null
        val cityName = reverseGeocodeCity(location.latitude, location.longitude) ?: "Current Location"
        ResolvedLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            cityName = cityName
        )
    }

    @Suppress("MissingPermission")
    private suspend fun fetchBestLocation(manager: LocationManager): Location? {
        if (ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val providers = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )

        val recentCutoffMs = System.currentTimeMillis() - RECENT_LOCATION_MAX_AGE_MS
        val lastKnown = providers
            .mapNotNull { provider ->
                runCatching {
                    if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
                }.getOrNull()
            }
            .maxByOrNull { it.time }

        if (lastKnown != null && lastKnown.time >= recentCutoffMs) {
            return lastKnown
        }

        val activeProvider = providers.firstOrNull { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
        if (activeProvider != null) {
            val fresh = withTimeoutOrNull(CURRENT_LOCATION_TIMEOUT_MS) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        manager.getCurrentLocation(
                            activeProvider,
                            signal,
                            appContext.mainExecutor
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (fresh != null) return fresh
        }

        return lastKnown
    }

    private suspend fun reverseGeocodeCity(lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        return withTimeoutOrNull(GEOCODER_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val geocoder = Geocoder(appContext, Locale.getDefault())
                runCatching {
                    geocoder.getFromLocation(lat, lon, 1) { addresses ->
                        val addr = addresses.firstOrNull()
                        val city = addr?.locality
                            ?: addr?.subAdminArea
                            ?: addr?.adminArea
                        if (cont.isActive) cont.resume(city?.takeIf { it.isNotBlank() })
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    companion object {
        private const val RECENT_LOCATION_MAX_AGE_MS = 30L * 60L * 1000L
        private const val CURRENT_LOCATION_TIMEOUT_MS = 6_000L
        private const val GEOCODER_TIMEOUT_MS = 4_000L
    }
}
