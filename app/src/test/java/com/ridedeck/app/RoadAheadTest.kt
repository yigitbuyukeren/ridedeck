package com.ridedeck.app

import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.JunctionParser
import com.ridedeck.app.data.Lane
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.RoadAheadController
import com.ridedeck.app.data.RoadAheadMath
import com.ridedeck.app.data.RoadCurves
import com.ridedeck.app.data.RoadEvent
import com.ridedeck.app.data.RoadEventKind
import com.ridedeck.app.data.RoadProfile
import com.ridedeck.app.data.RoadProfileRepository
import com.ridedeck.app.data.RoadProfileSource
import com.ridedeck.app.data.RoadStretch
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteLimit
import com.ridedeck.app.data.ServiceHttp
import com.ridedeck.app.data.SharpCurve
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoadAheadTest {
    private val start = GeoPoint(39.92, 32.85)

    private fun maneuver(type: Int, at: Int) = Maneuver(type, "", "", "", 0.0, at)

    /** Walks north from [start]: each leg is metres and the heading change spread over it. */
    private fun shape(vararg legs: Pair<Double, Double>): List<GeoPoint> {
        val out = arrayListOf(start)
        var heading = 0.0
        legs.forEach { (metres, turn) ->
            val steps = (metres / 5).toInt()
            repeat(steps) {
                heading += turn / steps
                out += Geo.offset(out.last(), heading, 5.0)
            }
        }
        return out
    }

    private fun route(shape: List<GeoPoint>, extra: List<Maneuver> = emptyList(), stops: List<Int> = emptyList()): Route {
        val length = shape.zipWithNext().sumOf { (a, b) -> Geo.distance(a, b) }
        return Route(shape, listOf(maneuver(1, 0)) + extra + maneuver(4, shape.lastIndex), length, length / 14, stops)
    }

    // --- bends -------------------------------------------------------------------------------

    @Test fun aTightBendIsFoundWithASpeedFromItsRadius() {
        // 90 degrees over 78.5 m is a 50 m radius: sqrt(3 * 50) m/s = 44 km/h.
        val bend = RoadCurves.find(route(shape(500.0 to 0.0, 80.0 to 90.0, 500.0 to 0.0))).single()
        assertEquals(500.0, bend.fromM, 40.0)
        assertEquals(44.0, bend.comfortKmh.toDouble(), 4.0)
    }

    @Test fun straightRoadsWideBendsAndMapKinksAreNotBends() {
        assertTrue(RoadCurves.find(route(shape(1000.0 to 0.0))).isEmpty())
        assertTrue("400 m radius", RoadCurves.find(route(shape(500.0 to 0.0, 630.0 to 90.0, 500.0 to 0.0))).isEmpty())
        // The line shifts one lane to the side at a junction and carries on.
        assertTrue("lane shift", RoadCurves.find(route(shape(500.0 to 0.0, 10.0 to 12.0, 10.0 to -12.0, 500.0 to 0.0))).isEmpty())
    }

    @Test fun anSBendIsTwoBends() {
        val bends = RoadCurves.find(route(shape(300.0 to 0.0, 80.0 to 80.0, 80.0 to -80.0, 300.0 to 0.0)))
        assertEquals(2, bends.size)
        assertTrue(bends[0].toM <= bends[1].fromM)
        assertEquals(listOf(true, false), bends.map { it.right })
    }

    @Test fun curveDirectionDistinguishesRightLeftAndReversedSBend() {
        val rightBend = RoadCurves.find(route(shape(500.0 to 0.0, 80.0 to 90.0, 500.0 to 0.0))).single()
        assertTrue("clockwise bend should bend right", rightBend.right)

        val leftBend = RoadCurves.find(route(shape(500.0 to 0.0, 80.0 to -90.0, 500.0 to 0.0))).single()
        assertFalse("counter-clockwise bend should bend left", leftBend.right)

        val leftThenRight = RoadCurves.find(route(shape(300.0 to 0.0, 80.0 to -80.0, 80.0 to 80.0, 300.0 to 0.0)))
        assertEquals(listOf(false, true), leftThenRight.map { it.right })
    }

    @Test fun turnsTheDriverIsToldAboutAreLeftOut() {
        val line = shape(500.0 to 0.0, 80.0 to 90.0, 500.0 to 0.0)
        assertTrue("right turn", RoadCurves.find(route(line, listOf(maneuver(10, 105)))).isEmpty())
        assertEquals("a road that only changes its name", 1, RoadCurves.find(route(line, listOf(maneuver(8, 105)))).size)
        // Enter at 450 m, leave at 650 m: the circle itself is not a bend.
        assertTrue("roundabout", RoadCurves.find(route(line, listOf(maneuver(26, 90), maneuver(27, 130)))).isEmpty())
    }

    @Test fun aRouteShorterThanTheMeasuringSpanIsSafe() {
        assertTrue(RoadCurves.find(route(shape(10.0 to 0.0))).isEmpty())
    }

    // --- profile -----------------------------------------------------------------------------

    @Test fun polylineEncodingIsTheInverseOfDecoding() {
        val points = listOf(GeoPoint(39.9208, 32.8541), GeoPoint(39.920801, 32.854099), GeoPoint(-33.5, -70.123456), GeoPoint(0.0, 0.0))
        assertEquals(points, Geo.decodePolyline(Geo.encodePolyline(points)))
    }

    private fun edge(begin: Int, end: Int, limit: Int? = null, tunnel: Boolean = false, toll: Boolean = false) =
        JSONObject().put("begin_shape_index", begin).put("end_shape_index", end).put("tunnel", tunnel).put("toll", toll)
            .apply { limit?.let { put("speed_limit", it) } }

    private fun reply(vararg edges: JSONObject) = JSONObject().put("edges", JSONArray(edges.toList())).toString()

    @Test fun edgesBecomeDistancesAlongTheRoute() {
        val r = route(shape(1000.0 to 0.0))
        val parsed = RoadProfileRepository.parse(reply(edge(0, 100, 82), edge(100, 150, tunnel = true), edge(150, 200, 255, toll = true)), r, 0, 200)
        assertEquals(listOf(82, null, null), parsed.map { it.limitKmh })
        assertEquals(500.0, parsed[1].fromM, 1.0)
        assertEquals(750.0, parsed[1].toM, 1.0)
        assertTrue(parsed[1].tunnel && parsed[2].toll)
    }

    @Test fun aReplyForAnotherLineIsRefused() {
        val r = route(shape(1000.0 to 0.0))
        listOf(reply(edge(0, 100)), reply(edge(0, 100), edge(120, 200)), reply(edge(0, 300)), reply()).forEach {
            assertTrue(it, runCatching { RoadProfileRepository.parse(it, r, 0, 200) }.isFailure)
        }
    }

    private class FakeHttp(val answers: MutableList<String>) : ServiceHttp {
        val bodies = mutableListOf<JSONObject>()
        override suspend fun get(url: String, connectMs: Int, readMs: Int, headers: Map<String, String>) = error("unused")
        override suspend fun postForm(url: String, body: String, connectMs: Int, readMs: Int, headers: Map<String, String>) = error("unused")
        override suspend fun postJson(url: String, body: String, connectMs: Int, readMs: Int, emptyOn400: Boolean, headers: Map<String, String>): String {
            bodies += JSONObject(body)
            return answers.removeAt(0)
        }
    }

    @Test fun eachLegOfARouteWithAStopIsWalkedOnItsOwn() = runBlocking {
        val r = route(shape(1000.0 to 0.0), stops = listOf(80))
        val http = FakeHttp(mutableListOf(reply(edge(0, 80, 50)), reply(edge(0, 120, 90))))
        val profile = RoadProfileRepository(http).profile(r).getOrThrow()
        assertEquals(listOf(81, 121), http.bodies.map { Geo.decodePolyline(it.getString("encoded_polyline")).size })
        assertEquals("edge_walk", http.bodies[0].getString("shape_match"))
        assertEquals(50, profile.limitAt(399.0))
        assertEquals(90, profile.limitAt(401.0))
    }

    @Test fun shortGapsInTheMapDoNotBreakALimitOrRepeatATunnel() {
        val p = RoadProfile(listOf(
            RoadStretch(0.0, 500.0, 90), RoadStretch(500.0, 530.0), RoadStretch(530.0, 900.0, 90),
            RoadStretch(900.0, 1100.0, tunnel = true), RoadStretch(1110.0, 1300.0, tunnel = true), RoadStretch(1300.0, 1340.0, tunnel = true),
            RoadStretch(1500.0, 1540.0, tunnel = true),
        ))
        assertEquals(90, p.limitAt(515.0))
        assertNull(p.limitAt(1000.0))
        assertEquals("an underpass is not a tunnel", 1, p.tunnels.size)
    }

    // --- what to show ------------------------------------------------------------------------

    private val profile = RoadProfile(listOf(
        RoadStretch(0.0, 1000.0, 90), RoadStretch(1000.0, 1100.0, 70), RoadStretch(1100.0, 2000.0, 50),
        RoadStretch(2000.0, 3000.0, 110), RoadStretch(3000.0, 3500.0, 110, tunnel = true), RoadStretch(5000.0, 9000.0, 130, toll = true),
    ))

    @Test fun onlyALowerLimitThatLastsIsAnnounced() {
        fun at(m: Double) = RoadAheadMath.next(profile, emptyList(), m, 25.0, true)
        assertNull(at(500.0))
        // 70 lasts 100 m only, the lasting limit after it is 50.
        assertEquals(RoadEvent(RoadEventKind.LIMIT, 300, 50), at(800.0))
        assertNull("a higher limit needs no warning", at(1800.0))
        assertNull("limits switched off", RoadAheadMath.next(profile, emptyList(), 800.0, 25.0, false))
        assertEquals(RoadEvent(RoadEventKind.TUNNEL, 400), at(2600.0))
        assertEquals(RoadEvent(RoadEventKind.TOLL, 1000), at(4000.0))
    }

    @Test fun aBendMattersOnlyToADriverWhoIsTooFast() {
        val bends = listOf(SharpCurve(1000.0, 1080.0, 45))
        assertNull("slow enough", RoadAheadMath.next(null, bends, 900.0, 44 / 3.6, true))
        assertEquals(RoadEventKind.CURVE, RoadAheadMath.next(profile, bends, 900.0, 80 / 3.6, true)?.kind)
        assertNull("still far", RoadAheadMath.curve(bends, 500.0, 80 / 3.6))
        assertNull("already in it", RoadAheadMath.curve(bends, 1010.0, 80 / 3.6))
        assertNull("no voice just above it", RoadAheadMath.curve(bends, 950.0, 52 / 3.6, RoadAheadMath.CURVE_VOICE_MARGIN_KMH))

        val rightEvent = RoadAheadMath.next(null, listOf(SharpCurve(1000.0, 1080.0, 45, right = true)), 900.0, 80 / 3.6, true)
        assertEquals(RoadEvent(RoadEventKind.CURVE, 100, bendsRight = true), rightEvent)
        val leftEvent = RoadAheadMath.next(null, listOf(SharpCurve(1000.0, 1080.0, 45, right = false)), 900.0, 80 / 3.6, true)
        assertEquals(RoadEvent(RoadEventKind.CURVE, 100, bendsRight = false), leftEvent)
    }

    // --- controller --------------------------------------------------------------------------

    private inner class Rig(scope: TestScope, val answer: () -> Result<RoadProfile>) {
        val nav = MutableStateFlow(NavUi())
        val location = MutableStateFlow(LocationState())
        var asked = 0
        var voices = 0
        val controller = RoadAheadController(
            scope.backgroundScope, nav, location,
            source = object : RoadProfileSource {
                override suspend fun profile(route: Route): Result<RoadProfile> { asked++; return answer() }
            },
            compute = StandardTestDispatcher(scope.testScheduler), onCurve = { voices++ },
        )

        fun drive(route: Route, metres: Double, kmh: Int, atMs: Long, offsetM: Double = 0.0) {
            val i = route.cumulative.indexOfLast { it <= metres }.coerceIn(0, route.shape.size - 2)
            val p = Geo.offset(route.shape[i], 90.0, offsetM)
            location.value = LocationState(fixAtMs = atMs, speedKmh = kmh, lat = p.lat, lon = p.lon)
            nav.value = nav.value.copy(route = route, navigating = true, progressIndex = i, progressFraction = 0.0)
        }
    }

    private val bendy = route(shape(500.0 to 0.0, 80.0 to 90.0, 500.0 to 0.0))

    @Test fun theRouteLimitIsKnownOnTheRouteAndUnknownAwayFromIt() = runTest {
        val rig = Rig(this) { Result.success(RoadProfile(listOf(RoadStretch(0.0, 300.0, 50), RoadStretch(300.0, 2000.0)))) }
        rig.drive(bendy, 100.0, 40, 1_000); runCurrent()
        assertNull("not loaded yet", rig.controller.limit)
        advanceTimeBy(1_500); runCurrent()
        rig.drive(bendy, 110.0, 40, 2_000); runCurrent()
        assertEquals(RouteLimit(50), rig.controller.limit)
        rig.drive(bendy, 350.0, 40, 3_000); runCurrent()
        assertEquals("known to be unmapped", RouteLimit(null), rig.controller.limit)
        // Only the position moves: guidance has not noticed the wrong road yet.
        rig.location.value = rig.location.value.copy(fixAtMs = 4_000, lon = rig.location.value.lon + 0.01); runCurrent()
        assertNull(rig.controller.limit)
        assertEquals(1, rig.asked)
    }

    @Test fun aBendIsSpokenOnceEvenWithoutServerData() = runTest {
        val rig = Rig(this) { Result.failure(java.io.IOException("offline")) }
        rig.drive(bendy, 300.0, 90, 20_000); runCurrent()
        rig.drive(bendy, 340.0, 90, 21_000); runCurrent()
        rig.drive(bendy, 380.0, 90, 60_000); runCurrent()
        assertEquals(1, rig.voices)
        assertEquals(RoadEventKind.CURVE, rig.controller.event.value?.kind)
    }

    @Test fun aCarefulDriverHearsNothing() = runTest {
        val rig = Rig(this) { Result.failure(java.io.IOException("offline")) }
        (0..48).forEach { rig.drive(bendy, it * 10.0, 45, 20_000L + it * 1_000); runCurrent() }
        assertEquals(0, rig.voices)
    }

    @Test fun aFailingServerIsAskedThreeTimesAndEndingTheRouteClearsEverything() = runTest {
        val rig = Rig(this) { Result.failure(java.io.IOException("down")) }
        rig.drive(bendy, 300.0, 90, 20_000); runCurrent()
        advanceTimeBy(600_000); runCurrent()
        assertEquals(3, rig.asked)
        rig.nav.value = NavUi(); runCurrent()
        assertNull(rig.controller.event.value)
        assertNull(rig.controller.limit)
    }

    @Test fun aRouteReplacedAtOnceIsNeverAskedAbout() = runTest {
        val rig = Rig(this) { Result.success(profile) }
        rig.drive(bendy, 10.0, 40, 1_000); runCurrent()
        advanceTimeBy(500)
        rig.drive(route(shape(900.0 to 0.0)), 10.0, 40, 2_000); runCurrent()
        advanceTimeBy(5_000); runCurrent()
        assertEquals(1, rig.asked)
    }

    // --- junctions ---------------------------------------------------------------------------

    private fun texts(vararg t: String) = JSONArray(t.map { JSONObject().put("text", it) })

    @Test fun aSignKeepsExitRoadAndPlaces() {
        val sign = JunctionParser.sign(JSONObject().put("exit_number_elements", texts("K-17-1"))
            .put("exit_branch_elements", texts("O-7")).put("exit_toward_elements", texts("Karasu", "Sakarya", "Kocaeli", "İstanbul", "Beşinci")))!!
        assertEquals(listOf("K-17-1", "O-7"), sign.plates)
        assertEquals(listOf("Karasu", "Sakarya", "Kocaeli", "İstanbul"), sign.toward)
        assertNull(JunctionParser.sign(JSONObject()))
        assertNull(JunctionParser.sign(null))
    }

    @Test fun lanesShowTheRouteDirectionAndIgnoreUselessData() {
        // A real reply for Dumlupınar Bulvarı, Ankara: keep left on a five lane road.
        val lanes = JunctionParser.lanes(JSONArray("""[{"directions":2,"active":2},{"directions":2,"active":2},{"directions":2,"active":2},{"directions":34,"active":2},{"directions":32}]"""))
        assertEquals(listOf(true, true, true, true, false), lanes.map { it.usable })
        assertEquals(listOf(Lane.THROUGH, Lane.THROUGH, Lane.THROUGH, Lane.THROUGH, Lane.SLIGHT_RIGHT), lanes.map { it.arrow })
        assertTrue("no lane is marked usable", JunctionParser.lanes(JSONArray("""[{"directions":2},{"directions":64}]""")).isEmpty())
        assertTrue(JunctionParser.lanes(JSONArray("""[{"directions":2,"valid":2}]""")).isEmpty())
        assertTrue(JunctionParser.lanes(null).isEmpty())
        assertEquals("an unpainted lane goes straight on", Lane.THROUGH, Lane(Lane.NONE).arrow)
        assertFalse(Lane(Lane.LEFT).usable)
        assertNotNull(lanes)
    }
}
