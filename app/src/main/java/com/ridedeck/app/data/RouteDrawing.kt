package com.ridedeck.app.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow

/** Display-only progress. Never feed the smoothed marker back into navigation or arrival decisions. */
internal class RouteDrawing(val route: Route) {
    private val distances = route.cumulative
    private var matchedM = 0.0
    private var markerM = Double.NaN
    private var markerAtMs = 0L
    private var following = false
    private var boundary = -1
    private var drawnM = Double.NaN
    private var maneuverIndex: Int? = null
    private var zoom = 0.0
    private var turn: Turn? = null

    data class Turn(val stripe: List<GeoPoint>, val bearing: Double)

    // A null field leaves the corresponding source untouched. An empty list clears it.
    data class Changes(
        val near: List<GeoPoint>?,
        val far: List<GeoPoint>?,
        val turnChanged: Boolean,
        val headChanged: Boolean,
        val turn: Turn?,
    )

    fun match(
        index: Int, fraction: Double, maneuver: Int?, cameraZoom: Double, nowMs: Long, follow: Boolean,
    ): Changes {
        val i = index.coerceIn(0, distances.lastIndex - 1)
        val t = if (fraction.isFinite()) fraction.coerceIn(0.0, 1.0) else 0.0
        matchedM = distances[i] + t * (distances[i + 1] - distances[i])
        maneuverIndex = maneuver
        zoom = cameraZoom
        following = follow
        // A GPS fix may arrive between two animation ticks. Don't jump to it and then back again.
        if (!follow || nowMs - markerAtMs > 350L || abs(markerM - matchedM) > 50.0) markerM = Double.NaN
        return draw()
    }

    fun marker(alongM: Double, nowMs: Long): Changes {
        markerAtMs = nowMs
        markerM = if (following && alongM in 0.0..distances.last() && abs(alongM - matchedM) <= 50.0) alongM else Double.NaN
        return draw()
    }

    private fun draw(): Changes {
        val along = if (markerM.isFinite()) markerM else matchedM
        var far: List<GeoPoint>? = null
        var near: List<GeoPoint>? = null
        if (along != drawnM) {
            val i = Geo.vertexAt(distances, along)
            // Leave room to move backwards and forwards across a vertex without repeatedly uploading
            // the long suffix. Both blue pieces meet at the same route vertex over a static grey base.
            if (boundary < i || boundary - i > 64 || (boundary < distances.lastIndex && boundary - i < 4)) {
                boundary = (i + 32).coerceAtMost(distances.lastIndex)
                far = route.shape.subList(boundary, route.shape.size)
            }
            near = Geo.clip(route.shape, distances, along, distances[boundary])
            drawnM = along
        }
        val next = maneuverIndex?.let { route.turnAt(it, along, zoom) }
        val changed = next != turn
        val headChanged = turn?.stripe?.last() != next?.stripe?.last() || turn?.bearing != next?.bearing
        turn = next
        return Changes(near, far, changed, headChanged, next)
    }
}

/** Zoom is in MapLibre's 512-pixel world. Keep the arrow short at street zoom and cap its real reach. */
internal fun Route.turnAt(index: Int, alongM: Double, zoom: Double): RouteDrawing.Turn? {
    val step = maneuvers.getOrNull(index) ?: return null
    if (step.isStop || step.type in 0..7 || step.beginIndex !in shape.indices) return null
    val center = cumulative[step.beginIndex]
    if (center <= alongM || center - alongM > 250.0) return null
    val metresPerPixel = 78_271.52 * cos(Math.toRadians(shape[step.beginIndex].lat)) / 2.0.pow(zoom)
    val before = (105 * metresPerPixel).coerceIn(20.0, 60.0)
    val after = (78 * metresPerPixel).coerceIn(16.0, 45.0)
    val next = maneuvers.getOrNull(index + 1)?.let { cumulative.getOrNull(it.beginIndex) } ?: cumulative.last()
    // Leave space for the tip of the map-aligned symbol before a second turn or the destination.
    val end = minOf(center + after, next - 7 * metresPerPixel)
    if (end - center < maxOf(4.0, 7 * metresPerPixel)) return null
    val stripe = Geo.clip(shape, cumulative, maxOf(center - before, alongM), end)
    if (stripe.size < 2) return null
    // A short chord at the end follows curves and ignores tiny noisy final segments.
    val base = Geo.pointAt(shape, cumulative, maxOf(center, end - 4.0))
    if (Geo.distance(base, stripe.last()) < 0.5) return null
    return RouteDrawing.Turn(stripe, Geo.bearing(base, stripe.last()))
}
