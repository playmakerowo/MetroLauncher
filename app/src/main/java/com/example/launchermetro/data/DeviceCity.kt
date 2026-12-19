package com.example.launchermetro.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.roundToLong

/**
 * True when the device position had no known name. [City.name] then holds a Spanish placeholder
 * that was saved; the UI shows its own string resource instead of the name.
 */
val City.hasGenericName: Boolean get() = name == DEVICE_CITY_FALLBACK_NAME

sealed interface DeviceCityResult {
    /** [city] has coordinates rounded to 2 decimals (about 1 km). It is not saved. */
    data class Found(val city: City) : DeviceCityResult

    /** The app does not have ACCESS_COARSE_LOCATION. */
    data object NoPermission : DeviceCityResult

    /** Location is turned off in the system settings. */
    data object Disabled : DeviceCityResult

    /** The device has no usable provider, or none gave a position in time. */
    data object Unavailable : DeviceCityResult
}

/** Finds the city the device is in, with the platform [LocationManager] and approximate location. */
internal class DeviceCityFinder(private val context: Context) {

    suspend fun find(): DeviceCityResult = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext DeviceCityResult.NoPermission
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext DeviceCityResult.Unavailable
        try {
            if (!isLocationEnabled(manager)) return@withContext DeviceCityResult.Disabled
            val providers = usableProviders(manager)
            val location = recentLocation(manager, providers)
                ?: providers.firstOrNull()?.let { currentLocation(manager, it) }
                ?: return@withContext DeviceCityResult.Unavailable
            // Rounded first, so the exact position is never stored, sent or geocoded.
            val latitude = roundCoordinate(location.latitude)
            val longitude = roundCoordinate(location.longitude)
            DeviceCityResult.Found(cityAt(latitude, longitude))
        } catch (e: SecurityException) {
            // The user can revoke the permission at any moment.
            DeviceCityResult.NoPermission
        } catch (e: IllegalArgumentException) {
            // A provider can disappear between the check and its use.
            Log.w(WEATHER_LOG_TAG, "Location provider is gone")
            DeviceCityResult.Unavailable
        }
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun isLocationEnabled(manager: LocationManager): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }

    /** Before API 31, GPS needs the fine permission, so only the network provider can be used. */
    private fun usableProviders(manager: LocationManager): List<String> {
        val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                LocationManager.FUSED_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
            )
        } else {
            listOf(LocationManager.NETWORK_PROVIDER)
        }
        val existing = manager.allProviders
        return candidates.filter { it in existing && manager.isProviderEnabled(it) }
    }

    @SuppressLint("MissingPermission") // Checked in find(), which also catches SecurityException.
    private fun recentLocation(manager: LocationManager, providers: List<String>): Location? {
        val oldestNanos = SystemClock.elapsedRealtimeNanos() - LOCATION_MAX_AGE_MS * NANOS_PER_MS
        return providers.mapNotNull { manager.getLastKnownLocation(it) }
            .filter { it.elapsedRealtimeNanos >= oldestNanos }
            .maxByOrNull { it.elapsedRealtimeNanos }
    }

    private suspend fun currentLocation(manager: LocationManager, provider: String): Location? =
        withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                requestCurrentLocation(manager, provider)
            } else {
                requestSingleUpdate(manager, provider)
            }
        }

    @RequiresApi(Build.VERSION_CODES.R)
    @SuppressLint("MissingPermission")
    private suspend fun requestCurrentLocation(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            manager.getCurrentLocation(provider, signal, Dispatchers.IO.asExecutor()) { location ->
                continuation.resume(location)
            }
        }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private suspend fun requestSingleUpdate(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            // Every method is overridden: they have no default implementation before API 30.
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (continuation.isActive) continuation.resume(location)
                }

                override fun onProviderDisabled(provider: String) {
                    if (continuation.isActive) continuation.resume(null)
                }

                override fun onProviderEnabled(provider: String) = Unit

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            continuation.invokeOnCancellation { manager.removeUpdates(listener) }
            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            // Cancelled before the request was registered, so the handler above removed nothing.
            if (continuation.isCancelled) manager.removeUpdates(listener)
        }

    /** Names the place with the system geocoder, or uses a generic name when that fails. */
    private suspend fun cityAt(latitude: Double, longitude: Double): City {
        val address = if (Geocoder.isPresent()) {
            withTimeoutOrNull(GEOCODER_TIMEOUT_MS) { addressAt(latitude, longitude) }
        } else {
            null
        }
        val name = address?.let { it.locality.clean() ?: it.subAdminArea.clean() ?: it.adminArea.clean() }
        return City(
            name = name ?: DEVICE_CITY_FALLBACK_NAME,
            region = address?.adminArea.clean(),
            country = address?.countryName.clean(),
            latitude = latitude,
            longitude = longitude,
        )
    }

    @Suppress("DEPRECATION") // The listener version needs API 33.
    private suspend fun addressAt(latitude: Double, longitude: Double): Address? {
        val geocoder = Geocoder(context, AppLanguage.effectiveLocale(context))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return requestAddress(geocoder, latitude, longitude)
        }
        return try {
            runInterruptible { geocoder.getFromLocation(latitude, longitude, 1) }?.firstOrNull()
        } catch (e: IOException) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun requestAddress(geocoder: Geocoder, latitude: Double, longitude: Double): Address? =
        suspendCancellableCoroutine { continuation ->
            val listener = object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    continuation.resume(addresses.firstOrNull())
                }

                override fun onError(errorMessage: String?) {
                    continuation.resume(null)
                }
            }
            geocoder.getFromLocation(latitude, longitude, 1, listener)
        }

    private fun String?.clean(): String? =
        this?.trim()?.take(WEATHER_MAX_TEXT_LENGTH)?.takeIf { it.isNotEmpty() }

    private fun roundCoordinate(value: Double): Double = (value * 100).roundToLong() / 100.0

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}
