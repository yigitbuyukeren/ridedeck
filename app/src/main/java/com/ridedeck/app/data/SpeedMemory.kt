package com.ridedeck.app.data

import java.time.Instant
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.min

/** One learned road-cell speed observation for a single calendar day. Stays strictly on device. */
data class SpeedSample(
    val cellLat: Int,
    val cellLon: Int,
    val dir: Int,
    val weekend: Boolean,
    val slot: Int,
    val dayEpoch: Long,
    val tripId: Long,
    val speedMps: Double,
)

/**
 * Learned recurring delay along a route from the driver's own past trips.
 * [cumulativeExtraS] has one entry per [stepM] boundary along the route, so remaining extra time
 * decreases smoothly as congested stretches are passed.
 */
data class RouteSpeedProfile(
    val stepM: Double,
    val cumulativeExtraS: DoubleArray,
    val matchedDays: Int,
    val matchedSections: Int,
) {
    val totalExtraS: Int
        get() = cumulativeExtraS.lastOrNull()?.toInt()?.coerceAtLeast(0) ?: 0

    fun extraAt(metres: Double): Double {
        if (cumulativeExtraS.size < 2 || stepM <= 0.0 || !metres.isFinite()) return 0.0
        val clamped = metres.coerceIn(0.0, (cumulativeExtraS.size - 1) * stepM)
        val raw = clamped / stepM
        val idx = raw.toInt().coerceIn(0, cumulativeExtraS.size - 2)
        val frac = (raw - idx).coerceIn(0.0, 1.0)
        return cumulativeExtraS[idx] + (cumulativeExtraS[idx + 1] - cumulativeExtraS[idx]) * frac
    }

    fun remainingExtraS(travelledM: Double): Double =
        ((cumulativeExtraS.lastOrNull() ?: 0.0) - extraAt(travelledM)).coerceAtLeast(0.0)

    fun extraInSpanS(fromM: Double, toM: Double): Double =
        if (toM <= fromM) 0.0 else (extraAt(toM) - extraAt(fromM)).coerceAtLeast(0.0)
}

/**
 * Extracts per-cell road speeds from completed trips and estimates recurring delays along any route.
 * Requires at least [MIN_DAYS] distinct past days in the same direction, day type and ±1 hour window.
 */
internal object SpeedMemory {
    const val CELL_DEG = 0.002
    const val STEP_M = 200.0
    const val MAX_STEPS = 1000
    const val MIN_DAYS = 3
    const val RETENTION_DAYS = 90L
    const val MIN_REPORTABLE_EXTRA_S = 30
    private const val MIN_CELL_DIST_M = 80.0
    private const val MIN_CHORD_M = 60.0
    private const val MAX_DETOUR_RATIO = 1.5
    private const val MIN_CELL_ELAPSED_S = 4.0
    private const val MIN_SPEED_MPS = 1.0
    private const val MAX_SPEED_MPS = 40.0
    private const val MAX_POINT_GAP_MS = 5_000L
    private const val MAX_POINT_STEP_M = 100.0
    private const val MAX_STANDSTILL_MS = 60_000L
    private const val MAX_STRETCH_MULTIPLIER = 3.0
    private const val MAX_STRETCH_EXTRA_S = 180.0

    fun cellLat(lat: Double): Int = floor(lat / CELL_DEG).toInt()
    fun cellLon(lon: Double): Int = floor(lon / CELL_DEG).toInt()

    fun directionBucket(bearingDeg: Double): Int =
        (((bearingDeg % 360.0 + 360.0) % 360.0 + 22.5) / 45.0).toInt() % 8

    fun neighborSlots(slot: Int): IntArray =
        intArrayOf((slot + 23) % 24, slot, (slot + 1) % 24)

    private data class CellBucketKey(
        val cellLat: Int,
        val cellLon: Int,
        val dir: Int,
        val weekend: Boolean,
        val slot: Int,
        val dayEpoch: Long,
    )

    private data class LookupKey(
        val cellLat: Int,
        val cellLon: Int,
        val dir: Int,
        val weekend: Boolean,
    )

    /** Extract clean directional road-cell speeds from a recorded trip. */
    fun extract(
        tripId: Long,
        points: List<TripPoint>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<SpeedSample> {
        if (points.size < 2) return emptyList()
        val grouped = linkedMapOf<CellBucketKey, MutableList<Double>>()

        var curLat = Int.MIN_VALUE
        var curLon = Int.MIN_VALUE
        var firstPt: GeoPoint? = null
        var lastPt: GeoPoint? = null
        var entryMs = 0L
        var accDistM = 0.0
        var accMs = 0L
        var standstillMs = 0L

        fun resetCell() {
            curLat = Int.MIN_VALUE
            curLon = Int.MIN_VALUE
            firstPt = null
            lastPt = null
            entryMs = 0L
            accDistM = 0.0
            accMs = 0L
            standstillMs = 0L
        }

        fun flushCell() {
            val start = firstPt
            val end = lastPt
            if (start != null && end != null && accDistM >= MIN_CELL_DIST_M) {
                val chordM = Geo.distance(start, end)
                val elapsedS = accMs / 1000.0
                if (chordM >= MIN_CHORD_M && accDistM / chordM <= MAX_DETOUR_RATIO && elapsedS >= MIN_CELL_ELAPSED_S) {
                    val speedMps = accDistM / elapsedS
                    if (speedMps in MIN_SPEED_MPS..MAX_SPEED_MPS) {
                        val zoned = Instant.ofEpochMilli(entryMs).atZone(zone)
                        val key = CellBucketKey(
                            cellLat = curLat,
                            cellLon = curLon,
                            dir = directionBucket(Geo.bearing(start, end)),
                            weekend = zoned.dayOfWeek.value >= 6,
                            slot = zoned.hour,
                            dayEpoch = zoned.toLocalDate().toEpochDay(),
                        )
                        grouped.getOrPut(key) { mutableListOf() }.add(speedMps)
                    }
                }
            }
            resetCell()
        }

        var prev = points[0]
        var prevPt = GeoPoint(prev.lat, prev.lon)
        for (i in 1 until points.size) {
            val cur = points[i]
            val curPt = GeoPoint(cur.lat, cur.lon)
            val dt = cur.t - prev.t
            val stepM = Geo.distance(prevPt, curPt)

            if (dt !in 1..MAX_POINT_GAP_MS || stepM > MAX_POINT_STEP_M) {
                flushCell()
                prev = cur
                prevPt = curPt
                continue
            }

            val midLat = (prevPt.lat + curPt.lat) / 2.0
            val midLon = (prevPt.lon + curPt.lon) / 2.0
            val cLat = cellLat(midLat)
            val cLon = cellLon(midLon)

            if (cLat != curLat || cLon != curLon) {
                flushCell()
                curLat = cLat
                curLon = cLon
                firstPt = prevPt
                entryMs = prev.t
            }

            if (stepM < 0.8 && cur.kmh < 2) {
                standstillMs += dt
                if (standstillMs > MAX_STANDSTILL_MS) {
                    resetCell()
                    prev = cur
                    prevPt = curPt
                    continue
                }
            } else {
                standstillMs = 0L
            }

            accDistM += stepM
            accMs += dt
            lastPt = curPt
            prev = cur
            prevPt = curPt
        }
        flushCell()

        return grouped.map { (key, speeds) ->
            val sorted = speeds.sorted()
            val median = sorted[sorted.size / 2]
            SpeedSample(
                cellLat = key.cellLat,
                cellLon = key.cellLon,
                dir = key.dir,
                weekend = key.weekend,
                slot = key.slot,
                dayEpoch = key.dayEpoch,
                tripId = tripId,
                speedMps = median,
            )
        }
    }

    /**
     * Estimate recurring personal traffic delays along the full [route].
     * [query] fetches persisted [SpeedSample]s matching a weekend flag, hour slots, bounding box and cutoff day.
     */
    fun estimate(
        route: Route,
        nowMs: Long,
        query: (weekend: Boolean, slots: IntArray, minLat: Int, maxLat: Int, minLon: Int, maxLon: Int, minDayEpoch: Long) -> List<SpeedSample>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): RouteSpeedProfile? {
        if (!route.isUsable() || route.distanceM < STEP_M) return null
        val steps = (route.distanceM / STEP_M).toInt().coerceIn(1, MAX_STEPS)
        val todayEpoch = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toEpochDay()
        val minDayEpoch = todayEpoch - RETENTION_DAYS

        var minLat = Int.MAX_VALUE
        var maxLat = Int.MIN_VALUE
        var minLon = Int.MAX_VALUE
        var maxLon = Int.MIN_VALUE
        val slotsByWeekend = linkedMapOf<Boolean, MutableSet<Int>>()

        val stretchStartM = DoubleArray(steps)
        val stretchEndM = DoubleArray(steps)
        val stretchMidLat = IntArray(steps)
        val stretchMidLon = IntArray(steps)
        val stretchDir = IntArray(steps)
        val stretchWeekend = BooleanArray(steps)
        val stretchSlot = IntArray(steps)
        val stretchPlanS = DoubleArray(steps)

        for (i in 0 until steps) {
            val sM = i * STEP_M
            val eM = min((i + 1) * STEP_M, route.distanceM)
            stretchStartM[i] = sM
            stretchEndM[i] = eM
            val pStart = Geo.pointAt(route.shape, route.cumulative, sM)
            val pEnd = Geo.pointAt(route.shape, route.cumulative, eM)
            val pMid = Geo.pointAt(route.shape, route.cumulative, (sM + eM) / 2.0)
            val cLat = cellLat(pMid.lat)
            val cLon = cellLon(pMid.lon)
            stretchMidLat[i] = cLat
            stretchMidLon[i] = cLon
            if (cLat < minLat) minLat = cLat
            if (cLat > maxLat) maxLat = cLat
            if (cLon < minLon) minLon = cLon
            if (cLon > maxLon) maxLon = cLon
            stretchDir[i] = if (Geo.distance(pStart, pEnd) >= 20.0) directionBucket(Geo.bearing(pStart, pEnd)) else -1
            val remStart = route.remainingTimeS(sM)
            val remEnd = route.remainingTimeS(eM)
            stretchPlanS[i] = (remStart - remEnd).coerceAtLeast(0.0)
            val arrivalMs = nowMs + ((route.durationS - remStart).coerceAtLeast(0.0) * 1000.0).toLong()
            val zoned = Instant.ofEpochMilli(arrivalMs).atZone(zone)
            val wk = zoned.dayOfWeek.value >= 6
            val sl = zoned.hour
            stretchWeekend[i] = wk
            stretchSlot[i] = sl
            val slotSet = slotsByWeekend.getOrPut(wk) { linkedSetOf() }
            for (n in neighborSlots(sl)) slotSet.add(n)
        }

        val indexed = HashMap<LookupKey, MutableList<SpeedSample>>()
        for ((wk, slotSet) in slotsByWeekend) {
            val fetched = query(wk, slotSet.toIntArray(), minLat, maxLat, minLon, maxLon, minDayEpoch)
            for (s in fetched) {
                if (s.dayEpoch == todayEpoch || s.dayEpoch < minDayEpoch) continue
                indexed.getOrPut(LookupKey(s.cellLat, s.cellLon, s.dir, s.weekend)) { mutableListOf() }.add(s)
            }
        }
        if (indexed.isEmpty()) return null

        val cumulativeExtra = DoubleArray(steps + 1)
        var maxMatchedDays = 0
        var matchedSections = 0

        for (i in 0 until steps) {
            var stretchExtra = 0.0
            val dir = stretchDir[i]
            val planS = stretchPlanS[i]
            val lenM = stretchEndM[i] - stretchStartM[i]
            if (dir >= 0 && planS > 0.0 && lenM > 0.0) {
                val candidates = indexed[LookupKey(stretchMidLat[i], stretchMidLon[i], dir, stretchWeekend[i])]
                if (candidates != null) {
                    val slot = stretchSlot[i]
                    val prevSlot = (slot + 23) % 24
                    val nextSlot = (slot + 1) % 24
                    val byDay = HashMap<Long, MutableList<Double>>()
                    for (c in candidates) {
                        if (c.slot == slot || c.slot == prevSlot || c.slot == nextSlot) {
                            byDay.getOrPut(c.dayEpoch) { mutableListOf() }.add(c.speedMps)
                        }
                    }
                    if (byDay.size >= MIN_DAYS) {
                        matchedSections++
                        if (byDay.size > maxMatchedDays) maxMatchedDays = byDay.size
                        // Per-day median, then upper median across days so a majority of days must be slow.
                        val daySpeeds = byDay.values.map { speeds ->
                            val s = speeds.sorted()
                            s[s.size / 2]
                        }.sorted()
                        val typicalMps = daySpeeds[daySpeeds.size / 2]
                        if (typicalMps > 0.0) {
                            val histS = lenM / typicalMps
                            stretchExtra = (histS - planS).coerceIn(0.0, min(planS * MAX_STRETCH_MULTIPLIER, MAX_STRETCH_EXTRA_S))
                        }
                    }
                }
            }
            cumulativeExtra[i + 1] = cumulativeExtra[i] + stretchExtra
        }

        if (matchedSections == 0) return null
        return RouteSpeedProfile(STEP_M, cumulativeExtra, maxMatchedDays, matchedSections)
    }
}
