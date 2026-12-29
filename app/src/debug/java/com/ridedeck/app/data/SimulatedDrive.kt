package com.ridedeck.app.data

import com.ridedeck.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.ceil

/** A single screen owns this replay. Its fixes never leave the two display flows. */
internal class SimulatedDrive(
    val route: Route,
    destination: Place,
    private val voice: Speaker,
    private val scope: CoroutineScope,
    text: (Int) -> String,
) {
    private val guidance = KoreGuidance(voice, inCall = { false }, cue = {})
    private val state = MutableStateFlow(
        NavUi(
            route = route,
            destination = destination,
            stops = route.stopIndices.mapNotNull { i ->
                route.shape.getOrNull(i)?.let { Place(text(R.string.selected_place), "", it) }
            },
        ),
    )
    private val fix = MutableStateFlow(LocationState())
    val ui: StateFlow<NavUi> = state
    val location: StateFlow<LocationState> = fix

    private var job: Job? = null
    private var stopped = false

    fun start() {
        if (job != null || stopped || !voice.usesKore || !route.isUsable() ||
            route.stopIndices.any { it !in route.shape.indices }) return
        job = scope.launch {
            var travelled = 0.0
            val total = route.cumulative.last()
            while (voice.usesKore) {
                publish(travelled)
                if (travelled == total) return@launch
                delay(1_000L)
                travelled = (travelled + SPEED_MPS).coerceAtMost(total)
            }
            stop()
        }
    }

    fun stop() {
        if (stopped) return
        stopped = true
        job?.cancel()
        if (state.value.navigating || state.value.arrived) guidance.invalidate()
        if (state.value.navigating) {
            state.value = state.value.copy(navigating = false, termination = NavigationTermination.USER_CANCELLED)
        }
    }

    private fun publish(travelled: Double) {
        val before = state.value
        val cumulative = route.cumulative
        val remaining = cumulative.last() - travelled
        val arrived = remaining == 0.0
        // Advance past repeated vertices, including those shared by two legs.
        var segment = before.progressIndex
        while (segment < route.shape.lastIndex - 1 && cumulative[segment + 1] <= travelled) segment++
        val fraction = if (arrived) 1.0 else
            (travelled - cumulative[segment]) / (cumulative[segment + 1] - cumulative[segment])
        val point = Geo.pointAt(route.shape, cumulative, travelled)
        val sample = LocationState(
            lat = point.lat, lon = point.lon, fixAtMs = System.currentTimeMillis(), accuracyM = 5,
            speedMps = if (arrived) 0f else SPEED_MPS.toFloat(),
            speedKmh = if (arrived) 0 else (SPEED_MPS * 3.6).toInt(),
            bearing = if (arrived) null else Geo.bearing(route.shape[segment], route.shape[segment + 1]).toFloat(),
        )
        var next = before.maneuverIndex
        while (next < route.maneuvers.lastIndex && route.maneuvers[next].beginIndex <= segment) next++
        var passed = before.stopsPassed
        while (passed < route.stopIndices.size && route.stopIndices[passed] <= segment) passed++
        val distance = (cumulative[route.maneuvers[next].beginIndex] - travelled).coerceAtLeast(0.0)
        if (arrived) {
            guidance.arrive(before, route)
        } else {
            guidance.onMatch(before, route, next, segment, distance, sample, SPEED_MPS, miles = false)
        }
        fix.value = sample
        state.value = before.copy(
            navigating = !arrived, arrived = arrived,
            termination = if (arrived) NavigationTermination.ARRIVED else NavigationTermination.NONE,
            progressIndex = segment, progressFraction = fraction, maneuverIndex = next,
            stopsPassed = passed, distToNextM = distance.toInt(),
            remainingM = remaining.toInt(), remainingS = ceil(remaining / SPEED_MPS).toInt(),
        )
    }

    private companion object {
        const val SPEED_MPS = 14.0
    }
}
