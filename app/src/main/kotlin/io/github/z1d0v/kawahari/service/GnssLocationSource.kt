package io.github.z1d0v.kawahari.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Instant indoor + 1 Hz outdoor high-accuracy location source backed by Android LocationManager:
 * - Uses FUSED_PROVIDER (API 31+, instant fix indoors & outdoors, zero Play Services needed)
 * - Simultaneously subscribes to GPS_PROVIDER for 1 Hz high-precision GNSS while riding
 * - Auto-starts on app launch when permission is granted so "You Are Here" region detection is instant.
 */
class GnssLocationSource(
    private val context: Context,
) {
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _location = MutableStateFlow<GeoPoint?>(null)
    val location: StateFlow<GeoPoint?> = _location

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active

    private val _providerName = MutableStateFlow("Idle")
    val providerName: StateFlow<String> = _providerName

    private var listener: LocationListener? = null

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (!hasLocationPermission()) return false
        if (_active.value) return true

        val locListener = LocationListener { loc: Location ->
            publish(loc)
        }
        listener = locListener

        // 1. Seed immediately from best cached last-known location across providers
        val seedProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        var bestLast: Location? = null
        for (p in seedProviders) {
            val candidate = runCatching { locationManager.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (bestLast == null || candidate.time > bestLast.time) {
                bestLast = candidate
            }
        }
        bestLast?.let { publish(it) }

        // 2. Subscribe to FUSED_PROVIDER (instant indoor/outdoor) + GPS_PROVIDER (1 Hz riding precision)
        var subscribedAny = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
        ) {
            runCatching {
                locationManager.requestLocationUpdates(
                    LocationManager.FUSED_PROVIDER,
                    1_000L,
                    0f,
                    locListener,
                    Looper.getMainLooper(),
                )
                subscribedAny = true
            }
        }
        if (runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
            runCatching {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1_000L,
                    0f,
                    locListener,
                    Looper.getMainLooper(),
                )
                subscribedAny = true
            }
        }
        if (!subscribedAny &&
            runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        ) {
            runCatching {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    2_000L,
                    0f,
                    locListener,
                    Looper.getMainLooper(),
                )
                subscribedAny = true
            }
        }

        _active.value = subscribedAny
        return subscribedAny
    }

    fun stop() {
        listener?.let { l -> runCatching { locationManager.removeUpdates(l) } }
        listener = null
        _active.value = false
        _providerName.value = "Idle"
    }

    private fun publish(loc: Location) {
        val current = _location.value
        val nowMs = loc.time.takeIf { it > 0L } ?: System.currentTimeMillis()
        // Ignore noticeably stale/coarse network fixes if we just got a fresh fine GPS fix
        if (current != null && loc.provider == LocationManager.NETWORK_PROVIDER &&
            (System.currentTimeMillis() - current.timestampMs) < 5_000L && current.accuracyM < 25f
        ) {
            return
        }

        val acc = if (loc.hasAccuracy()) loc.accuracy else 30f
        val rawSpeed = if (loc.hasSpeed()) loc.speed.coerceAtLeast(0f) else 0f
        val speedAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && loc.hasSpeedAccuracy()) {
            loc.speedAccuracyMetersPerSecond
        } else 0f

        val candidatePt = GeoPoint(lat = loc.latitude, lon = loc.longitude)
        val dispM = current?.distanceMetersTo(candidatePt) ?: 0.0
        val dtSec = current?.let { ((nowMs - it.timestampMs) / 1000.0).coerceAtLeast(0.1) } ?: 1.0
        val impliedMps = dispM / dtSec

        // Stationary deadband + accuracy & displacement gate:
        // Eliminates phantom 2-8 km/h spikes when moving the phone in hand or standing indoors.
        val cleanSpeedMps = when {
            rawSpeed < 1.25f -> 0f // < 4.5 km/h stationary / walking deadband
            acc > 22f && rawSpeed < 2.8f -> 0f // coarse indoor multipath drift
            speedAcc > 2.2f && rawSpeed < 2.5f -> 0f // noisy low-confidence velocity
            current != null && dispM < 2.5 && impliedMps < 1.0 && rawSpeed < 2.8f -> 0f // phone waved in place
            else -> rawSpeed
        }

        val cleanBearing = if (cleanSpeedMps > 0f && loc.hasBearing()) {
            loc.bearing
        } else {
            current?.bearingDeg ?: 0f
        }

        _providerName.value = (loc.provider ?: "gnss").uppercase()
        _location.value = GeoPoint(
            lat = loc.latitude,
            lon = loc.longitude,
            bearingDeg = cleanBearing,
            speedMps = cleanSpeedMps,
            accuracyM = acc,
            timestampMs = nowMs,
            elevationM = if (loc.hasAltitude()) loc.altitude.toFloat() else current?.elevationM,
        )
    }
}
