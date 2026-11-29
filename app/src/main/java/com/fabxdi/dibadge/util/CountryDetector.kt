package com.fabxdi.dibadge.util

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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Finds the country the phone is in. Only the country code is kept: the location itself
 * is used once and thrown away, and nothing about it is stored or sent.
 */
object CountryDetector {

    sealed class Result {
        data class Found(val iso: String) : Result()
        object NoPermission : Result()
        object LocationOff : Result()
        object Failed : Result()
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun detect(context: Context): Result {
        if (!hasPermission(context)) return Result.NoPermission
        val app = context.applicationContext
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.Failed
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            else -> return Result.LocationOff
        }
        return try {
            val location = freshLocation(app, lm, provider) ?: lastKnown(lm) ?: return Result.Failed
            val iso = withContext(Dispatchers.IO) { countryOf(app, location) }
            if (iso != null && iso.length == 2) Result.Found(iso.uppercase()) else Result.Failed
        } catch (e: SecurityException) {
            Result.NoPermission
        } catch (e: Exception) {
            Result.Failed
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(lm: LocationManager): Location? {
        var best: Location? = null
        for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
            val l = try { lm.getLastKnownLocation(p) } catch (e: Exception) { null }
            if (l != null && (best == null || l.time > best.time)) best = l
        }
        return best
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun freshLocation(app: Context, lm: LocationManager, provider: String): Location? =
        withTimeoutOrNull(8000) {
            suspendCancellableCoroutine { cont ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(app)) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location)
                        }
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    cont.invokeOnCancellation { lm.removeUpdates(listener) }
                    lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            }
        }

    /** Turns coordinates into a country code. The coordinates are not kept. */
    @Suppress("DEPRECATION")
    private suspend fun countryOf(context: Context, location: Location): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.ENGLISH)
        return withTimeoutOrNull(8000) {
            if (Build.VERSION.SDK_INT >= 33) {
                suspendCancellableCoroutine<String?> { cont ->
                    geocoder.getFromLocation(location.latitude, location.longitude, 1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull()?.countryCode)
                            }
                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                }
            } else {
                geocoder.getFromLocation(location.latitude, location.longitude, 1)
                    ?.firstOrNull()?.countryCode
            }
        }
    }
}
