package com.ridedeck.app.data

import android.util.Log
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Road attributes between two distances from the start of the route. */
data class RoadStretch(
    val fromM: Double,
    val toM: Double,
    /** Posted limit in OpenStreetMap; null when it is not mapped. */
    val limitKmh: Int? = null,
    val tunnel: Boolean = false,
    val toll: Boolean = false,
)

/** A bend worth slowing down for; [comfortKmh] comes from its radius, it is not a posted limit. */
data class SharpCurve(val fromM: Double, val toM: Double, val comfortKmh: Int, val right: Boolean = true)

/** Everything known in advance about the road under one route. */
class RoadProfile(raw: List<RoadStretch>) {
    val stretches: List<RoadStretch> = raw

    /** Runs of one posted limit, in order; unmapped gaps are left out. */
    val limits: List<RoadStretch> = runs(raw.filter { it.limitKmh != null }) { a, b -> a.limitKmh == b.limitKmh && b.fromM - a.toM < LIMIT_GAP_M }
    val tunnels: List<RoadStretch> = runs(raw.filter { it.tunnel }) { a, b -> b.fromM - a.toM < TUNNEL_GAP_M }.filter { it.toM - it.fromM >= TUNNEL_MIN_M }
    val tolls: List<RoadStretch> = runs(raw.filter { it.toll }) { a, b -> b.fromM - a.toM < TOLL_GAP_M }

    fun limitAt(m: Double): Int? = limits.firstOrNull { m >= it.fromM && m < it.toM }?.limitKmh

    private fun runs(items: List<RoadStretch>, same: (RoadStretch, RoadStretch) -> Boolean): List<RoadStretch> {
        val out = ArrayList<RoadStretch>()
        items.forEach { s ->
            val last = out.lastOrNull()
            if (last != null && same(last, s)) out[out.lastIndex] = last.copy(toM = s.toM) else out += s
        }
        return out
    }

    private companion object {
        const val LIMIT_GAP_M = 60.0
        const val TUNNEL_GAP_M = 40.0
        const val TUNNEL_MIN_M = 100.0
        /** Toll motorways are mapped in pieces around interchanges; one motorway is announced once. */
        const val TOLL_GAP_M = 3_000.0
    }
}

interface RoadProfileSource {
    suspend fun profile(route: Route): Result<RoadProfile>
}

/** Reads the attributes of every road under a route with one request per leg, instead of asking again every few seconds. */
class RoadProfileRepository(private val http: ServiceHttp = ProviderHttp) : RoadProfileSource {
    override suspend fun profile(route: Route): Result<RoadProfile> = withContext(Dispatchers.IO) {
        try {
            // A stop can turn the vehicle around, which an exact edge walk cannot follow: each leg is walked on its own.
            val bounds = (listOf(0) + route.stopIndices + route.shape.lastIndex).distinct()
            val stretches = bounds.zipWithNext().flatMap { (from, to) ->
                val reply = http.postJson(
                    "https://valhalla1.openstreetmap.de/trace_attributes",
                    requestBody(route.shape.subList(from, to + 1)).toString(),
                    readMs = 20_000,
                    headers = VALHALLA_HEADERS,
                )
                parse(reply, route, from, to)
            }
            Result.success(RoadProfile(stretches))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("RideDeck", "road profile lookup failed (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    companion object {
        internal fun requestBody(leg: List<GeoPoint>): JSONObject = JSONObject()
            .put("encoded_polyline", Geo.encodePolyline(leg))
            .put("costing", VehicleProfile.AUTO.config.costing)
            .put("shape_match", "edge_walk")
            .put("filters", JSONObject().put("action", "include").put("attributes", JSONArray(
                listOf("edge.begin_shape_index", "edge.end_shape_index", "edge.speed_limit", "edge.tunnel", "edge.toll"),
            )))

        /** Edges to distances along [route]; a reply that does not cover exactly this leg is refused, not guessed at. */
        internal fun parse(reply: String, route: Route, from: Int, to: Int): List<RoadStretch> {
            val edges = JSONObject(reply).getJSONArray("edges")
            var expected = 0
            val out = (0 until edges.length()).map { i ->
                val e = edges.getJSONObject(i)
                val begin = e.getInt("begin_shape_index")
                val end = e.getInt("end_shape_index")
                require(begin == expected && end >= begin && from + end <= to) { "edges do not follow the route" }
                expected = end
                RoadStretch(
                    fromM = route.cumulative[from + begin],
                    toM = route.cumulative[from + end],
                    limitKmh = e.optInt("speed_limit", -1).takeIf { it in 5..200 },
                    tunnel = e.optBoolean("tunnel"),
                    toll = e.optBoolean("toll"),
                )
            }
            require(from + expected == to) { "edges end before the route" }
            return out
        }
    }
}

/**
 * Finds bends from the route line alone, so it works without any server data. Turns the driver is already told about
 * (manoeuvres, roundabouts) are left out.
 */
object RoadCurves {
    fun find(route: Route): List<SharpCurve> {
        val total = route.cumulative.last()
        val n = (total / STEP_M).toInt() + 1
        if (n < 2 * ARM + 1) return emptyList()
        val points = resample(route, n)
        val out = ArrayList<SharpCurve>()
        var j = ARM
        while (j < n - ARM) {
            val first = turn(points, j)
            if (first == null) { j++; continue }
            var end = j
            var radius = first.radiusM
            var angle = 0.0
            // One bend turns one way: an S is two bends, and a kink in the mapping cancels out instead of adding up.
            var here: Turn = first
            while (true) {
                radius = minOf(radius, here.radiusM)
                angle += abs(here.stepDeg)
                val next = if (end + 1 < n - ARM) turn(points, end + 1) else null
                if (next == null || (next.stepDeg > 0) != (first.stepDeg > 0)) break
                here = next
                end++
            }
            if (angle >= MIN_ANGLE_DEG) {
                val comfort = (sqrt(LATERAL_MPS2 * radius) * 3.6).toInt()
                out += SharpCurve(j * STEP_M, end * STEP_M, comfort, right = first.stepDeg > 0)
            }
            j = end + 1
        }
        val announced = announced(route)
        return out.filter { c -> announced.none { c.toM >= it.start && c.fromM <= it.endInclusive } }
    }

    private class Turn(val radiusM: Double, val stepDeg: Double)

    /** The bend at sample [j], or null when the road is straight enough there. */
    private fun turn(p: List<GeoPoint>, j: Int): Turn? {
        val a = p[j - ARM]
        val b = p[j]
        val c = p[j + ARM]
        val change = signedAngle(Geo.bearing(a, b), Geo.bearing(b, c))
        val chord = Geo.distance(a, c)
        val sine = kotlin.math.sin(Math.toRadians(abs(change)))
        if (sine < 1e-6 && abs(change) < 90) return null
        // Circumscribed circle of three points: chord / (2 sin(angle at the middle point)).
        val radius = if (abs(change) >= 90) chord / 2 else chord / (2 * sine)
        // The heading change spans ARM steps on each side; per step it adds up to the whole bend.
        return if (radius < MAX_RADIUS_M) Turn(radius.coerceAtLeast(5.0), change / ARM) else null
    }

    private fun signedAngle(from: Double, to: Double): Double = ((to - from + 540) % 360) - 180

    private fun resample(route: Route, n: Int): List<GeoPoint> {
        val c = route.cumulative
        var i = 0
        return List(n) { k ->
            val m = k * STEP_M
            while (i < c.size - 2 && c[i + 1] < m) i++
            val seg = c[i + 1] - c[i]
            val f = if (seg <= 0.0) 0.0 else ((m - c[i]) / seg).coerceIn(0.0, 1.0)
            val a = route.shape[i]
            val b = route.shape[i + 1]
            GeoPoint(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
        }
    }

    private fun announced(route: Route): List<ClosedFloatingPointRange<Double>> {
        val at = route.maneuvers.map { route.cumulative[it.beginIndex] }
        return route.maneuvers.mapIndexedNotNull { i, m ->
            when (m.type) {
                in GOING_STRAIGHT -> null
                // From entering the roundabout to leaving it.
                26 -> (at[i] - NEAR_TURN_M)..((at.getOrNull(i + 1) ?: at[i]) + NEAR_TURN_M)
                else -> (at[i] - NEAR_TURN_M)..(at[i] + NEAR_TURN_M)
            }
        }
    }

    private const val STEP_M = 10.0
    /** Samples on each side of the measured point (30 m), long enough to ignore a badly placed map node. */
    private const val ARM = 3
    private const val MAX_RADIUS_M = 150.0
    private const val MIN_ANGLE_DEG = 30.0
    /** About 0.3 g sideways: brisk but comfortable for a car. */
    private const val LATERAL_MPS2 = 3.0
    private const val NEAR_TURN_M = 60.0
    /** Valhalla types "becomes", "continue" and "stay straight": nothing warns the driver of a bend there. */
    private val GOING_STRAIGHT = setOf(7, 8, 22)
}
