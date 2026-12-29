package com.ridedeck.app

import com.ridedeck.app.data.*
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteHistoryTest {
    private val now = Instant.parse("2026-12-29T08:00:00Z").toEpochMilli()
    private val start = GeoPoint(41.0, 29.0)
    private val route = Route(listOf(start, Geo.offset(start, 0.0, 1100.0)),
        listOf(Maneuver(1, "", "", "", 1100.0, 0)), 1100.0, 110.0)

    private fun drive(days: Int, minutes: Int = 0, seconds: Int = 150): List<TripPoint> =
        (0..seconds).map { s ->
            val p = Geo.offset(start, 0.0, 500.0 + 500.0 * s / seconds)
            TripPoint(now - days * 86_400_000L + minutes * 60_000L + s * 1000L, p.lat, p.lon, 12)
        }

    private fun compare(vararg tracks: List<TripPoint>) = runBlocking {
        val trips = tracks.mapIndexed { i, track ->
            Trip(i.toLong(), track.first().t, track.last().t, TripStats(500.0, 100000L, 40))
        }
        compareRouteHistory(route, trips, { tracks[it.toInt()] }, now, ZoneOffset.UTC)
    }

    @Test fun reportsTheMatchedStretchAndResistsOneOutlier() {
        val result = compare(drive(7), drive(14), drive(21, seconds = 50))!!
        assertEquals(500, result.startM)
        assertEquals(3, result.days)
        assertEquals(95, result.extraS)
    }

    @Test fun weekdayTimeDirectionAndContinuityMustAllMatch() {
        val a = drive(7)
        val b = drive(14)
        val reverse = drive(21).let { track -> track.mapIndexed { i, p -> p.copy(lat = track[track.lastIndex - i].lat) } }
        assertNull(compare(a, b, reverse, drive(3), drive(21, minutes = 90), drive(7), drive(49), drive(0)))
        assertNull(compare(a, b, drive(21).filterIndexed { i, _ -> i !in 52..66 }))
    }

    @Test fun noDelayWhenOnlyOneDayWasSlow() {
        assertEquals(0, compare(drive(7), drive(14, seconds = 50), drive(21, seconds = 50))!!.extraS)
    }
}
