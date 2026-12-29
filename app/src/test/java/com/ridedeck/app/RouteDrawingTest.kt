package com.ridedeck.app

import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteDrawing
import com.ridedeck.app.data.turnAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteDrawingTest {
    private val junction = GeoPoint(39.93, 32.85)
    private val start = Geo.offset(junction, 180.0, 400.0)
    private val right = Maneuver(10, "", "", "", 120.0, 1)
    private val route = Route(listOf(start, junction, Geo.offset(junction, 90.0, 120.0)), listOf(right), 520.0, 30.0)

    @Test
    fun turnFollowsCurveAndUsesTheExitTangent() {
        val east = Geo.offset(junction, 90.0, 15.0)
        val curve = route.copy(shape = listOf(start, junction, east, Geo.offset(east, 180.0, 100.0)))
        val turn = requireNotNull(curve.turnAt(0, 300.0, 15.5))
        assertEquals(listOf(junction, east), turn.stripe.drop(1).dropLast(1))
        assertEquals(30.0, Geo.distance(east, turn.stripe.last()), 0.01)
        assertEquals(180.0, turn.bearing, 0.01)
        val close = requireNotNull(curve.turnAt(0, 390.0, 18.0))
        assertEquals(10.0, Geo.distance(junction, close.stripe.first()), 0.01)
        assertTrue(Geo.distance(east, close.stripe.last()) < 10.0)
    }

    @Test
    fun hidesFarPassedAndNonTurnStepsAndStopsBeforeSecondTurn() {
        assertNull(route.turnAt(0, 0.0, 16.0))
        assertNull(route.turnAt(0, route.cumulative[1], 16.0))
        for (step in listOf(right.copy(type = 4), right.copy(isStop = true), right.copy(beginIndex = 99))) {
            assertNull(route.copy(maneuvers = listOf(step)).turnAt(0, 320.0, 16.0))
        }
        val short = route.copy(
            shape = listOf(start, junction, Geo.offset(junction, 90.0, 18.0), route.shape.last()),
            maneuvers = listOf(right, right.copy(beginIndex = 2)),
        )
        val turn = requireNotNull(short.turnAt(0, 320.0, 16.0))
        assertTrue(Geo.distance(junction, turn.stripe.last()) in 4.0..17.0)
        assertNull(short.copy(shape = listOf(start, junction, Geo.offset(junction, 90.0, 2.0))).turnAt(0, 320.0, 16.0))
    }

    @Test
    fun fractionalProgressOnLongSegmentMovesOnlyLocalBlueLineAndTrimsStripe() {
        val drawing = RouteDrawing(route)
        val initial = drawing.match(0, 0.9, 0, 16.0, 0, true)
        assertTrue(initial.headChanged)
        assertEquals(90.0, requireNotNull(initial.turn).bearing, 0.01)
        val next = drawing.match(0, 0.95, 0, 16.0, 1000, true)
        assertNull(next.far)
        assertTrue(next.turnChanged)
        assertFalse(next.headChanged)
        val split = requireNotNull(next.near).first()
        assertEquals(20.0, Geo.distance(split, junction), 0.01)
        assertEquals(split, requireNotNull(next.turn).stripe.first())
        val past = drawing.marker(410.0, 1100)
        assertTrue(past.turnChanged)
        assertNull(past.turn)
    }

    @Test
    fun markerTracksDisplayUntilSnapLostStaleOrInOverview() {
        val drawing = RouteDrawing(route)
        fun match(t: Double, ms: Long, follow: Boolean = true) = drawing.match(0, t, null, 16.0, ms, follow)
        match(0.5, 0)
        val shown = drawing.marker(212.0, 100)
        assertEquals(212.0, Geo.distance(start, requireNotNull(shown.near).first()), 0.01)
        assertNull(match(0.55, 150).near)
        val lost = drawing.marker(Double.NaN, 200)
        assertEquals(220.0, Geo.distance(start, requireNotNull(lost.near).first()), 0.01)
        drawing.marker(228.0, 300)
        assertEquals(240.0, Geo.distance(start, requireNotNull(match(0.6, 1100).near).first()), 0.01)
        match(0.65, 2100, false)
        assertNull(drawing.marker(270.0, 2200).near)
    }

    @Test
    fun staticSuffixMeetsMovingLineAndIsReusedAcrossVertices() {
        val shape = (0..1000).map { Geo.offset(start, 0.0, it * 10.0) }
        val drawing = RouteDrawing(route.copy(shape = shape))
        fun match(i: Int) = drawing.match(i, 0.5, null, 16.0, i * 1000L, true)
        val first = match(0)
        val boundary = requireNotNull(first.far).first()
        assertEquals(boundary, requireNotNull(first.near).last())
        for (i in 1..20) {
            val change = match(i)
            assertNull(change.far)
            assertEquals(boundary, requireNotNull(change.near).last())
        }
        val jump = match(500)
        val near = requireNotNull(jump.near)
        assertEquals(near.last(), requireNotNull(jump.far).first())
        assertTrue(near.size <= 65)
        val end = drawing.match(999, 1.0, null, 16.0, 1000000, true)
        assertEquals(listOf(shape.last()), end.near)
    }
}
