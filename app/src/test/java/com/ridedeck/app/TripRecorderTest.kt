package com.ridedeck.app

import com.ridedeck.app.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

private class MemoryTrips : TripStorage {
    val rows = linkedMapOf<Long, Trip>()
    val samples = linkedMapOf<Long, MutableList<TripPoint>>()
    var failWrites = false
    var failDeletes = false
    private var next = 0L
    override fun startTrip(startedAt: Long): Long = (++next).also {
        rows[it] = Trip(it, startedAt, 0, TripStats(0.0, 0, 0))
        samples[it] = mutableListOf()
    }
    override fun addPoint(tripId: Long, p: TripPoint) {
        if (failWrites) throw IOException("disk full")
        check(rows.containsKey(tripId)) { "orphan point" }
        samples.getValue(tripId).add(p)
    }
    override fun finishTrip(tripId: Long, endedAt: Long, stats: TripStats) {
        if (failWrites) throw IOException("finish failed")
        rows[tripId] = rows.getValue(tripId).copy(endedAt = endedAt, stats = stats)
        samples.getValue(tripId).removeAll { it.t > endedAt }
    }
    override fun trips() = rows.values.filter { it.endedAt > 0 }
    override fun points(tripId: Long) = samples[tripId]?.toList().orEmpty()
    override fun unfinishedIds() = rows.values.filter { it.endedAt == 0L }.map { it.id }
    override fun lastPointTime(tripId: Long) = points(tripId).lastOrNull()?.t ?: 0
    override fun delete(tripId: Long) {
        if (failDeletes) throw IOException("delete failed")
        rows.remove(tripId)
        samples.remove(tripId)
    }
    override fun deleteAll() {
        if (failDeletes) throw IOException("delete failed")
        rows.clear()
        samples.clear()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TripRecorderTest {
    private class Ride(scope: TestScope, val store: MemoryTrips = MemoryTrips()) {
        val location = MutableStateFlow(LocationState())
        val enabled = MutableStateFlow(true)
        val recorder = TripRecorder(store, scope.backgroundScope, location, enabled, StandardTestDispatcher(scope.testScheduler))
    }

    private fun TestScope.drive(ride: Ride, seconds: IntRange, speedKmh: Int = 36, step: Double = 0.00009) {
        for (sec in seconds) {
            ride.location.value = LocationState(fixAtMs = sec * 1000L, speedKmh = speedKmh, lat = 0.0, lon = sec * step)
            runCurrent()
        }
    }

    private fun finishedTrip(store: MemoryTrips, id: Long, startedAt: Long = 1_000L) {
        store.rows[id] = Trip(id, startedAt, startedAt + 60_000, TripStats(400.0, 60_000, 40))
        store.samples[id] = mutableListOf(TripPoint(startedAt, 0.0, 0.0, 20))
    }

    @Test fun liveStatsUseTheSavedTripRulesAndResetBetweenRides() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..2)
        assertNull(ride.recorder.liveTrip.value)
        drive(ride, 3..74)
        drive(ride, 115..120)
        val live = requireNotNull(ride.recorder.liveTrip.value)
        assertEquals(117_000L, live.elapsedMs)
        val expected = TripMath.compute(ride.store.points(1))
        assertEquals(expected.distanceM, live.distanceM, 0.001)
        assertEquals(76_000L, expected.movingMs)
        assertEquals(expected.avgKmh, live.avgKmh)
        assertTrue(ride.recorder.finishCurrent())
        assertNull(ride.recorder.liveTrip.value)
        drive(ride, 121..123)
        assertEquals(LiveTripStats(0.0, 0L, 0), ride.recorder.liveTrip.value)
        ride.enabled.value = false
        runCurrent()
        assertNull(ride.recorder.liveTrip.value)
    }

    @Test fun gpsWhileDisabledStoresNothingAndOnlyThreeFreshReadingsAtEightStartRecording() = runTest {
        val ride = Ride(this)
        ride.enabled.value = false
        runCurrent()
        drive(ride, 1..75)
        assertTrue(ride.store.rows.isEmpty())
        assertTrue(ride.store.samples.isEmpty())
        assertNull(ride.recorder.outcome.value)
        ride.enabled.value = true
        runCurrent()
        drive(ride, 76..77, speedKmh = 8)
        assertFalse(ride.recorder.recording.value)
        drive(ride, 78..78, speedKmh = 7)
        drive(ride, 79..80, speedKmh = 8)
        assertFalse(ride.recorder.recording.value)
        drive(ride, 81..81, speedKmh = 8)
        assertEquals(81_000L, ride.store.points(1).single().t)
    }

    @Test fun discardReportsOnlyTheFailedMinimumsAfterDeletingThePoints() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..63, speedKmh = 8, step = 0.00002)
        assertTrue(ride.recorder.finishCurrent())
        assertEquals(TripOutcome.Discarded.DISTANCE, ride.recorder.outcome.value)
        drive(ride, 64..110)
        assertTrue(ride.recorder.finishCurrent())
        assertEquals(TripOutcome.Discarded.MOVING_TIME, ride.recorder.outcome.value)
        drive(ride, 111..120)
        assertTrue(ride.recorder.finishCurrent())
        assertEquals(TripOutcome.Discarded.BOTH, ride.recorder.outcome.value)
        assertTrue(ride.store.rows.isEmpty())
        assertTrue(ride.store.samples.isEmpty())
    }

    @Test fun savedSummaryMatchesStoredTripAndExcludesTheFinalStop() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..33)
        drive(ride, 34..43, speedKmh = 0)
        drive(ride, 44..73)
        drive(ride, 74..76, speedKmh = 0)
        assertTrue(ride.recorder.finishCurrent())
        val saved = ride.store.trips().single()
        assertEquals(70_000L, saved.durationMs)
        assertEquals(60_000L, saved.stats.movingMs)
        assertTrue(saved.stats.distanceM >= 300.0)
        assertEquals(TripOutcome.Saved(saved), ride.recorder.outcome.value)
        assertTrue(ride.recorder.delete(saved.id))
        assertNull(ride.recorder.outcome.value)
    }

    @Test fun finishingFailureOrDiscardFailureNeverReportsSuccess() = runTest {
        for (short in listOf(true, false)) {
            val ride = Ride(this)
            runCurrent()
            drive(ride, if (short) 1..10 else 1..75)
            ride.store.failDeletes = true
            ride.store.failWrites = true
            assertFalse(ride.recorder.finishCurrent())
            assertTrue(ride.recorder.error.value)
            assertNull(ride.recorder.outcome.value)
            assertTrue(ride.store.points(1).isNotEmpty())
        }
    }

    @Test fun aLaterStorageFailureClearsThePreviousSummary() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..75)
        assertTrue(ride.recorder.finishCurrent())
        assertNotNull(ride.recorder.outcome.value)
        ride.store.failDeletes = true
        assertFalse(ride.recorder.deleteAllTrips())
        assertNull(ride.recorder.outcome.value)
    }

    @Test fun disablingRecordingWithoutAnotherGpsFixClosesTheTripImmediately() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..75)
        assertTrue(ride.recorder.recording.value)
        ride.enabled.value = false
        runCurrent()
        assertFalse(ride.recorder.recording.value)
        drive(ride, 76..100)
        assertEquals(1, ride.store.trips().size)
        assertEquals(73, ride.store.points(1).size)
    }

    @Test fun gpsLossForSeveralMinutesSeparatesRidesAndStartStreaks() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..75)
        drive(ride, 600..600)
        assertEquals(1, ride.store.trips().size)
        assertNotNull(ride.recorder.outcome.value)
        assertFalse(ride.recorder.recording.value)
        drive(ride, 601..602)
        assertTrue(ride.recorder.recording.value)
        assertNull(ride.recorder.outcome.value)
        assertEquals(602_000L, ride.store.points(2).single().t)
    }

    @Test fun widelySpacedMovingFixesDoNotStartATrip() = runTest {
        val ride = Ride(this)
        runCurrent()
        for (sec in listOf(1, 20, 40)) drive(ride, sec..sec)
        assertFalse(ride.recorder.recording.value)
        assertTrue(ride.store.rows.isEmpty())
    }

    @Test fun deletingAllDuringRecordingDoesNotLeaveAnActiveIdOrOrphanPoints() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..75)
        assertTrue(ride.recorder.deleteAll())
        assertFalse(ride.recorder.recording.value)
        drive(ride, 76..78)
        assertTrue(ride.recorder.recording.value)
        assertEquals(1, ride.store.rows.size)
        assertEquals(78_000L, ride.store.points(2).single().t)
    }

    @Test fun writeFailureStopsRecordingAndIsReportedWithoutCrashingCollector() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..10)
        ride.store.failWrites = true
        drive(ride, 11..12)
        assertTrue(ride.recorder.error.value)
        assertFalse(ride.recorder.recording.value)
        assertEquals(1, ride.store.rows.size)
    }

    @Test fun unfinishedRideIsRecoveredAfterProcessRestart() = runTest {
        val store = MemoryTrips()
        val id = store.startTrip(1_000)
        for (sec in 1..75) store.addPoint(id, TripPoint(sec * 1000L, 0.0, sec * 0.00009, 36))
        val ride = Ride(this, store)
        runCurrent()
        assertEquals(75_000L, store.trips().single().endedAt)
        assertFalse(ride.recorder.recording.value)
        assertNull(ride.recorder.outcome.value)
    }

    @Test fun duplicateAndReorderedFixesAreNotPersisted() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..10)
        drive(ride, 9..10)
        assertEquals((3..10).map { it * 1000L }, ride.store.points(1).map { it.t })
    }

    @Test fun explicitFinishFlushesTheCurrentRideWithoutWaitingForAnotherFix() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..75)
        assertTrue(ride.recorder.finishCurrent())
        assertFalse(ride.recorder.recording.value)
        assertEquals(75_000L, ride.store.trips().single().endedAt)
        val version = ride.recorder.version.value
        assertTrue(ride.recorder.finishCurrent())
        assertEquals(version, ride.recorder.version.value)
    }

    @Test fun deletingATripReportsSuccessAndOnlyRemovesThatTrip() = runTest {
        val store = MemoryTrips()
        finishedTrip(store, 1)
        finishedTrip(store, 2, startedAt = 2_000L)
        val ride = Ride(this, store)
        runCurrent()
        val version = ride.recorder.version.value

        assertTrue(ride.recorder.delete(1))
        assertFalse(store.rows.containsKey(1))
        assertFalse(store.samples.containsKey(1))
        assertTrue(store.rows.containsKey(2))
        assertTrue(store.samples.containsKey(2))
        assertEquals(version + 1, ride.recorder.version.value)
    }

    @Test fun failedDeleteReportsFailureAndKeepsTheStoredRide() = runTest {
        val store = MemoryTrips()
        finishedTrip(store, 1)
        val ride = Ride(this, store)
        runCurrent()
        ride.store.failDeletes = true
        val version = ride.recorder.version.value

        assertFalse(ride.recorder.delete(1))
        assertTrue(store.rows.containsKey(1))
        assertTrue(store.samples.getValue(1).isNotEmpty())
        assertTrue(ride.recorder.error.value)
        assertEquals(version, ride.recorder.version.value)
    }

    @Test fun deletingAnotherTripWhileRecordingKeepsTheActiveRide() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..10)
        assertTrue(ride.recorder.recording.value)
        finishedTrip(ride.store, 99)

        assertTrue(ride.recorder.delete(99))
        assertTrue(ride.recorder.recording.value)
        drive(ride, 11..11)
        assertEquals(11_000L, ride.store.points(1).last().t)
    }

    @Test fun failedDeleteOfTheActiveTripKeepsItsRowForRecoveryAndStopsRecording() = runTest {
        val ride = Ride(this)
        runCurrent()
        drive(ride, 1..10)
        val active = ride.store.rows.keys.single()
        ride.store.failDeletes = true

        assertFalse(ride.recorder.delete(active))
        assertTrue(ride.recorder.error.value)
        assertFalse(ride.recorder.recording.value)
        assertTrue(ride.store.rows.containsKey(active))
        assertTrue(ride.store.points(active).isNotEmpty())
    }

    @Test fun failedDeleteAllReportsFailureAndKeepsEveryStoredRide() = runTest {
        val store = MemoryTrips()
        finishedTrip(store, 1)
        finishedTrip(store, 2, startedAt = 2_000L)
        val ride = Ride(this, store)
        runCurrent()
        ride.store.failDeletes = true
        val version = ride.recorder.version.value

        assertFalse(ride.recorder.deleteAll())
        assertTrue(store.rows.containsKey(1))
        assertTrue(store.rows.containsKey(2))
        assertTrue(store.samples.containsKey(1))
        assertTrue(store.samples.containsKey(2))
        assertTrue(ride.recorder.error.value)
        assertEquals(version, ride.recorder.version.value)
    }
}
