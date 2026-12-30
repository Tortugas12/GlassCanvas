package com.glasscanvas.app.data.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Emits whether the phone has a working internet connection, starting with the current state. */
fun Context.networkAvailabilityFlow(): Flow<Boolean> = callbackFlow {
    val manager = getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        }

        override fun onLost(network: Network) {
            trySend(false)
        }
    }
    // The callback only reports networks, so say so when there is none to report.
    trySend(manager?.activeNetwork != null)
    val registered = runCatching { manager?.registerDefaultNetworkCallback(callback) }.isSuccess
    awaitClose {
        if (registered) runCatching { manager?.unregisterNetworkCallback(callback) }
    }
}.distinctUntilChanged()
