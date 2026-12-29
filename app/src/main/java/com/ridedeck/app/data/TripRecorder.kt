package com.ridedeck.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In-memory feedback for the last completed recording. Never keeps GPS points. */
internal sealed interface TripOutcome {
    data class Saved(val trip: Trip) : TripOutcome
    enum class Discarded : TripOutcome { DISTANCE, MOVING_TIME, BOTH }
}

/**
 * Records rides automatically: a trip starts after [START_FIXES] consecutive fixes at or above [START_KMH] and
 * ends after [STOP_AFTER_MS] without movement. Trips too short to mean anything are discarded.
 * Points are written as they arrive, so a killed process loses at most the last fix; unfinished
 * trips are closed the next time the recorder starts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TripRecorder(
    private val store: TripStorage,
    scope: CoroutineScope,
    location: StateFlow<LocationState>,
    private val enabled: StateFlow<Boolean>,
    private val io: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    private val mutex = Mutex()
    val error = MutableStateFlow(false)

    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording
    private val _liveTrip = MutableStateFlow<LiveTripStats?>(null)
    val liveTrip: StateFlow<LiveTripStats?> = _liveTrip
    private var liveTotals = TripMath.Accumulator()
    private var liveStart = 0L

    private fun addLivePoint(point: TripPoint) {
        liveTotals.add(point)
        val stats = liveTotals.stats
        _liveTrip.value = LiveTripStats(stats.distanceM, point.t - liveStart, stats.avgKmh)
    }

    private fun resetRecording() {
        tripId = null
        _recording.value = false
        _liveTrip.value = null
        liveTotals = TripMath.Accumulator()
        startStreak = 0
    }

    private val _outcome = MutableStateFlow<TripOutcome?>(null)
    internal val outcome: StateFlow<TripOutcome?> = _outcome

    /** Bumped whenever the list of trips changes. */
    val version = MutableStateFlow(0)

    private var tripId: Long? = null
    private var startStreak = 0
    private var lastFixAt = 0L
    private var lastMovingAt = 0L

    init {
        scope.launch {
            val ready = mutex.withLock {
                storageAction {
                    withContext(io) {
                        store.unfinishedIds().forEach { finish(it, store.lastPointTime(it)) }
                        backfillSpeedMemory()
                    }
                }
            }
            if (!ready) return@launch
            version.value++
            combine(location, enabled) { fix, _ -> fix }.collect { fix ->
                mutex.withLock { if (!error.value) storageAction { onFix(fix) } }
            }
        }
    }

    private suspend fun storageAction(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Stop after a disk/database failure. Unfinished rows are recovered on the next start.
        _outcome.value = null
        error.value = true
        resetRecording()
        false
    }

    private suspend fun onFix(fix: LocationState) {
        if (!enabled.value) {
            tripId?.let { end(it, lastMovingAt) }
            startStreak = 0
            lastFixAt = fix.fixAtMs
            return
        }
        if (fix.fixAtMs == 0L || fix.fixAtMs <= lastFixAt || fix.gpsProviderEnabled == false || fix.locationPermissionGranted == false) return
        if (lastFixAt > 0L && fix.fixAtMs - lastFixAt > STOP_AFTER_MS) {
            tripId?.let { end(it, lastMovingAt) }
            startStreak = 0
        }
        if (fix.fixAtMs - lastFixAt > LocationFixPolicy.MAX_AGE_MS) startStreak = 0
        lastFixAt = fix.fixAtMs
        val point = TripPoint(fix.fixAtMs, fix.lat, fix.lon, fix.speedKmh)
        val active = tripId
        if (active == null) {
            startStreak = if (fix.speedKmh >= START_KMH) startStreak + 1 else 0
            if (startStreak >= START_FIXES) {
                startStreak = 0
                val id = withContext(io) { store.startTrip(point.t).also { store.addPoint(it, point) } }
                tripId = id
                lastMovingAt = point.t
                _outcome.value = null
                liveStart = point.t
                addLivePoint(point)
                _recording.value = true
            }
            return
        }
        withContext(io) { store.addPoint(active, point) }
        if (fix.speedKmh >= MOVING_KMH) lastMovingAt = point.t
        if (point.t - lastMovingAt > STOP_AFTER_MS) end(active, lastMovingAt) else addLivePoint(point)
    }

    private suspend fun end(id: Long, endedAt: Long) {
        resetRecording()
        _outcome.value = withContext(io) { finish(id, endedAt) }
        version.value++
    }

    /** Flush before a user-ended foreground session releases its notification/process priority. */
    suspend fun finishCurrent(): Boolean = mutex.withLock {
        startStreak = 0
        storageAction { tripId?.let { end(it, lastMovingAt) } } && !error.value
    }

    /** Runs on [io]. Trips that are too short are discarded. */
    private fun finish(id: Long, endedAt: Long): TripOutcome {
        val all = store.points(id)
        // The minutes spent standing still before the trip was closed are not part of the ride.
        val points = all.filter { it.t <= endedAt }.ifEmpty { all }
        val stats = TripMath.compute(points)
        val started = points.firstOrNull()?.t ?: endedAt
        val shortDistance = stats.distanceM < MIN_DISTANCE_M
        val shortMovement = stats.movingMs < MIN_MOVING_MS
        if (shortDistance || shortMovement) {
            store.delete(id)
            return when {
                shortDistance && shortMovement -> TripOutcome.Discarded.BOTH
                shortDistance -> TripOutcome.Discarded.DISTANCE
                else -> TripOutcome.Discarded.MOVING_TIME
            }
        }
        val end = maxOf(endedAt, started + 1)
        store.finishTrip(id, end, stats)
        recordSpeedMemory(id, points)
        return TripOutcome.Saved(Trip(id, started, end, stats))
    }

    /** Backfills speed memory once after upgrading an existing database that already holds finished trips. */
    private fun backfillSpeedMemory() {
        runCatching {
            if (store.hasSpeedMemory()) return
            val existing = store.trips()
            if (existing.isEmpty()) return
            val cutoffMs = System.currentTimeMillis() - SpeedMemory.RETENTION_DAYS * 86_400_000L
            for (trip in existing) {
                if (trip.endedAt < cutoffMs) continue
                val pts = store.points(trip.id)
                val samples = SpeedMemory.extract(trip.id, pts)
                if (samples.isNotEmpty()) store.saveSpeedSamples(samples)
            }
        }
    }

    /** Never turns a speed-memory write issue into a trip-recording failure. */
    private fun recordSpeedMemory(tripId: Long, points: List<TripPoint>) {
        runCatching {
            val samples = SpeedMemory.extract(tripId, points)
            if (samples.isNotEmpty()) {
                store.saveSpeedSamples(samples)
                val minDay = java.time.LocalDate.now().toEpochDay() - SpeedMemory.RETENTION_DAYS
                store.pruneSpeedMemory(minDay)
            }
        }
    }

    /** Returns true only when the storage delete completed; failures keep the stored ride. */
    suspend fun delete(id: Long): Boolean = mutex.withLock {
        val deleted = storageAction { withContext(io) { store.delete(id) } }
        if (deleted) {
            if ((_outcome.value as? TripOutcome.Saved)?.trip?.id == id) _outcome.value = null
            if (tripId == id) resetRecording()
            version.value++
        }
        deleted
    }

    /** Returns true only when every stored ride was deleted; failures keep the stored rides. */
    suspend fun deleteAllTrips(): Boolean = mutex.withLock {
        val deleted = storageAction { withContext(io) { store.deleteAll() } }
        if (deleted) {
            _outcome.value = null
            resetRecording()
            version.value++
        }
        deleted
    }

    /** Historical name for [deleteAllTrips]; kept so existing callers keep working. */
    suspend fun deleteAll(): Boolean = deleteAllTrips()

    // An optional read must not block the recorder mutex or turn a read error into a recording failure.
    internal suspend fun compareHistory(route: Route): RouteHistory? = withContext(Dispatchers.IO) {
        compareRouteHistory(route, store.trips(), store::points, System.currentTimeMillis())
    }

    // Fast indexed lookup against persistent speed memory; never blocks trip recording or throws.
    internal suspend fun estimateRouteSpeed(route: Route, nowMs: Long = System.currentTimeMillis()): RouteSpeedProfile? =
        withContext(Dispatchers.IO) {
            runCatching {
                SpeedMemory.estimate(route, nowMs, store::speedSamples)
            }.getOrNull()
        }

    suspend fun trips(): List<Trip> = mutex.withLock {
        var result = emptyList<Trip>()
        storageAction { result = withContext(io) { store.trips() } }
        result
    }

    // Preview failures are non-fatal and must never cancel an active recording. Build on demand
    // off the main thread, independently of the recorder mutex, like the history comparison.
    internal suspend fun preview(id: Long): TripTrace? = withContext(io) {
        try {
            TripTrace.from(store.points(id), maxPoints = 180).takeIf { it.pointCount > 0 }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    suspend fun points(id: Long): List<TripPoint> = mutex.withLock {
        var result = emptyList<TripPoint>()
        storageAction { result = withContext(io) { store.points(id) } }
        result
    }

    companion object {
        const val START_KMH = 8
        const val START_FIXES = 3
        const val MOVING_KMH = 2
        const val STOP_AFTER_MS = 3 * 60_000L
        const val MIN_DISTANCE_M = 300.0
        const val MIN_MOVING_MS = 60_000L
    }
}
