package com.ridedeck.app

import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.NavigationTermination
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteSimulator
import com.ridedeck.app.data.SimulatedDrive
import com.ridedeck.app.data.Speaker
import com.ridedeck.app.data.hasFreshFix
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedDriveTest {
    private class RecordingVoice(override val usesKore: Boolean = true) : Speaker {
        val events = mutableListOf<String>()
        override fun speakKore(clips: List<String>) { events += clips.joinToString(" ") }
        override fun stopKore() { events += "stop" }
        override fun speak(text: String) = error("Unexpected TTS")
        override fun stop() = error("Unexpected global stop")
        override fun shutdown() = error("Unexpected shutdown")
    }

    private fun step(type: Int, index: Int, stop: Boolean = false) =
        Maneuver(type, "", "", "", 80.0, index, isStop = stop)

    private val origin = GeoPoint(41.0, 29.0)
    private val turn = Geo.offset(origin, 0.0, 80.0)
    private val destination = Place("End", "", Geo.offset(turn, 90.0, 85.0))
    private val route = Route(
        listOf(origin, origin, Geo.offset(origin, 0.0, 10.0), turn, destination.point),
        listOf(step(1, 0), step(10, 3), step(5, 4)), 170.0, 40.0,
    )

    @Test fun firstCommandIsImmediateAndTheMarkerFollowsShapeDistanceOnlyOnce() = runTest {
        val voice = RecordingVoice()
        val drive = SimulatedDrive(route, destination, voice, this) { "" }
        drive.start()
        drive.start()
        runCurrent()
        assertEquals(listOf("right"), voice.events)
        assertTrue(drive.ui.value.turnByTurn)
        assertEquals(1, drive.ui.value.maneuverIndex)
        assertEquals(1, drive.ui.value.progressIndex)
        assertEquals(0.0, drive.ui.value.progressFraction, 0.0)
        assertEquals(12, drive.ui.value.remainingS)
        assertTrue(drive.location.value.hasFreshFix(System.currentTimeMillis()))

        advanceTimeBy(1_000)
        runCurrent()
        val (point, bearing) = RouteSimulator.pointAt(route, 14.0)
        val sample = drive.location.value
        assertEquals(point, GeoPoint(sample.lat, sample.lon))
        assertEquals(bearing.toFloat(), sample.bearing)
        assertEquals(50, sample.speedKmh)
        assertEquals(2, drive.ui.value.progressIndex)
        assertEquals(4.0 / 70, drive.ui.value.progressFraction, 1e-8)

        advanceUntilIdle()
        assertTrue(drive.ui.value.arrived)
        assertFalse(drive.ui.value.navigating)
        assertEquals(NavigationTermination.ARRIVED, drive.ui.value.termination)
        assertEquals(0, drive.ui.value.remainingM)
        assertEquals(1.0, drive.ui.value.progressFraction, 0.0)
        assertEquals(destination.point, GeoPoint(drive.location.value.lat, drive.location.value.lon))
        assertEquals(0, drive.location.value.speedKmh)
        assertTrue("ahead_right" in voice.events)
        assertEquals("arrived", voice.events.last())
    }

    @Test fun aSharedLegBoundaryAnnouncesOneStopAndContinuesToTheDestination() = runTest {
        val via = route.copy(
            maneuvers = listOf(step(1, 0), step(4, 3, stop = true), step(1, 3), step(4, 4)),
            stopIndices = listOf(3),
        )
        val voice = RecordingVoice()
        val drive = SimulatedDrive(via, destination, voice, this) { "Stop" }
        drive.start()
        advanceTimeBy(6_001)
        assertEquals(turn, drive.ui.value.stops.single().point)
        assertEquals(1, drive.ui.value.stopsPassed)
        assertEquals(3, drive.ui.value.maneuverIndex)
        assertTrue(drive.ui.value.navigating)
        advanceUntilIdle()
        assertEquals(listOf("stop_ahead", "stop_arrived", "ahead", "arrived"), voice.events)
    }

    @Test fun closingTheScreenCancelsOnlyThisReplayAndPreventsRestart() = runTest {
        val voice = RecordingVoice()
        val drive = SimulatedDrive(route, destination, voice, this) { "" }
        drive.start()
        runCurrent()
        val last = drive.location.value
        drive.stop()
        drive.stop()
        drive.start()
        advanceUntilIdle()
        assertEquals(listOf("right", "stop"), voice.events)
        assertEquals(last, drive.location.value)
        assertFalse(drive.ui.value.navigating)
        assertFalse(drive.ui.value.arrived)
    }

    @Test fun otherLanguagesNeverFallBackToTts() = runTest {
        val voice = RecordingVoice(usesKore = false)
        val drive = SimulatedDrive(route, destination, voice, this) { "" }
        drive.start()
        advanceUntilIdle()
        drive.stop()
        assertTrue(voice.events.isEmpty())
        assertEquals(0L, drive.location.value.fixAtMs)
    }
}
