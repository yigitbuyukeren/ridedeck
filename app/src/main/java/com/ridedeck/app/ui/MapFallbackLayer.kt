package com.ridedeck.app.ui

import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.MapFallback
import kotlin.math.cos
import kotlin.math.log2
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

private const val AREA = "location-accuracy"
private const val DOT = "location-dot"

// Accuracy is measured in metres. A polygon remains to scale when the map is tilted or zoomed.
internal fun Style.addAccuracyArea() {
    addSource(GeoJsonSource(AREA))
    addLayer(FillLayer(AREA, AREA).withProperties(
        fillColor("#409CFF"), fillOpacity(0.23f), fillOutlineColor("#65B3FF")
    ))
}

internal fun Style.addFallbackDot() {
    addSource(GeoJsonSource(DOT))
    addLayer(CircleLayer(DOT, DOT).withProperties(
        circleColor("#0A84FF"), circleRadius(8f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)
    ))
}

internal fun Style.drawFallback(fix: MapFallback?) {
    if (fix == null) {
        clearRouteSource(AREA)
        clearRouteSource(DOT)
        return
    }
    val point = fix.point
    val ring = (0 until 48).map {
        val p = Geo.offset(point, -it * 7.5, fix.accuracyM.toDouble())
        Point.fromLngLat(p.lon, p.lat)
    }
    getSourceAs<GeoJsonSource>(AREA)?.setGeoJson(Polygon.fromLngLats(listOf(ring + ring.first())))
    getSourceAs<GeoJsonSource>(DOT)?.setGeoJson(Point.fromLngLat(point.lon, point.lat))
}

internal fun MapFallback.camera(left: Double = 0.0, right: Double = 0.0) =
    CameraUpdateFactory.newCameraPosition(
        CameraPosition.Builder().target(LatLng(point.lat, point.lon))
            // Roughly 65 logical pixels of radius in MapLibre's 512-pixel world.
            .zoom(log2(78_271.52 * cos(Math.toRadians(point.lat)) * 65 / accuracyM).coerceIn(8.0, 16.0))
            .padding(left, 0.0, right, 0.0).tilt(0.0).bearing(0.0).build()
    )
