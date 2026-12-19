package com.example.launchermetro.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.util.Log
import androidx.core.content.edit
import com.example.launchermetro.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Result of [VpnControl.disconnect]. */
sealed interface VpnDisconnect {
    /** The VPN is off. */
    data object Done : VpnDisconnect

    /** The system must ask the user. Launch [intent], then call [VpnControl.awaitOff]. */
    class NeedsConsent(val intent: Intent) : VpnDisconnect

    /** Nothing could cut the VPN (for example an always-on VPN) or the platform failed. */
    data object Failed : VpnDisconnect
}

/** A VPN app that accepts explicit broadcasts to turn itself off and on. */
private class SupportedVpn(
    val packageName: String,
    val receiverClass: String,
    val disconnectAction: String,
    val connectAction: String,
)

/**
 * A function, not a top-level val: a static initializer would keep the strings reachable in builds
 * where [VPN_SWITCH_AVAILABLE] is false.
 */
private fun supportedVpns(): List<SupportedVpn> = listOf(
    SupportedVpn(
        packageName = "com.tailscale.ipn",
        receiverClass = "com.tailscale.ipn.IPNReceiver",
        disconnectAction = "com.tailscale.ipn.DISCONNECT_VPN",
        connectAction = "com.tailscale.ipn.CONNECT_VPN",
    ),
)

/**
 * True when this build has the VPN switch (the store flavor sets [BuildConfig.VPN_SWITCH]). When it
 * is false every [VpnControl] entry point returns first, so R8 removes everything that uses
 * [VpnService] and the supported apps' actions.
 */
const val VPN_SWITCH_AVAILABLE: Boolean = BuildConfig.VPN_SWITCH

/** What [VpnControl.canReconnect] is when the switch does not exist. */
private val NO_RECONNECT: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

private const val SUPPORTED_OFF_TIMEOUT_MS = 1_500L
private const val PREPARE_OFF_TIMEOUT_MS = 3_000L
private const val RECONNECT_TIMEOUT_MS = 8_000L

/**
 * Turns the active VPN off, and back on when the app that was turned off supports it.
 * [vpnActive] stays the single source of truth for whether a VPN is up. Nothing runs until a
 * function is called; callers must be collecting [vpnActive] (the top bar icon does) so it is current.
 */
class VpnControl internal constructor(context: Context, private val vpnActive: StateFlow<Boolean>) {

    private val appContext = context.applicationContext

    private val prefs by lazy { appContext.getSharedPreferences(VPN_PREFS_NAME, Context.MODE_PRIVATE) }

    /** Read on first use, because the first reader is the UI, not startup. */
    private val _canReconnect by lazy { MutableStateFlow(VPN_SWITCH_AVAILABLE && rememberedVpn() != null) }

    /**
     * True when this switch turned off an app that can be turned on again, and that app is still
     * installed (checked when it is read and in [reconnect]). Saved across restarts. Cleared when the
     * VPN is cut through the system consent ([awaitOff]) and after a reconnect.
     */
    val canReconnect: StateFlow<Boolean>
        get() = if (!VPN_SWITCH_AVAILABLE) NO_RECONNECT else _canReconnect.asStateFlow()

    /**
     * Turns the VPN off. A supported app (Tailscale) gets its DISCONNECT broadcast and is waited
     * for up to 1.5 s; if the VPN goes off it was that app, which is remembered. Otherwise
     * [VpnService.prepare] decides: null means this app was already authorized and the VPN was just
     * revoked (waits up to 3 s, else [VpnDisconnect.Failed]); an intent is returned as
     * [VpnDisconnect.NeedsConsent].
     */
    suspend fun disconnect(): VpnDisconnect {
        if (!VPN_SWITCH_AVAILABLE) return VpnDisconnect.Failed
        return disconnectNow()
    }

    private suspend fun disconnectNow(): VpnDisconnect = withContext(Dispatchers.IO) {
        if (!vpnActive.value) return@withContext VpnDisconnect.Done
        for (vpn in supportedVpns()) {
            if (!isInstalled(vpn.packageName)) continue
            send(vpn, vpn.disconnectAction)
            if (waitFor(active = false, SUPPORTED_OFF_TIMEOUT_MS)) {
                remember(vpn.packageName)
                return@withContext VpnDisconnect.Done
            }
        }
        val consent = try {
            VpnService.prepare(appContext)
        } catch (e: RuntimeException) {
            Log.w(LOG_TAG, "VPN prepare failed", e)
            return@withContext VpnDisconnect.Failed
        }
        if (consent != null) return@withContext VpnDisconnect.NeedsConsent(consent)
        if (waitFor(active = false, PREPARE_OFF_TIMEOUT_MS)) {
            remember(null)
            VpnDisconnect.Done
        } else {
            VpnDisconnect.Failed
        }
    }

    /**
     * After the consent intent of [VpnDisconnect.NeedsConsent]: waits up to 3 s for the VPN to go
     * off. The VPN was cut through the system, so nothing can reconnect it and [canReconnect] clears.
     */
    suspend fun awaitOff(): Boolean {
        if (!VPN_SWITCH_AVAILABLE) return false
        val off = waitFor(active = false, PREPARE_OFF_TIMEOUT_MS)
        if (off) remember(null)
        return off
    }

    /** Sends CONNECT to the app that was turned off and waits up to 8 s for a VPN. No retries. */
    suspend fun reconnect(): Boolean {
        if (!VPN_SWITCH_AVAILABLE) return false
        return reconnectNow()
    }

    private suspend fun reconnectNow(): Boolean = withContext(Dispatchers.IO) {
        val vpn = rememberedVpn()
        if (vpn == null) {
            _canReconnect.value = false
            return@withContext false
        }
        send(vpn, vpn.connectAction)
        val on = waitFor(active = true, RECONNECT_TIMEOUT_MS)
        if (on) remember(null)
        on
    }

    private suspend fun waitFor(active: Boolean, timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) { vpnActive.first { it == active } } != null

    private fun send(vpn: SupportedVpn, action: String) {
        val intent = Intent(action).setComponent(ComponentName(vpn.packageName, vpn.receiverClass))
        try {
            appContext.sendBroadcast(intent)
        } catch (e: RuntimeException) {
            Log.w(LOG_TAG, "VPN broadcast failed", e)
        }
    }

    private fun isInstalled(packageName: String): Boolean = try {
        appContext.packageManager.getApplicationInfo(packageName, 0).enabled
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** The saved app, if it is still in the table and installed; forgets it otherwise. */
    private fun rememberedVpn(): SupportedVpn? {
        val saved = prefs.getString(VPN_PREFS_KEY_PACKAGE, null) ?: return null
        val vpn = supportedVpns().firstOrNull { it.packageName == saved }
        if (vpn != null && isInstalled(vpn.packageName)) return vpn
        prefs.edit { remove(VPN_PREFS_KEY_PACKAGE) }
        return null
    }

    private fun remember(packageName: String?) {
        prefs.edit { if (packageName == null) remove(VPN_PREFS_KEY_PACKAGE) else putString(VPN_PREFS_KEY_PACKAGE, packageName) }
        _canReconnect.value = packageName != null
    }
}
