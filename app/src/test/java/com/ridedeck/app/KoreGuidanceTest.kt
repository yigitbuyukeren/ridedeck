package com.ridedeck.app

import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.KoreClips
import com.ridedeck.app.data.KoreGuidance
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.Speaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KoreGuidanceTest {
    private val clips = mutableListOf<List<String>>()
    private val guidance = KoreGuidance(object : Speaker {
        override val usesKore = true
        override fun speakKore(clips: List<String>) { this@KoreGuidanceTest.clips.add(clips) }
        override fun speak(text: String) = error("Unexpected TTS")
        override fun stop() = error("Unexpected global stop")
        override fun shutdown() {}
    }, inCall = { false }, cue = {})
    private val shape = List(5) { GeoPoint(41.0 + it * 0.00072, 29.0) }
    private val state = NavUi(navigating = true, destination = Place("Destination", "", shape.last()))
    private fun step(type: Int, index: Int = 2) = Maneuver(type, "Street", "Street", "Street", 80.0, index)
    private fun route(vararg steps: Maneuver) = Route(shape, steps.toList(), 320.0, 32.0)
    private fun match(
        route: Route, metres: Double = 90.0, speed: Double = 10.0, index: Int = 0,
        segment: Int = 0, time: Long = 1_000L, miles: Boolean = false, ui: NavUi = state,
        hasSpeed: Boolean = true,
    ) {
        guidance.onMatch(ui, route, index, segment, metres,
            LocationState(fixAtMs = time, hasSpeed = hasSpeed), speed, miles)
    }

    @Test fun onlySupportedTurnsHaveClipsAndOnlyValidExitsHaveNumbers() {
        val turns = listOf("straight", "slight_right", "right", "sharp_right", "uturn_right", "uturn_left",
            "sharp_left", "left", "slight_left", "ramp", "ramp_right", "ramp_left", "exit_right", "exit_left",
            "keep_straight", "keep_right", "keep_left", "merge", "ferry_in", "ferry_out", "merge_right", "merge_left")
        assertEquals(turns, ((8..25).toList() + listOf(28, 29, 37, 38)).map { KoreGuidance.turn(step(it)) })
        for (type in (-1..7).toList() + listOf(27, 30, 39, 999)) assertNull(KoreGuidance.turn(step(type)))
        assertNull(KoreGuidance.turn(step(10).copy(isStop = true)))
        for (n in -1..13) {
            val expected = if (n in 1..12) "circle_$n" else "circle_in"
            assertEquals(expected, KoreGuidance.turn(step(26).copy(roundaboutExit = n)))
        }
    }

    @Test fun everyRoundedMetricDistanceIsAvailableAndNeverSpokenAlone() {
        val distances = (150..190 step 10).toList() + (200..950 step 50) + (1000..2000 step 100)
        for (m in distances) {
            guidance.reset()
            val metres = m.toDouble().coerceIn(151.0, 1999.0)
            match(route(step(10)), metres, metres / 44)
        }
        assertEquals(distances.map { listOf("d_$it", "right") }, clips)
        clips.clear()
        guidance.reset()
        match(route(step(10)), 300.0, miles = true)
        for (type in listOf(1, 2, 3, 7, 30, 999)) {
            guidance.reset()
            match(route(step(type)), 300.0)
            match(route(step(type)))
        }
        assertTrue(clips.isEmpty())
    }

    @Test fun onlyTwoOrderedNearbyTurnsWithEnoughTimeCanBeChained() {
        val right = step(10)
        val left = step(15, 3)
        val phrase = listOf("right", "then", "left")
        val threshold = KoreClips.durationMs(phrase) / 100.0 // metres at 10 m/s
        match(route(right, left), threshold + 0.1)
        assertEquals(phrase, clips.single())
        clips.clear()
        for (length in listOf(0.0, -1.0, 250.0, Double.NaN)) {
            guidance.reset()
            match(route(right.copy(lengthM = length), left))
        }
        for (following in listOf(step(7, 3), step(5, 3), step(27, 3), step(40, 3), left.copy(isStop = true), step(15, 2))) {
            guidance.reset()
            match(route(right, following))
        }
        guidance.reset()
        match(route(right, left), threshold - 0.1)
        guidance.reset()
        match(route(right, left), hasSpeed = false)
        assertEquals(List(12) { listOf("right") }, clips)
    }

    @Test fun lastRepeatNeedsBothFiveSecondsAndTimeToFinishTheRecording() {
        val route = route(step(10))
        val threshold = KoreClips.durationMs(listOf("right")) / 100.0
        match(route)
        match(route, threshold + 0.1, time = 5_999)
        assertEquals(1, clips.size)
        match(route, threshold + 0.1, time = 6_000)
        match(route, threshold + 0.1, time = 7_000)
        assertEquals(2, clips.size)
        guidance.reset()
        match(route)
        match(route, threshold - 0.1, time = 6_000)
        assertEquals(3, clips.size)
    }

    @Test fun circleExitRequiresPassingTheEntryAndReachingTheExitWindow() {
        val route = route(step(26).copy(roundaboutExit = 2), step(27, 3))
        match(route, 400.0)
        match(route)
        match(route, 25.0, index = 1, segment = 1)
        match(route, 60.0, index = 1, segment = 2)
        assertEquals(listOf(listOf("d_400", "circle_2"), listOf("circle_2")), clips)
        match(route, 25.0, index = 1, segment = 2)
        match(route, 20.0, index = 1, segment = 2, time = 7_000)
        assertEquals(listOf("circle_out"), clips.last())
        assertEquals(3, clips.size)
    }

    @Test fun stopsOverrideSideAndUnconfirmedDestinationIsSilent() {
        for (type in 4..6) {
            guidance.reset()
            match(route(step(type)), 300.0)
            match(route(step(type)))
        }
        val stop = route(step(5).copy(isStop = true), step(4, 4))
        guidance.reset()
        match(stop)
        match(stop, 20.0)
        match(stop, 10.0)
        guidance.reset()
        val unknown = state.copy(destination = null)
        match(route(step(4)), ui = unknown)
        guidance.arrive(unknown, route(step(4)))
        assertEquals(listOf("ahead", "ahead_right", "ahead_left", "stop_ahead", "stop_arrived"), clips.map { it.single() })
    }

    @Test fun aFixJustBeyondTheStopConfirmsItOnceEvenWhenTheNewLegHasAlreadyBegun() {
        val route = route(step(6).copy(isStop = true), step(1), step(4, 4))
        match(route)
        val after = LocationState(fixAtMs = 9_000, lat = shape[2].lat + 0.00005, lon = shape[2].lon)
        repeat(2) { guidance.onMatch(state, route, 2, 2, 155.0, after, 10.0, false) }
        assertEquals(listOf(listOf("stop_ahead"), listOf("stop_arrived")), clips)
    }
}
