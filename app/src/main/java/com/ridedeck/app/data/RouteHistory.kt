package com.ridedeck.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One representative 500 m stretch. No points or trip identifiers leave this calculation. */
internal data class RouteHistory(val startM: Int, val days: Int, val extraS: Int)

/** Compare the next 10 km with recent trips on the device, only at the driver's request. */
internal suspend fun compareRouteHistory(
    route: Route,
    records: List<Trip>,
    readPoints: (Long) -> List<TripPoint>,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): RouteHistory? {
    if (!route.isUsable()) return null
    val sections = (route.cumulative.last() / 500).toInt().coerceAtMost(20)
    if (sections == 0) return null
    val gates = List(sections * 4 + 1) { Geo.pointAt(route.shape, route.cumulative, it * 125.0) }
    val times = List(sections + 1) { route.remainingTimeS(it * 500.0) }
    val samples = List(sections) { mutableMapOf<LocalDate, Int>() }
    fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
    val today = local(nowMs).toLocalDate()

    val trips = records.asSequence().filter {
        it.endedAt < nowMs && nowMs - it.startedAt in 1..42L * 86_400_000 &&
            it.durationMs in 1..7_200_000L && it.stats.distanceM >= 500
    }.take(24)
    for (trip in trips) {
        currentCoroutineContext().ensureActive()
        val points = readPoints(trip.id)
        // Require five successive crossings in order. A gap, detour or reversal breaks the chain.
        val hits = LongArray(gates.size)
        var last = -1
        var previous: TripPoint? = null
        var lastHit = 0L
        var distanceSinceGate = 0.0
        for (point in points) {
            val here = GeoPoint(point.lat, point.lon)
            val prev = previous
            previous = point
            if (prev != null) {
                val step = Geo.distance(GeoPoint(prev.lat, prev.lon), here)
                distanceSinceGate += step
                if (point.t - prev.t !in 1..5_000L || step > 100 || distanceSinceGate > 220 ||
                    point.t - lastHit > 120_000L) last = -1
            }
            val gate = gates.indexOfFirst {
                abs(it.lat - here.lat) < 0.0002 && Geo.distance(here, it) <= 18
            }
            if (gate < 0 || gate == last) continue
            if (gate != last + 1 || last < 0) hits.fill(0)
            last = gate
            hits[gate] = point.t
            lastHit = point.t
            distanceSinceGate = 0.0
            if (gate == 0 || gate % 4 != 0 || hits[gate - 4] == 0L) continue
            val section = gate / 4 - 1
            val entered = hits[gate - 4]
            val date = local(entered)
            val expected = local(nowMs + ((times.first() - times[section]) * 1000).toLong())
            val minutes = abs(date.toLocalTime().toSecondOfDay() - expected.toLocalTime().toSecondOfDay()) / 60
            if (date.toLocalDate() == today || (date.dayOfWeek.value >= 6) != (expected.dayOfWeek.value >= 6) ||
                minOf(minutes, 1440 - minutes) > 60) continue
            val seconds = ((point.t - entered) / 1000).toInt()
            if (seconds in 10..360) samples[section].putIfAbsent(date.toLocalDate(), seconds)
        }
    }

    return samples.mapIndexedNotNull { i, byDay ->
        if (byDay.size < 3) return@mapIndexedNotNull null
        val plan = times[i] - times[i + 1]
        if (plan <= 0) return@mapIndexedNotNull null
        val sorted = byDay.values.sorted()
        // Lower median: a majority of days must show the delay, even with an even sample count.
        val typical = sorted[(sorted.size - 1) / 2]
        RouteHistory(i * 500, sorted.size, (typical - plan).toInt().coerceAtLeast(0))
    }.maxByOrNull { it.extraS }
}
