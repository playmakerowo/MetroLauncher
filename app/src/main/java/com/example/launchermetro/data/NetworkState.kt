package com.example.launchermetro.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/** How the device is connected. [OTHER] covers Bluetooth and similar physical networks. */
enum class NetworkType { WIFI, ETHERNET, MOBILE, OTHER, NONE }

/**
 * The best physical (non-VPN) connection. [internet] is true only when the system has validated that
 * it reaches the internet.
 */
@Immutable
data class NetworkState(val type: NetworkType, val internet: Boolean) {
    companion object {
        val Disconnected = NetworkState(NetworkType.NONE, false)
    }
}

/**
 * Cold: registers one network callback when collected and removes it when the collector stops. It
 * follows every non-VPN network with internet, so a VPN that stays validated never hides the real
 * connection. The state published is the best live network: validated first, then Ethernet, Wi-Fi,
 * mobile, other. It emits only when that state changes (signal strength updates emit nothing), and a
 * handover keeps the other live network, so it never flashes [NetworkState.Disconnected]. No polling,
 * no SSID. Needs only ACCESS_NETWORK_STATE.
 */
internal fun networkStateFlow(context: Context): Flow<NetworkState> = callbackFlow {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    if (manager == null) {
        trySend(NetworkState.Disconnected)
        awaitClose { }
        return@callbackFlow
    }
    val lock = Any()
    val live = HashMap<Network, NetworkState>()
    var last: NetworkState? = null

    /** Sends the best state if it differs from the last one sent. Call with [lock] held. */
    fun publishLocked() {
        val best = live.values.maxWithOrNull(NETWORK_ORDER) ?: NetworkState.Disconnected
        if (best != last) {
            last = best
            trySend(best)
        }
    }

    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            synchronized(lock) {
                live[network] = capabilities.toNetworkState()
                publishLocked()
            }
        }

        override fun onLost(network: Network) {
            synchronized(lock) {
                if (live.remove(network) != null) publishLocked()
            }
        }
    }
    val request = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()
    try {
        manager.registerNetworkCallback(request, callback)
    } catch (e: RuntimeException) {
        Log.w(LOG_TAG, "Network callback failed", e)
        trySend(NetworkState.Disconnected)
        awaitClose { }
        return@callbackFlow
    }
    // With no such network the system never calls the callback, so say so once. With one, the
    // callback reports it right after registering.
    if (!manager.hasPhysicalNetwork()) {
        synchronized(lock) {
            if (last == null) {
                last = NetworkState.Disconnected
                trySend(NetworkState.Disconnected)
            }
        }
    }
    awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
}.flowOn(Dispatchers.IO)

/** Validated beats unvalidated; then Ethernet, Wi-Fi, mobile, other. */
private val NETWORK_ORDER: Comparator<NetworkState> =
    compareBy<NetworkState> { it.internet }.thenBy {
        when (it.type) {
            NetworkType.ETHERNET -> 4
            NetworkType.WIFI -> 3
            NetworkType.MOBILE -> 2
            NetworkType.OTHER -> 1
            NetworkType.NONE -> 0
        }
    }

@Suppress("DEPRECATION") // allNetworks is the only way to list them before API 31 without a callback.
private fun ConnectivityManager.hasPhysicalNetwork(): Boolean = runCatching {
    allNetworks.any { network ->
        getNetworkCapabilities(network)?.let {
            it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        } == true
    }
}.getOrDefault(false)

private fun NetworkCapabilities.toNetworkState(): NetworkState {
    val type = when {
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
        hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.MOBILE
        else -> NetworkType.OTHER
    }
    val internet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    return NetworkState(type, internet)
}
