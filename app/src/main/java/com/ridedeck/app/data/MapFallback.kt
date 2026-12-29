package com.ridedeck.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.Looper
import com.ridedeck.app.util.hasPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.ceil

/** Foreground map position and route origin. Never a source of motion, heading or a ride fix. */
data class MapFallback(val point: GeoPoint, val accuracyM: Int, val cached: Boolean)

internal enum class MapAccess { COARSE, FINE }

internal data class MapSample(
    val point: GeoPoint,
    val accuracyM: Float,
    val measuredMs: Long,
    val cached: Boolean,
) {
    fun validAt(now: Long, maxAgeMs: Long = MAX_AGE_MS) = measuredMs > 0 && now - measuredMs in 0 until maxAgeMs &&
        point.lat in -90.0..90.0 && point.lon in -180.0..180.0 &&
        accuracyM > 0f && accuracyM <= 3_000f

    companion object {
        const val MAX_AGE_MS = 120_000L
        // Android may throttle obfuscated readings for roughly ten minutes.
        const val COARSE_MAX_AGE_MS = 10 * 60_000L
        const val LIVE_MS = 15_000L
        val preference = compareBy<MapSample> { it.measuredMs }.thenByDescending { it.accuracyM }.thenBy { !it.cached }
    }
}

internal interface MapLocationSource {
    fun access(): MapAccess?
    fun lastKnown(access: MapAccess): List<MapSample>

    /** A null update signals a provider change. Return a cancellation function if registered. */
    fun subscribe(update: (MapSample?) -> Unit): (() -> Unit)?
}

/** Main-thread owner of a single foreground subscription and the next elapsed-time deadline. */
internal class MapFallbackTracker(
    private val scope: CoroutineScope,
    private val source: MapLocationSource,
    private val elapsedMs: () -> Long,
    private val gps: () -> LocationState?, // null during debug replay
) {
    private val current = MutableStateFlow<MapFallback?>(null)
    val state: StateFlow<MapFallback?> = current
    private var visible = false
    private var timer: Job? = null
    private var unsubscribe: (() -> Unit)? = null
    private var generation = 0L
    private var access: MapAccess? = null
    private var sample: MapSample? = null

    fun setVisible(value: Boolean) {
        visible = value
        refresh()
    }

    fun gpsChanged() {
        if (visible) refresh()
    }

    private fun clear() {
        generation++
        unsubscribe?.invoke()
        unsubscribe = null
        sample = null
        current.value = null
        access = null
    }

    private fun schedule(waitMs: Long) {
        timer = scope.launch {
            delay(waitMs)
            timer = null
            refresh()
        }
    }

    private fun refresh(incoming: MapSample? = null, providersChanged: Boolean = false) {
        timer?.cancel()
        timer = null
        val fix = if (visible) gps() else null
        if (fix == null) return clear()
        val now = elapsedMs()
        if (fix.elapsedRealtimeMs > 0 && fix.hasFreshFix(System.currentTimeMillis(), now)) {
            clear()
            schedule(LocationFixPolicy.MAX_AGE_MS - (now - fix.elapsedRealtimeMs))
            return
        }

        val permission = source.access() ?: return clear()
        val permissionChanged = permission != access
        if (permissionChanged) {
            // A callback queued before a fine -> coarse transition must never enter the new session.
            clear()
            access = permission
        }
        if (unsubscribe == null) {
            val token = generation
            unsubscribe = source.subscribe { update ->
                if (generation == token) refresh(update, providersChanged = update == null)
            }
        }
        val candidates = mutableListOf<MapSample>()
        if (!providersChanged) sample?.let(candidates::add)
        if (permissionChanged || incoming == null) {
            candidates += source.lastKnown(permission)
            if (permission == MapAccess.FINE && fix.gpsProviderEnabled != false &&
                fix.locationPermissionGranted == true && fix.fixAtMs > 0 && fix.accuracyM != null
            ) {
                candidates += MapSample(GeoPoint(fix.lat, fix.lon), fix.accuracyM.toFloat(), fix.elapsedRealtimeMs, true)
            }
        } else candidates += incoming
        val maxAge = if (permission == MapAccess.COARSE) MapSample.COARSE_MAX_AGE_MS else MapSample.MAX_AGE_MS
        sample = candidates.filter { it.validAt(now, maxAge) }.maxWithOrNull(MapSample.preference)
        val best = sample
        if (best == null) {
            current.value = null
            return
        }
        val age = now - best.measuredMs
        val cached = best.cached || age >= MapSample.LIVE_MS
        current.value = MapFallback(best.point, ceil(best.accuracyM).toInt(), cached)
        schedule((if (cached) maxAge else MapSample.LIVE_MS) - age)
    }
}

internal class AndroidMapLocationSource(private val context: Context, private val manager: LocationManager) : MapLocationSource {
    private val providers = buildList {
        add(LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
    }

    override fun access() = when {
        context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) -> MapAccess.FINE
        context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) -> MapAccess.COARSE
        else -> null
    }

    private fun Location.sample(cached: Boolean) =
        MapSample(GeoPoint(latitude, longitude), if (hasAccuracy()) accuracy else 0f, elapsedRealtimeNanos / 1_000_000L, cached)

    @SuppressLint("MissingPermission")
    override fun lastKnown(access: MapAccess): List<MapSample> {
        // Android 12+ returns a system-obfuscated point for coarse-only callers, including from GPS.
        // Never reuse the fine listener's unfiltered state after permission has been downgraded.
        val allowed = if (access == MapAccess.FINE || Build.VERSION.SDK_INT >= 31) {
            providers + LocationManager.GPS_PROVIDER
        } else providers
        return allowed.mapNotNull { provider ->
            runCatching {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider)?.sample(true) else null
            }.getOrNull()
        }
    }

    @SuppressLint("MissingPermission")
    override fun subscribe(update: (MapSample?) -> Unit): (() -> Unit)? {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = update(location.sample(false))
            override fun onProviderEnabled(provider: String) = update(null)
            override fun onProviderDisabled(provider: String) = update(null)
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        }
        // Providers can be absent. Avoid a second GPS subscription when the fine listener is running.
        var registered = false
        val sources = if (Build.VERSION.SDK_INT >= 31 && access() == MapAccess.COARSE) {
            providers + LocationManager.GPS_PROVIDER
        } else providers
        for (provider in sources) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 31) {
                    val request = LocationRequest.Builder(5_000L).setQuality(LocationRequest.QUALITY_BALANCED_POWER_ACCURACY).build()
                    manager.requestLocationUpdates(provider, request, context.mainExecutor, listener)
                } else {
                    manager.requestLocationUpdates(provider, 5_000L, 0f, listener, Looper.getMainLooper())
                }
                registered = true
            }
        }
        if (!registered) return null
        return { runCatching { manager.removeUpdates(listener) } }
    }
}
