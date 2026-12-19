package com.example.launchermetro.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** An installed app that offers a VPN service and can be opened. */
@Immutable
data class VpnApp(val packageName: String, val label: String)

/**
 * Cold: true while at least one VPN network is up. One network callback registered when collected
 * and removed when the collector stops; no polling. The live networks are tracked, so the loss of
 * one VPN does not clear another.
 */
internal fun vpnActiveFlow(context: Context): Flow<Boolean> = callbackFlow {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    if (manager == null) {
        trySend(false)
        awaitClose { }
        return@callbackFlow
    }
    val live = HashSet<Network>()
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            synchronized(live) {
                live += network
                trySend(true)
            }
        }

        override fun onLost(network: Network) {
            synchronized(live) {
                live -= network
                trySend(live.isNotEmpty())
            }
        }
    }
    val request = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()
    trySend(false)
    try {
        manager.registerNetworkCallback(request, callback)
    } catch (e: RuntimeException) {
        Log.w(LOG_TAG, "VPN callback failed", e)
        awaitClose { }
        return@callbackFlow
    }
    awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
}.distinctUntilChanged()

/** Shared by [AppRepository.vpnActive]: runs only while someone collects, stops 5 s after the last one. */
internal fun vpnActiveState(context: Context) =
    vpnActiveFlow(context).stateIn(
        CoroutineScope(Dispatchers.Default),
        SharingStarted.WhileSubscribed(VPN_STOP_TIMEOUT_MS),
        false,
    )

private const val VPN_STOP_TIMEOUT_MS = 5_000L
private const val VPN_SERVICE_ACTION = "android.net.VpnService"

/**
 * Installed, enabled apps with a VPN service and a launch intent (leanback or normal), sorted by
 * label, without this app. Runs off the main thread.
 */
suspend fun AppRepository.vpnApps(): List<VpnApp> = withContext(Dispatchers.IO) { queryVpnApps(appContext) }

private fun queryVpnApps(context: Context): List<VpnApp> {
    val packageManager = context.packageManager
    val intent = Intent(VPN_SERVICE_ACTION)
    val services = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentServices(intent, 0)
        }
    } catch (e: RuntimeException) {
        Log.w(LOG_TAG, "VPN apps query failed", e)
        return emptyList()
    }
    return services.asSequence()
        .mapNotNull { it.serviceInfo }
        .filter { it.enabled && it.applicationInfo.enabled && it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .filter {
            packageManager.getLeanbackLaunchIntentForPackage(it.packageName) != null ||
                packageManager.getLaunchIntentForPackage(it.packageName) != null
        }
        .map { VpnApp(it.packageName, it.applicationInfo.loadLabel(packageManager).toString()) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        .toList()
}
