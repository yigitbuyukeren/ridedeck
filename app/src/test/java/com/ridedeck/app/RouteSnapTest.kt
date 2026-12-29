package com.ridedeck.app

import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.PositionSmoother
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteSnap
import com.ridedeck.app.data.shortestTurn
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSnapTest {
    private fun straight(): Route {
        val shape = (0..10).map { GeoPoint(41.0 + it * 0.0009, 29.0) }
        return Route(shape, emptyList(), 1000.0, 100.0)
    }

    /** [metres] east of the route line at [lat] (positive is right of a northbound route). */
    private fun east(lat: Double, metres: Double): GeoPoint =
        GeoPoint(lat, 29.0 + metres / (111_320.0 * cos(Math.toRadians(lat))))

    @Test
    fun nearFixIsDrawnOnTheRoute() {
        val route = straight()
        val fix = east(41.0003, 8.0)
        val shown = RouteSnap().display(route, 0, 0.0, fix, bearing = 0.0, speedMps = 10.0)
        assertTrue(shown.onRoute)
        assertEquals(29.0, shown.point.lon, 1e-9)
        assertEquals(fix.lat, shown.point.lat, 1e-9)
        assertTrue(Geo.distance(fix, shown.point) > 7.0)
    }

    @Test
    fun realDeviationStaysWhereTheGpsSays() {
        val route = straight()
        val fix = east(41.0003, 42.0)
        val shown = RouteSnap().display(route, 0, 0.0, fix, bearing = 0.0, speedMps = 10.0)
        assertFalse(shown.onRoute)
        assertEquals(fix, shown.point)
    }

    @Test
    fun markerDoesNotFlickerAtTheEdge() {
        val route = straight()
        val fix = east(41.0003, 18.0)
        // A fresh marker at 18 m is outside the snap-on band.
        assertFalse(RouteSnap().display(route, 0, 0.0, fix, bearing = 0.0, speedMps = 10.0).onRoute)

        // Once on the line it is kept until the wider release band, so noise around 15 m cannot bounce it.
        val snap = RouteSnap()
        assertTrue(snap.display(route, 0, 0.0, east(41.0002, 5.0), bearing = 0.0, speedMps = 10.0).onRoute)
        assertTrue(snap.display(route, 0, 0.0, fix, bearing = 0.0, speedMps = 10.0).onRoute)
        assertFalse(snap.display(route, 0, 0.0, east(41.0004, 26.0), bearing = 0.0, speedMps = 10.0).onRoute)
    }

    @Test
    fun turningOffTheRouteIsNotHidden() {
        val route = straight()
        // Still only 6 m from the line, but the driver now heads east: that is a real turn, not GPS jitter.
        val fix = east(41.0003, 6.0)
        val shown = RouteSnap().display(route, 0, 0.0, fix, bearing = 90.0, speedMps = 10.0)
        assertFalse(shown.onRoute)
        assertEquals(fix, shown.point)
    }

    @Test
    fun turningWithTheRouteStillSnaps() {
        val shape = listOf(
            GeoPoint(41.0, 29.0),
            GeoPoint(41.001, 29.0),
            GeoPoint(41.001, 29.0004),
            GeoPoint(41.001, 29.001),
        )
        val route = Route(shape, emptyList(), 200.0, 20.0)
        // Just after the right turn, 5 m south of the eastbound stretch, heading east.
        val fix = GeoPoint(41.00095, 29.0003)
        val shown = RouteSnap().display(route, 1, 0.0, fix, bearing = 90.0, speedMps = 10.0)
        assertTrue(shown.onRoute)
        assertEquals(41.001, shown.point.lat, 1e-9)
        assertEquals(fix.lon, shown.point.lon, 1e-9)
    }

    @Test
    fun routeThatLoopsBackDoesNotAttractTheMarker() {
        val shape = listOf(
            GeoPoint(41.0, 29.0),
            GeoPoint(41.009, 29.0),
            GeoPoint(41.009, 29.0004),
            GeoPoint(41.009, 29.001),
            GeoPoint(41.0, 29.001),
        )
        val route = Route(shape, emptyList(), 2100.0, 200.0)
        // 2 m from the southbound return leg, but that leg is more than 150 m ahead of the last match.
        val fix = GeoPoint(41.003, 29.00098)
        val shown = RouteSnap().display(route, 0, 0.0, fix, bearing = 180.0, speedMps = 10.0)
        assertFalse(shown.onRoute)
        assertEquals(fix, shown.point)
    }

    @Test
    fun aDifferentRouteReleasesTheOldSnap() {
        val routeA = straight()
        val snap = RouteSnap()
        assertTrue(snap.display(routeA, 0, 0.0, east(41.0002, 5.0), bearing = 0.0, speedMps = 10.0).onRoute)

        // Same geometry but a new route object (a re-route): the wider release band must not leak over.
        val routeB = Route(routeA.shape, emptyList(), 1000.0, 100.0)
        assertFalse(snap.display(routeB, 0, 0.0, east(41.0003, 18.0), bearing = 0.0, speedMps = 10.0).onRoute)
    }

    @Test
    fun aFixJustBehindTheLastMatchStillSnaps() {
        val route = straight()
        // About 40 m behind the last matched point (index 5), within the look-behind margin.
        val fix = east(41.0 + 460.0 / 111_195.0, 5.0)
        val shown = RouteSnap().display(route, 5, 0.0, fix, bearing = 0.0, speedMps = 10.0)
        assertTrue(shown.onRoute)
        assertEquals(29.0, shown.point.lon, 1e-9)
    }

    @Test
    fun noRouteIsDrawnRaw() {
        val fix = GeoPoint(41.0003, 29.0001)
        assertFalse(RouteSnap().display(null, 0, 0.0, fix, bearing = 0.0, speedMps = 10.0).onRoute)
    }

    private val corner = GeoPoint(41.001, 29.0)

    private fun bend(exit: Double): Route = Route(
        listOf(Geo.offset(corner, 180.0, 100.0), corner, Geo.offset(corner, exit, 100.0)),
        emptyList(), 200.0, 20.0,
    )

    @Test
    fun noEarlyCameraTurnEvenWhenStraightExtrapolationReachesOrPassesTheJunction() {
        for (exit in listOf(90.0, 270.0)) {
            val route = bend(exit)
            val snap = RouteSnap()
            for (before in listOf(25.0, 10.0, 3.0, 0.0, -8.0)) {
                val fix = Geo.offset(corner, 180.0, before)
                val shown = snap.display(route, 0, 0.9, fix, 0.0, 58.0 / 3.6)
                assertTrue(shown.onRoute)
                assertEquals(0.0, shortestTurn(shown.roadBearing!!), 0.01)
                assertTrue(shown.snappedAlongM!! <= route.cumulative[1])
            }
            val missed = snap.display(route, 0, 1.0, Geo.offset(corner, 0.0, 26.0), 0.0, 16.0)
            assertFalse(missed.onRoute)
            assertNull(missed.snappedAlongM)
        }
    }

    @Test
    fun localTangentLooksFurtherAtSpeedButNeverAcrossADistantBend() {
        val route = bend(45.0)
        fun heading(before: Double, speed: Double) = RouteSnap().display(
            route, 0, 0.9, Geo.offset(corner, 180.0, before), 0.0, speed,
        ).roadBearing!!
        assertEquals(0.0, shortestTurn(heading(4.0, 3.0)), 0.01)
        assertTrue(heading(4.0, 20.0) in 10.0..30.0)
        assertEquals(0.0, shortestTurn(heading(9.0, 50.0)), 0.01)
    }

    @Test
    fun oneHertzFixesTraverseTheCornerOnThePolylineAtBothFrameRates() {
        for (fps in listOf(15, 60)) {
            val route = bend(90.0)
            val smoother = PositionSmoother()
            val snap = RouteSnap()
            var previousM = 92.0
            for (frame in 0..(2 * fps)) {
                val now = frame * 1_000_000_000L / fps
                val bearing = if (frame < fps) 0.0 else 90.0
                if (frame % fps == 0) {
                    val p = if (frame == 0) Geo.offset(corner, 180.0, 8.0)
                    else Geo.offset(corner, 90.0, 16.0 * (frame / fps) - 8.0)
                    smoother.onFix(p.lat, p.lon, 16.0, bearing.toFloat(), now)
                }
                val f = smoother.step(now, 0.0)!!
                val shown = snap.display(route, 0, 1.0, f.estimate, bearing, 16.0, f.positionEase)
                val metres = shown.snappedAlongM!!
                assertTrue("jump at $fps fps: $previousM to $metres", metres - previousM in -0.001..(36.0 / fps))
                if (metres < 100.0) assertEquals(corner.lon, shown.point.lon, 1e-9)
                else assertEquals(corner.lat, shown.point.lat, 1e-9)
                if (frame < fps) assertEquals(0.0, shortestTurn(shown.roadBearing!!), 0.01)
                if (frame == 2 * fps) assertEquals(90.0, shown.roadBearing!!, 0.01)
                previousM = metres
            }
            assertTrue(previousM in 118.0..121.0)
        }
    }

    @Test
    fun routeChangeAndSnapLossDiscardAlongRouteEasing() {
        val snap = RouteSnap()
        val first = bend(90.0)
        val next = bend(270.0)
        snap.display(first, 0, 0.95, Geo.offset(corner, 180.0, 5.0), 0.0, 10.0)
        val changed = snap.display(next, 1, 0.1, Geo.offset(corner, 270.0, 10.0), 270.0, 10.0, 0.05)
        assertEquals(110.0, changed.snappedAlongM!!, 0.01)
        assertFalse(snap.display(next, 1, 0.1, corner, 135.0, 10.0, 0.05).onRoute)
        val resumed = snap.display(next, 1, 0.2, Geo.offset(corner, 270.0, 20.0), 270.0, 10.0, 0.05)
        assertEquals(120.0, resumed.snappedAlongM!!, 0.01)
    }
}
