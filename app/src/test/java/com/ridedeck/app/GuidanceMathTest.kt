package com.ridedeck.app

import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.PromptSchedule
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteMatcher
import com.ridedeck.app.data.RouteStartBlock
import com.ridedeck.app.data.RouteStartGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidanceMathTest {
    @Test
    fun promptDistancesGrowWithSpeedWithinBounds() {
        assertEquals(100.0, PromptSchedule.nearM(2.0), 0.01)
        assertEquals(450.0, PromptSchedule.nearM(50.0), 0.01)
        assertTrue(PromptSchedule.nearM(30.0) / 30.0 > 10.0) // at least ~10 s on a motorway
        assertEquals(400.0, PromptSchedule.alertM(5.0), 0.01)
        assertEquals(2000.0, PromptSchedule.alertM(50.0), 0.01)
    }

    @Test
    fun farAlertSkippedWhenItWouldBumpIntoTheInstruction() {
        assertFalse(PromptSchedule.alertWorthIt(180.0, 14.0))
        assertTrue(PromptSchedule.alertWorthIt(500.0, 14.0))
    }

    // Two parallel roads 30 m apart running north (a flyover above an avenue), the route on the east one.
    private val east = (0..10).map { GeoPoint(41.0 + it * 0.0009, 29.00036) }

    @Test
    fun headingBreaksTieOnParallelRoadsGoingTheOtherWay() {
        // A reversed shape: the driver heads north but the nearest-by-distance segment runs south.
        val shape = listOf(GeoPoint(41.0, 29.0), GeoPoint(41.003, 29.0), GeoPoint(41.003, 29.00005), GeoPoint(41.0, 29.00005))
        val p = GeoPoint(41.0015, 29.00003) // between the up leg and the down leg, nearer to the down leg
        val withHeading = RouteMatcher.match(shape, p, 0, 10, bearing = 0.0, speedMps = 10.0)
        val without = RouteMatcher.match(shape, p, 0, 10, bearing = null, speedMps = 10.0)
        assertEquals(0, withHeading.index)
        assertEquals(2, without.index)
    }

    @Test
    fun headingIgnoredWhenSlow() {
        val shape = listOf(GeoPoint(41.0, 29.0), GeoPoint(41.003, 29.0), GeoPoint(41.003, 29.00005), GeoPoint(41.0, 29.00005))
        val p = GeoPoint(41.0015, 29.00003)
        assertEquals(2, RouteMatcher.match(shape, p, 0, 10, bearing = 0.0, speedMps = 1.0).index)
    }

    @Test
    fun matchAllowsASmallStepBack() {
        val m = RouteMatcher.match(east, GeoPoint(41.0 + 4.5 * 0.0009, 29.00036), from = 6, window = 10, bearing = null, speedMps = 0.0)
        assertEquals(4, m.index)
    }

    @Test
    fun matchWindowGrowsWithTheGapAndCoversTheWholeRouteAfterALongOne() {
        // 300 segments of 10 m.
        val cumulative = DoubleArray(301) { it * 10.0 }
        assertEquals(80, RouteMatcher.windowSegments(cumulative, 0, 0.0, 15.0, 80))
        assertEquals(80, RouteMatcher.windowSegments(cumulative, 0, 1.0, 15.0, 80))
        // 20 s at 15 m/s = 300 m, ×1.5 = 450 m = 45 segments: still the minimum.
        assertEquals(80, RouteMatcher.windowSegments(cumulative, 0, 20.0, 15.0, 80))
        // 25 s at 25 m/s = 625 m, ×1.5 ≈ 940 m = 94 segments.
        assertEquals(94, RouteMatcher.windowSegments(cumulative, 0, 25.0, 25.0, 80))
        assertEquals(cumulative.size, RouteMatcher.windowSegments(cumulative, 0, 60.0, 15.0, 80))
    }

    @Test
    fun etaFollowsTheRiddenSpeedAfterAMinuteAndFreezesAtStops() {
        val eta = com.ridedeck.app.data.EtaEstimator()
        var t = 0L
        var travelled = 0.0
        fun fix(speed: Double): Int {
            t += 1000
            travelled += speed
            return eta.adjustment(t, speed, travelled, 600 - travelled / 16.66)
        }
        repeat(60) { assertEquals(0, fix(8.33)) }
        repeat(29) { fix(8.33) }
        val slow = fix(8.33)
        assertTrue(slow in 149..151)
        repeat(120) { assertEquals(slow, fix(0.0)) }
        repeat(180) { assertEquals(0, fix(16.66)) }
    }

    @Test fun delayIsLocalEvenOnALongTripAndDropsAfterAGap() {
        val eta = com.ridedeck.app.data.EtaEstimator()
        fun fix(s: Int) = eta.adjustment(s * 1000L, 2.0, s * 2.0, 7200 - s * 0.2)
        repeat(60) { fix(it + 1) }
        assertEquals(180, fix(61))
        assertEquals(0, fix(80))
        assertEquals(0, fix(79))
    }

    @Test fun slowStreetBeforeMotorwayAndIsolatedRedLightDoNotImplyDelay() {
        val eta = com.ridedeck.app.data.EtaEstimator()
        // The remaining route is fast, but this 5 m/s approach is exactly on schedule.
        for (s in 1..100) assertEquals(0, eta.adjustment(s * 1000L, 5.0, s * 5.0, 600.0 - s))
        for (s in 101..160) assertEquals(0, eta.adjustment(s * 1000L, 0.0, 500.0, 500.0))
    }

    @Test
    fun offRouteLimitWidensWithSpeedAndPoorFix() {
        assertEquals(45.0, RouteMatcher.offRouteM(5.0, 5), 0.01)
        assertEquals(90.0, RouteMatcher.offRouteM(30.0, 5), 0.01)
        assertEquals(80.0, RouteMatcher.offRouteM(5.0, 40), 0.01)
        assertEquals(150.0, RouteMatcher.offRouteM(80.0, null), 0.01)
        assertEquals(3, RouteMatcher.offRouteFixes(25.0))
        assertEquals(4, RouteMatcher.offRouteFixes(10.0))
    }

    @Test
    fun remainingTimeUsesManeuverTimes() {
        val shape = (0..20).map { GeoPoint(41.0 + it * 0.0009, 29.0) }
        val ms = listOf(
            Maneuver(1, "", "", "", 1000.0, 0, timeS = 200.0),   // 1 km in 200 s (slow town)
            Maneuver(10, "", "", "", 1000.0, 10, timeS = 50.0),  // 1 km in 50 s (motorway)
            Maneuver(4, "", "", "", 0.0, 20),
        )
        val r = Route(shape, ms, 2000.0, 250.0)
        val half = r.cumulative[5]
        assertEquals(100.0 + 50.0, r.remainingTimeS(half), 3.0)
        assertEquals(25.0, r.remainingTimeS(r.cumulative[15]), 3.0)
        // Without manoeuvre times it falls back to the proportional estimate.
        val flat = Route(shape, ms.map { it.copy(timeS = 0.0) }, 2000.0, 250.0)
        assertEquals(125.0, flat.remainingTimeS(r.cumulative[10]), 3.0)
    }

    @Test
    fun routeStartGuardAcceptsOnlyTheFirstStretchOfTheRoute() {
        val shape = (0..20).map { GeoPoint(41.0 + it * 0.0009, 29.0) } // ~100 m segments, 2 km
        val route = Route(shape, listOf(Maneuver(1, "", "", "", 2000.0, 0)), 2000.0, 200.0)

        assertEquals(RouteStartBlock.NONE, RouteStartGuard.evaluate(route, shape[0], speedMps = 0.0, accuracyM = 5))
        assertEquals(RouteStartBlock.NONE, RouteStartGuard.evaluate(route, shape[1], speedMps = 5.0, accuracyM = 5))
        // A driver who rolled a few hundred metres along the same preview route may start there.
        val onRoute = RouteStartGuard.check(route, shape[3], speedMps = 5.0, accuracyM = 5)
        assertEquals(RouteStartBlock.NONE, onRoute.block)
        assertEquals(2, onRoute.startIndex) // at the shared vertex, the segment ending there is matched
        // Past the first 500 m the route ahead is no longer a sane start for this preview.
        assertEquals(RouteStartBlock.OFF_START, RouteStartGuard.evaluate(route, shape[6], speedMps = 5.0, accuracyM = 5))
        // A driver parked just off the snapped road at the route origin can still start: the gap is
        // the provider's snap distance, not a stale preview. 50 m east is beyond the 45 m off-route
        // distance but inside the origin snap allowance.
        assertEquals(
            RouteStartBlock.NONE,
            RouteStartGuard.evaluate(route, GeoPoint(41.0, 29.0006), speedMps = 0.0, accuracyM = 5),
        )
        // 400 m beside the road at the very start is not a usable start either.
        assertEquals(
            RouteStartBlock.OFF_START,
            RouteStartGuard.evaluate(route, GeoPoint(41.0, 29.005), speedMps = 0.0, accuracyM = 5),
        )
    }
}

class GeoSliceTest {
    @Test
    fun sliceCoversMetresAroundThePoint() {
        val shape = (0..20).map { GeoPoint(41.0 + it * 0.0009, 29.0) } // ~100 m apart
        val c = Route(shape, emptyList(), 1.0, 1.0).cumulative
        val part = Geo.slice(shape, c, 10, 150.0, 120.0)
        assertEquals(shape.subList(9, 12), part.drop(1).dropLast(1))
        assertEquals(150.0, Geo.distance(shape[10], part.first()), 0.001)
        assertEquals(120.0, Geo.distance(shape[10], part.last()), 0.001)
        val short = Geo.slice(shape, c, 10, 5.0, 5.0)
        assertEquals(3, short.size)
        assertEquals(10.0, Geo.distance(short.first(), short.last()), 0.001)
    }

    @Test
    fun sparseRightTurnKeepsBothLegsEvenWithOnlyOneNearbyVertex() {
        val turn = GeoPoint(39.93, 32.85)
        val shape = listOf(Geo.offset(turn, 180.0, 280.0), turn, Geo.offset(turn, 90.0, 10.0), Geo.offset(turn, 90.0, 120.0))
        val part = Geo.slice(shape, Route(shape, emptyList(), 1.0, 1.0).cumulative, 1, 60.0, 45.0)
        assertEquals(listOf(turn, shape[2]), part.subList(1, 3))
        assertEquals(60.0, Geo.distance(turn, part.first()), 0.001)
        assertEquals(45.0, Geo.distance(turn, part.last()), 0.001)
        assertEquals(180.0, Geo.bearing(turn, part.first()), 0.01)
        assertEquals(90.0, Geo.bearing(turn, part.last()), 0.01)
    }

    @Test
    fun repeatedVerticesAndExactBoundsDoNotDuplicatePoints() {
        val a = GeoPoint(39.93, 32.85)
        val b = Geo.offset(a, 90.0, 12.0)
        val c = Geo.offset(b, 0.0, 10.0)
        val shape = listOf(a, a, b, b, c, c)
        val cumulative = Route(shape, emptyList(), 1.0, 1.0).cumulative
        assertEquals(listOf(a, b, c), Geo.slice(shape, cumulative, 2, 100.0, 100.0))
        assertEquals(listOf(b), Geo.slice(shape, cumulative, 2, 0.0, 0.0))
        assertEquals(listOf(a, b), Geo.slice(shape, cumulative, 0, 10.0, cumulative[2]))
        assertTrue(Geo.slice(shape, doubleArrayOf(), 1, 1.0, 1.0).isEmpty())
    }
}
