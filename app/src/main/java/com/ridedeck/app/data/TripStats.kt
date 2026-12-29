package com.ridedeck.app.data

data class TripPoint(val t: Long, val lat: Double, val lon: Double, val kmh: Int)

data class TripStats(val distanceM: Double, val movingMs: Long, val maxKmh: Int) {
    val avgKmh: Int
        get() = if (movingMs <= 0) 0 else (distanceM / (movingMs / 1000.0) * 3.6).let { Math.round(it).toInt() }
}

data class Trip(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long,
    val stats: TripStats,
) {
    val durationMs: Long get() = (endedAt - startedAt).coerceAtLeast(0)
}

object TripMath {
    /** Gaps longer than this (GPS lost, tunnel) do not add distance. */
    private const val MAX_GAP_MS = 30_000L

    /** Faster than this between two fixes is a GPS jump, not driving (about 250 km/h). */
    private const val MAX_PLAUSIBLE_MPS = 70.0

    private const val MOVING_KMH = 2

    fun compute(points: List<TripPoint>): TripStats {
        val totals = Accumulator()
        points.forEach(totals::add)
        return totals.stats
    }

    /** The recorder and saved history use exactly the same sample and gap rules. */
    internal class Accumulator {
        private var previous: TripPoint? = null
        private var distance = 0.0
        private var moving = 0L
        private var max = 0
        val stats: TripStats get() = TripStats(distance, moving, max)

        fun add(b: TripPoint) {
            val a = previous
            previous = b
            if (b.kmh > max) max = b.kmh
            if (a == null) return
            val dt = b.t - a.t
            if (dt <= 0 || dt > MAX_GAP_MS) return
            val d = Geo.distance(GeoPoint(a.lat, a.lon), GeoPoint(b.lat, b.lon))
            if (d / (dt / 1000.0) > MAX_PLAUSIBLE_MPS) return
            if (maxOf(a.kmh, b.kmh) >= MOVING_KMH) distance += d
            if (b.kmh >= MOVING_KMH) moving += dt
        }
    }
}

/** A snapshot of the active recording. It carries no coordinates or past trip information. */
data class LiveTripStats(val distanceM: Double, val elapsedMs: Long, val avgKmh: Int)
