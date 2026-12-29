package com.ridedeck.app

import com.ridedeck.app.data.*
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SpeedMemoryTest {
    private val zone = ZoneOffset.UTC
    private val now = Instant.parse("2026-12-29T08:00:00Z").toEpochMilli() // Tuesday
    private val start = GeoPoint(41.0, 29.0)

    private fun straightPoints(
        dayOffset: Int,
        startM: Double,
        endM: Double,
        speedMps: Double,
        minuteOffset: Int = 0,
        reverse: Boolean = false,
    ): List<TripPoint> {
        val dist = endM - startM
        val seconds = (dist / speedMps).toInt().coerceAtLeast(10)
        val baseT = now - dayOffset * 86_400_000L + minuteOffset * 60_000L
        return (0..seconds).map { s ->
            val frac = s.toDouble() / seconds
            val along = if (reverse) endM - dist * frac else startM + dist * frac
            val p = Geo.offset(start, 0.0, along)
            TripPoint(baseT + s * 1000L, p.lat, p.lon, (speedMps * 3.6).toInt())
        }
    }

    private fun routeOf(lengthM: Double, speedMps: Double = 20.0): Route {
        val shape = listOf(start, Geo.offset(start, 0.0, lengthM))
        return Route(shape, listOf(Maneuver(1, "", "", "", lengthM, 0)), lengthM, lengthM / speedMps)
    }

    private fun queryFrom(all: List<SpeedSample>) =
        { weekend: Boolean, slots: IntArray, minLat: Int, maxLat: Int, minLon: Int, maxLon: Int, minDay: Long ->
            val set = slots.toSet()
            all.filter {
                it.weekend == weekend && it.slot in set &&
                    it.cellLat in minLat..maxLat && it.cellLon in minLon..maxLon &&
                    it.dayEpoch >= minDay
            }
        }

    @Test fun extractsDirectionalCellSpeedsAndRejectsStandstillOrGaps() {
        val normal = SpeedMemory.extract(1L, straightPoints(7, 0.0, 1200.0, speedMps = 5.0), zone)
        assertTrue(normal.isNotEmpty())
        assertTrue(normal.all { it.speedMps in 4.2..5.8 && it.dir == 0 && !it.weekend && it.slot == 8 })

        val reverse = SpeedMemory.extract(2L, straightPoints(7, 0.0, 1200.0, speedMps = 5.0, reverse = true), zone)
        assertTrue(reverse.isNotEmpty())
        assertTrue(reverse.all { it.dir == 4 })

        val gapped = straightPoints(7, 0.0, 600.0, speedMps = 10.0).filterIndexed { i, _ -> i % 8 == 0 }
        assertTrue(SpeedMemory.extract(3L, gapped, zone).isEmpty())

        // Long standstill (>60 s) inside a cell must reset instead of recording a fake crawl.
        val parked = (0..90).map { s -> TripPoint(now - 7 * 86_400_000L + s * 1000L, start.lat, start.lon, 0) }
        assertTrue(SpeedMemory.extract(4L, parked, zone).isEmpty())
    }

    @Test fun estimatesFullRouteBeyond10KmAndShrinksSmoothlyAfterPassingJam() {
        // 15 km route; recurring jam sits at 11.0–12.4 km (beyond the old 10 km scan limit).
        val route = routeOf(15_000.0, speedMps = 20.0)
        val samples = listOf(7, 14, 21).flatMapIndexed { idx, days ->
            SpeedMemory.extract(idx + 1L, straightPoints(days, 11_000.0, 12_400.0, speedMps = 5.0), zone)
        }
        val profile = SpeedMemory.estimate(route, now, queryFrom(samples), zone)!!
        assertTrue("expected meaningful recurring delay, got ${profile.totalExtraS}", profile.totalExtraS in 150..260)
        assertEquals(3, profile.matchedDays)
        assertEquals(profile.totalExtraS.toDouble(), profile.remainingExtraS(0.0), 1.0)
        assertEquals(profile.totalExtraS.toDouble(), profile.remainingExtraS(10_000.0), 1.0)
        assertTrue(profile.remainingExtraS(11_700.0) in 40.0..(profile.totalExtraS - 40.0))
        assertEquals(0.0, profile.remainingExtraS(13_000.0), 0.1)
    }

    @Test fun resistsSingleOutlierAndRequiresSameDirectionDayTypeAndHourWindow() {
        val route = routeOf(2_000.0, speedMps = 20.0)
        // One slow day + two fast days must produce zero delay.
        val oneSlow = SpeedMemory.extract(1L, straightPoints(7, 200.0, 1800.0, speedMps = 5.0), zone) +
            SpeedMemory.extract(2L, straightPoints(14, 200.0, 1800.0, speedMps = 20.0), zone) +
            SpeedMemory.extract(3L, straightPoints(21, 200.0, 1800.0, speedMps = 20.0), zone)
        assertEquals(0, SpeedMemory.estimate(route, now, queryFrom(oneSlow), zone)!!.totalExtraS)

        // Two matching days + wrong direction + weekend + 3h off + today -> insufficient (<3 valid days).
        val mismatched = SpeedMemory.extract(1L, straightPoints(7, 200.0, 1800.0, speedMps = 5.0), zone) +
            SpeedMemory.extract(2L, straightPoints(14, 200.0, 1800.0, speedMps = 5.0), zone) +
            SpeedMemory.extract(3L, straightPoints(21, 200.0, 1800.0, speedMps = 5.0, reverse = true), zone) +
            SpeedMemory.extract(4L, straightPoints(3, 200.0, 1800.0, speedMps = 5.0), zone) + // Saturday
            SpeedMemory.extract(5L, straightPoints(28, 200.0, 1800.0, speedMps = 5.0, minuteOffset = 180), zone) +
            SpeedMemory.extract(6L, straightPoints(0, 200.0, 1800.0, speedMps = 5.0), zone) // Today
        assertNull(SpeedMemory.estimate(route, now, queryFrom(mismatched), zone))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun recorderPersistsBackfillsAndDeletesSpeedMemoryWithTrips() = runTest {
        val memory = mutableListOf<SpeedSample>()
        val rows = linkedMapOf<Long, Trip>()
        val pts = linkedMapOf<Long, MutableList<TripPoint>>()
        var nextId = 0L
        val store = object : TripStorage {
            override fun startTrip(startedAt: Long): Long = (++nextId).also {
                rows[it] = Trip(it, startedAt, 0, TripStats(0.0, 0, 0))
                pts[it] = mutableListOf()
            }
            override fun addPoint(tripId: Long, p: TripPoint) { pts.getValue(tripId).add(p) }
            override fun finishTrip(tripId: Long, endedAt: Long, stats: TripStats) {
                rows[tripId] = rows.getValue(tripId).copy(endedAt = endedAt, stats = stats)
            }
            override fun trips() = rows.values.filter { it.endedAt > 0 }
            override fun points(tripId: Long) = pts[tripId]?.toList().orEmpty()
            override fun unfinishedIds() = rows.values.filter { it.endedAt == 0L }.map { it.id }
            override fun lastPointTime(tripId: Long) = points(tripId).lastOrNull()?.t ?: 0
            override fun delete(tripId: Long) {
                rows.remove(tripId); pts.remove(tripId); memory.removeAll { it.tripId == tripId }
            }
            override fun deleteAll() { rows.clear(); pts.clear(); memory.clear() }
            override fun saveSpeedSamples(samples: List<SpeedSample>) { memory.addAll(samples) }
            override fun speedSamples(
                weekend: Boolean, slots: IntArray, minLat: Int, maxLat: Int, minLon: Int, maxLon: Int, minDayEpoch: Long
            ) = queryFrom(memory)(weekend, slots, minLat, maxLat, minLon, maxLon, minDayEpoch)
            override fun hasSpeedMemory() = memory.isNotEmpty()
        }

        // Pre-existing finished trip before upgrade triggers automatic backfill on startup.
        val existingTrack = straightPoints(1, 0.0, 800.0, speedMps = 8.0)
        rows[99L] = Trip(99L, existingTrack.first().t, existingTrack.last().t, TripStats(800.0, 100_000L, 30))
        pts[99L] = existingTrack.toMutableList()

        val loc = MutableStateFlow(LocationState())
        val enabled = MutableStateFlow(true)
        val recorder = TripRecorder(store, backgroundScope, loc, enabled, StandardTestDispatcher(testScheduler))
        runCurrent()
        assertTrue("existing trips must be backfilled into speed memory", memory.any { it.tripId == 99L })

        assertTrue(recorder.delete(99L))
        assertTrue("deleting a trip must remove its speed memory", memory.none { it.tripId == 99L })
    }
}
