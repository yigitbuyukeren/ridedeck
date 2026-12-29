package com.ridedeck.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ridedeck.app.data.CameraPlan
import com.ridedeck.app.data.FrameThrottle
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.PositionSmoother
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteSnap
import com.ridedeck.app.data.hasFreshFix
import com.ridedeck.app.data.shortestTurn
import android.os.SystemClock
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point

private const val SETTLE_MS = 700L
private const val COMPASS_BELOW_KMH = 8
private const val PROGRESS_MIN_INTERVAL_NS = 100_000_000L
private const val MARKER_MIN_DEG = 1e-6 // ~0.11 m
private const val MARKER_MIN_BEARING_DEG = 0.5

/**
 * Draws my position marker, and when [follow] is set the tilted chase camera, once per frame from a
 * [PositionSmoother] instead of once per GPS fix, so the ride looks continuous rather than hopping every second.
 *
 * While navigating, [route] lets [RouteSnap] draw the marker on the road when the fix is only a little
 * beside it. The drawn route split shares that position. Guidance and off-route detection keep using
 * the raw fix and heading.
 */
@Composable
internal fun SmoothFollow(
    map: MapLibreMap?,
    mapView: MapView,
    styleReady: Boolean,
    me: LocationState,
    follow: Boolean,
    zoom: Double,
    tilt: Double,
    padTopFraction: Double,
    maxFps: Int,
    /** Pixels covered by panels on either side; the vehicle is centred in what is left. */
    padLeftPx: Double = 0.0,
    padRightPx: Double = 0.0,
    route: Route? = null,
    progressIndex: Int = 0,
    progressFraction: Double = 0.0,
) {
    val compass = rememberCompassHeading()
    val latestMe by rememberUpdatedState(me)
    val latestFollow by rememberUpdatedState(follow)
    val latestMaxFps by rememberUpdatedState(maxFps)
    val latestZoom by rememberUpdatedState(zoom)
    val latestTilt by rememberUpdatedState(tilt)
    val latestPadLeft by rememberUpdatedState(padLeftPx)
    val latestPadRight by rememberUpdatedState(padRightPx)
    val latestRoute by rememberUpdatedState(route)
    val latestProgressIndex by rememberUpdatedState(progressIndex)
    val latestProgressFraction by rememberUpdatedState(progressFraction)
    val smoother = remember { PositionSmoother() }
    val snapper = remember { RouteSnap() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(me.fixAtMs, styleReady) {
        val elapsed = SystemClock.elapsedRealtime()
        val canShowPosition = me.fixAtMs > 0L &&
            me.gpsProviderEnabled != false &&
            me.locationPermissionGranted != false &&
            me.lat.isFinite() && me.lon.isFinite()
        if (me.hasFreshFix(System.currentTimeMillis(), elapsed)) {
            val ageMs = if (me.elapsedRealtimeMs > 0L) elapsed - me.elapsedRealtimeMs else 0L
            smoother.onFix(me.lat, me.lon, me.speedKmh / 3.6, me.bearing, System.nanoTime() - ageMs * 1_000_000L)
        } else if (canShowPosition) {
            // Keep the last-known position marker visible without dead-reckoning when a fix ages past 5 s
            // (for example, while previewing a route, stopped at a light, or after a day/night style reload).
            smoother.onFix(me.lat, me.lon, 0.0, me.bearing, System.nanoTime())
        } else smoother.reset()
    }

    LaunchedEffect(map, styleReady, lifecycle) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapper.reset()
            var fps = latestMaxFps
            var throttle = FrameThrottle(fps)
            var entryStartNs = 0L
            var entryFrom: CameraPosition? = null
            var drawnLat = Double.NaN
            var drawnLon = Double.NaN
            var drawnBearing = Double.NaN
            var alignedBearing = Double.NaN
            var lastFrameNs = 0L
            var progressRoute: Route? = null
            var lastProgressNs = 0L
            var markerAlongM: Double? = null
            var drawnAlongM: Double? = null
            var wasFollowing = false
            while (true) {
                val now = withFrameNanos { it }
                if (fps != latestMaxFps) {
                    fps = latestMaxFps
                    throttle = FrameThrottle(fps)
                }
                if (!throttle.shouldDraw(now)) continue
                val current = m.cameraPosition
                val f = smoother.step(now, current.bearing) ?: continue
                val routeNow = latestRoute
                val following = latestFollow
                val location = latestMe
                val shown = snapper.display(
                    routeNow, latestProgressIndex, latestProgressFraction,
                    f.estimate, location.bearing?.toDouble(), location.speedMps.toDouble(), f.positionEase,
                )
                val lat = if (shown.onRoute) shown.point.lat else f.lat
                val lon = if (shown.onRoute) shown.point.lon else f.lon
                val moving = location.speedKmh >= COMPASS_BELOW_KMH
                val targetHeading = if (moving) shown.roadBearing ?: f.bearing else f.bearing
                val dtS = (now - lastFrameNs) / 1e9
                lastFrameNs = now
                alignedBearing = when {
                    alignedBearing.isNaN() -> targetHeading
                    location.speedKmh == 0 -> alignedBearing
                    else -> CameraPlan.easeHeading(alignedBearing, targetHeading, dtS)
                }
                val markerBearing = CameraPlan.markerRotation(
                    alignedBearing, current.bearing, compass.value?.toDouble(), moving, following,
                )
                val markerChanged = drawnLat.isNaN() ||
                    kotlin.math.abs(lat - drawnLat) >= MARKER_MIN_DEG ||
                    kotlin.math.abs(lon - drawnLon) >= MARKER_MIN_DEG ||
                    kotlin.math.abs(shortestTurn(markerBearing - drawnBearing)) >= MARKER_MIN_BEARING_DEG ||
                    (markerBearing == 0.0 && drawnBearing != 0.0)
                if (markerChanged) {
                    drawnLat = lat; drawnLon = lon; drawnBearing = markerBearing
                    m.style?.getSourceAs<GeoJsonSource>(SRC_ME)?.setGeoJson(
                        org.maplibre.geojson.FeatureCollection.fromFeature(
                            Feature.fromGeometry(Point.fromLngLat(lon, lat)).also { it.addNumberProperty("bearing", markerBearing) }
                        )
                    )
                }
                if (routeNow !== progressRoute) {
                    progressRoute = routeNow
                    lastProgressNs = 0L
                    drawnAlongM = null
                    markerAlongM = shown.snappedAlongM
                } else if (markerChanged || !shown.onRoute || markerAlongM == null) {
                    markerAlongM = shown.snappedAlongM
                }
                // Keep a pending last update across throttled frames, including loss of the snap.
                val progressChanged = markerAlongM != drawnAlongM
                if (routeNow != null && progressChanged && now - lastProgressNs >= PROGRESS_MIN_INTERVAL_NS) {
                    m.style?.let { style ->
                        updateDrawnProgress(style, routeNow, markerAlongM ?: Double.NaN)
                        drawnAlongM = markerAlongM
                        lastProgressNs = now
                    }
                }
                if (!following) { wasFollowing = false; continue }

                if (!wasFollowing) {
                    entryFrom = current
                    entryStartNs = now
                    wasFollowing = true
                }
                val target = CameraPosition.Builder()
                    .target(LatLng(lat, lon))
                    .zoom(latestZoom)
                    .tilt(latestTilt)
                    .bearing(alignedBearing)
                    .padding(latestPadLeft, mapView.height * padTopFraction, latestPadRight, 0.0)
                    .build()
                val t = (now - entryStartNs) / (SETTLE_MS * 1_000_000.0)
                if (t >= 1.0) entryFrom = null
                val camera = entryFrom?.let { entryCamera(it, target, t) } ?: target
                m.moveCamera(CameraUpdateFactory.newCameraPosition(camera))
            }
        }
    }
}

/** Recompute the endpoint during entry: a fixed 700 ms animation would end a car length or more behind. */
private fun entryCamera(from: CameraPosition, to: CameraPosition, t: Double): CameraPosition {
    val k = t * t * (3.0 - 2.0 * t)
    fun blend(a: Double, b: Double) = a + (b - a) * k
    fun pad(i: Int) = blend(from.padding?.getOrNull(i) ?: 0.0, to.padding?.getOrNull(i) ?: 0.0)
    val end = to.target ?: return to
    // A newly created mini map starts at world zoom. Centre it before zooming in.
    val start = from.target?.takeIf { from.zoom > 2.0 } ?: end
    val lat = blend(start.latitude, end.latitude)
    val lon = shortestTurn(start.longitude + shortestTurn(end.longitude - start.longitude) * k)
    return CameraPosition.Builder()
        .target(LatLng(lat, lon))
        .zoom(blend(from.zoom, to.zoom))
        .tilt(blend(from.tilt, to.tilt))
        .bearing((from.bearing + shortestTurn(to.bearing - from.bearing) * k + 360.0) % 360.0)
        .padding(pad(0), pad(1), pad(2), pad(3))
        .build()
}
