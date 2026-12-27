package com.safalguard.app.antitheft

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

data class OfflineLocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val isLastKnown: Boolean,
    val provider: String
)

/**
 * One-shot offline GPS fix provider using Android's built-in LocationManager (GPS_PROVIDER).
 * No Google Play Services, no Firebase, no continuous polling.
 * Enforces a strict 15-second timeout and falls back to getLastKnownLocation (GPS or Network).
 */
object OfflineLocationProvider {

    private const val GPS_TIMEOUT_MS = 15_000L

    @SuppressLint("MissingPermission")
    fun fetchSingleFix(
        context: Context,
        onComplete: (OfflineLocationFix?) -> Unit
    ) {
        if (!hasLocationPermission(context)) {
            onComplete(null)
            return
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            onComplete(null)
            return
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val completed = AtomicBoolean(false)
        var cancellationSignal: CancellationSignal? = null
        var legacyListener: LocationListener? = null

        fun finishWith(fix: OfflineLocationFix?) {
            if (!completed.compareAndSet(false, true)) return
            mainHandler.removeCallbacksAndMessages(null)
            cancellationSignal?.cancel()
            legacyListener?.let { listener ->
                runCatching { lm.removeUpdates(listener) }
            }
            onComplete(fix)
        }

        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }
            .getOrDefault(false)

        if (!gpsEnabled) {
            finishWith(getBestLastKnownFix(lm))
            return
        }

        // 15-second timeout -> fallback to getLastKnownLocation (GPS or Network)
        mainHandler.postDelayed({
            finishWith(getBestLastKnownFix(lm))
        }, GPS_TIMEOUT_MS)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            cancellationSignal = signal
            runCatching {
                lm.getCurrentLocation(
                    LocationManager.GPS_PROVIDER,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (location != null) {
                        finishWith(location.toFix(isLastKnown = false))
                    } else {
                        finishWith(getBestLastKnownFix(lm))
                    }
                }
            }.onFailure {
                finishWith(getBestLastKnownFix(lm))
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    finishWith(location.toFix(isLastKnown = false))
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            legacyListener = listener
            runCatching {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    0L,
                    0f,
                    listener,
                    Looper.getMainLooper()
                )
            }.onFailure {
                finishWith(getBestLastKnownFix(lm))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownFix(lm: LocationManager): OfflineLocationFix? {
        val gps = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
        val net = runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        val best = when {
            gps != null && net != null -> if (gps.time >= net.time) gps else net
            gps != null -> gps
            else -> net
        }
        return best?.toFix(isLastKnown = true)
    }

    private fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun Location.toFix(isLastKnown: Boolean): OfflineLocationFix {
        return OfflineLocationFix(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracy,
            isLastKnown = isLastKnown,
            provider = provider ?: LocationManager.GPS_PROVIDER
        )
    }
}
