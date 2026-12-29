package com.ridedeck.app.data

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class GeoPoint(val lat: Double, val lon: Double)

object Geo {
    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Decodes a Valhalla/Google-style encoded polyline with the given precision (Valhalla uses 6). */
    fun decodePolyline(encoded: String, precision: Int = 6): List<GeoPoint> {
        val factor = Math.pow(10.0, precision.toDouble())
        val out = ArrayList<GeoPoint>()
        var index = 0
        var lat = 0
        var lon = 0
        while (index < encoded.length) {
            var shift = 0
            var result = 0
            var b: Int
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            lat += if (result and 1 != 0) (result shr 1).inv() else result shr 1
            shift = 0
            result = 0
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            lon += if (result and 1 != 0) (result shr 1).inv() else result shr 1
            out.add(GeoPoint(lat / factor, lon / factor))
        }
        return out
    }

    /** The inverse of [decodePolyline]. */
    fun encodePolyline(points: List<GeoPoint>, precision: Int = 6): String {
        val factor = Math.pow(10.0, precision.toDouble())
        val out = StringBuilder()
        fun append(delta: Long) {
            var v = if (delta < 0) (delta shl 1).inv() else delta shl 1
            while (v >= 0x20) {
                out.append(((v and 0x1f or 0x20) + 63).toInt().toChar())
                v = v shr 5
            }
            out.append((v + 63).toInt().toChar())
        }
        var lat = 0L
        var lon = 0L
        points.forEach { p ->
            val nextLat = Math.round(p.lat * factor)
            val nextLon = Math.round(p.lon * factor)
            append(nextLat - lat)
            append(nextLon - lon)
            lat = nextLat
            lon = nextLon
        }
        return out.toString()
    }

    /** Equirectangular distance in metres — accurate enough over the short spans used for route matching. */
    fun distance(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon) * cos(Math.toRadians((a.lat + b.lat) / 2))
        return hypot(dLat, dLon) * EARTH_RADIUS_M
    }

    /** Result of projecting a point onto a segment: distance from the segment and the fraction along it (0..1). */
    data class Projection(val distanceM: Double, val fraction: Double)

    fun project(p: GeoPoint, a: GeoPoint, b: GeoPoint): Projection {
        val cosLat = cos(Math.toRadians(a.lat))
        val ax = 0.0
        val ay = 0.0
        val bx = Math.toRadians(b.lon - a.lon) * cosLat * EARTH_RADIUS_M
        val by = Math.toRadians(b.lat - a.lat) * EARTH_RADIUS_M
        val px = Math.toRadians(p.lon - a.lon) * cosLat * EARTH_RADIUS_M
        val py = Math.toRadians(p.lat - a.lat) * EARTH_RADIUS_M
        val len2 = bx * bx + by * by
        val t = if (len2 == 0.0) 0.0 else max(0.0, min(1.0, ((px - ax) * bx + (py - ay) * by) / len2))
        return Projection(hypot(px - t * bx, py - t * by), t)
    }

    /**
     * Splits [shape] at the matched position (segment [index], [fraction] along it) into the part
     * already ridden and the part still ahead; both include the split point so the two lines meet.
     */
    fun splitRoute(shape: List<GeoPoint>, index: Int, fraction: Double): Pair<List<GeoPoint>, List<GeoPoint>> {
        if (shape.size < 2) return shape to shape
        val i = index.coerceIn(0, shape.size - 2)
        val t = fraction.coerceIn(0.0, 1.0)
        val a = shape[i]
        val b = shape[i + 1]
        val at = GeoPoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
        return (shape.subList(0, i + 1) + at) to (listOf(at) + shape.subList(i + 1, shape.size))
    }

    /** Clip both legs in metres, even when the closest adjacent vertex is beyond the requested span. */
    fun slice(shape: List<GeoPoint>, cumulative: DoubleArray, center: Int, beforeM: Double, afterM: Double): List<GeoPoint> {
        if (shape.size < 2) return shape
        if (cumulative.size != shape.size) return emptyList()
        val at = cumulative[center.coerceIn(shape.indices)]
        return clip(shape, cumulative, at - beforeM.coerceAtLeast(0.0), at + afterM.coerceAtLeast(0.0))
    }

    /** Index at or immediately before a clamped distance on a non-empty cumulative distance table. */
    internal fun vertexAt(cumulative: DoubleArray, metres: Double): Int {
        val index = cumulative.binarySearch(metres)
        return if (index >= 0) index else (-index - 2).coerceAtLeast(0)
    }

    internal fun pointAt(shape: List<GeoPoint>, cumulative: DoubleArray, metres: Double): GeoPoint {
        val i = vertexAt(cumulative, metres)
        val a = shape[i]
        if (i == shape.lastIndex || metres <= cumulative[i]) return a
        val b = shape[i + 1]
        val t = (metres - cumulative[i]) / (cumulative[i + 1] - cumulative[i])
        return GeoPoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    internal fun clip(shape: List<GeoPoint>, cumulative: DoubleArray, fromM: Double, toM: Double): List<GeoPoint> {
        if (shape.isEmpty() || cumulative.size != shape.size || !fromM.isFinite() || !toM.isFinite() || toM < fromM) {
            return emptyList()
        }
        val out = arrayListOf(pointAt(shape, cumulative, fromM))
        var i = vertexAt(cumulative, fromM) + 1
        while (i < shape.size && cumulative[i] < toM) {
            if (shape[i] != out.last()) out += shape[i]
            i++
        }
        val end = pointAt(shape, cumulative, toM)
        if (end != out.last()) out += end
        return out
    }

    /** The point [metres] away from [p] along [bearingDeg] (flat-earth, fine for a few hundred metres). */
    fun offset(p: GeoPoint, bearingDeg: Double, metres: Double): GeoPoint {
        val rad = Math.toRadians(bearingDeg)
        val dLat = Math.toDegrees(metres * cos(rad) / EARTH_RADIUS_M)
        val dLon = Math.toDegrees(metres * sin(rad) / (EARTH_RADIUS_M * cos(Math.toRadians(p.lat))))
        return GeoPoint(p.lat + dLat, p.lon + dLon)
    }

    fun bearing(a: GeoPoint, b: GeoPoint): Double {
        val dLon = Math.toRadians(b.lon - a.lon)
        val y = kotlin.math.sin(dLon) * cos(Math.toRadians(b.lat))
        val x = cos(Math.toRadians(a.lat)) * kotlin.math.sin(Math.toRadians(b.lat)) -
            kotlin.math.sin(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }
}
