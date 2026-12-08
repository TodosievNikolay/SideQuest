package com.example.sidequest.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class DevicePosition(val latitude: Double, val longitude: Double)

/**
 * Reads the device's approximate (coarse) position once, only after the player asks for it.
 * Nothing is tracked in the background.
 */
class DeviceLocator(context: Context) {
    private val appContext = context.applicationContext

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** The current approximate position, a recent last-known one, or null when location is off or denied. */
    @SuppressLint("MissingPermission")
    suspend fun approximatePosition(): DevicePosition? {
        if (!hasPermission()) return null
        val manager = appContext.getSystemService(LocationManager::class.java) ?: return null
        if (!LocationManagerCompat.isLocationEnabled(manager)) return null
        val location = try {
            val lastKnown = lastKnownLocation(manager)
            when {
                // A fix from the last couple of minutes is as good as a new one and avoids the wait.
                lastKnown != null && ageMillis(lastKnown) < RECENT_FIX_AGE_MILLIS -> lastKnown
                // With an older fix to fall back on, a slow provider is not worth a long wait.
                lastKnown != null -> currentLocation(manager, SHORT_TIMEOUT_MILLIS) ?: lastKnown
                else -> currentLocation(manager, LONG_TIMEOUT_MILLIS)
            }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        return location?.takeIf { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
            ?.let { DevicePosition(it.latitude, it.longitude) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(manager: LocationManager, timeoutMillis: Long): Location? {
        val provider = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.hasProvider(LocationManager.FUSED_PROVIDER) ->
                LocationManager.FUSED_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            // Before Android 12, coarse permission does not grant the GPS provider.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            else -> return null
        }
        return withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(appContext),
                ) { location -> if (continuation.isActive) continuation.resume(location) }
            }
        }
    }

    /** The newest last-known fix from any enabled provider, if it is under half an hour old. */
    @SuppressLint("MissingPermission")
    private fun lastKnownLocation(manager: LocationManager): Location? =
        manager.getProviders(true)
            .mapNotNull { provider ->
                try {
                    manager.getLastKnownLocation(provider)
                } catch (_: SecurityException) {
                    null
                }
            }
            .filter { ageMillis(it) < MAX_LAST_KNOWN_AGE_MILLIS }
            .minByOrNull(::ageMillis)

    // Elapsed realtime is immune to wall-clock changes, unlike Location.time.
    private fun ageMillis(location: Location): Long =
        SystemClock.elapsedRealtime() - LocationCompat.getElapsedRealtimeMillis(location)

    private companion object {
        const val LONG_TIMEOUT_MILLIS = 10_000L
        const val SHORT_TIMEOUT_MILLIS = 4_000L
        const val RECENT_FIX_AGE_MILLIS = 2 * 60 * 1_000L
        const val MAX_LAST_KNOWN_AGE_MILLIS = 30 * 60 * 1_000L
    }
}
