package com.ridedeck.app.data

/** Route-scoped Turkish prompts. Only structured manoeuvre data may select a recording. */
internal class KoreGuidance(
    private val voice: Speaker,
    private val inCall: () -> Boolean,
    private val cue: () -> Unit,
) {
    private class Prompt {
        var farPassed = false
        var nearAtMs: Long? = null
        var finished = false
    }

    private val prompts = mutableMapOf<Int, Prompt>()
    private var missed = -1
    private var playing = -1

    fun reset() {
        prompts.clear()
        missed = -1
        playing = -1
    }

    /** A rejected fix invalidates a turn, but must not cut off an independently confirmed status. */
    fun cancelTurn() {
        if (playing >= 0) voice.stopKore()
        playing = -1
    }

    fun invalidate() {
        voice.stopKore()
        playing = -1
        missed = -1
    }

    fun status(id: String) {
        playing = -1
        if (!inCall()) voice.speakKore(listOf(id))
    }

    fun arrive(state: NavUi, route: Route) {
        if (state.destination == null) return
        val stop = state.finalDestination != null || route.maneuvers.lastOrNull()?.isStop == true
        status(if (stop) "stop_arrived" else "arrived")
    }

    fun onMatch(
        state: NavUi, route: Route, index: Int, segment: Int, distanceM: Double,
        fix: LocationState, speedMps: Double, miles: Boolean,
    ) {
        val calling = inCall()
        if (playing != index || calling) cancelTurn()
        if (missed != index) missed = -1
        val step = route.maneuvers[index]
        if (step.beginIndex <= segment || step.beginIndex !in route.shape.indices || !distanceM.isFinite() || distanceM < 0) return
        // A fix can land just beyond the stop, on the first segment of the next leg.
        val previous = state.maneuverIndex
        if (previous < index && state.destination != null && prompts[previous]?.finished == false) {
            val stop = route.maneuvers[previous]
            if (stop.isStop && stop.type in 4..6 && stop.beginIndex <= segment &&
                Geo.distance(GeoPoint(fix.lat, fix.lon), route.shape[stop.beginIndex]) <= NavigationController.ARRIVAL_M) {
                prompts.getValue(previous).finished = true
                status("stop_arrived")
                return
            }
        }
        val prompt = prompts.getOrPut(index) { Prompt() }
        val catchUp = missed == index && !calling
        if (prompt.finished && !catchUp) return

        val arrival = step.type in 4..6
        val exit = step.type == 27
        val action = when {
            arrival -> {
                if (state.destination == null || (!step.isStop && index != route.maneuvers.lastIndex)) return
                if (step.isStop && distanceM <= NavigationController.ARRIVAL_M) {
                    prompt.finished = true
                    missed = -1
                    status("stop_arrived")
                    return
                }
                when {
                    step.isStop || state.finalDestination != null -> "stop_ahead"
                    step.type == 5 -> "ahead_right"
                    step.type == 6 -> "ahead_left"
                    else -> "ahead"
                }
            }
            exit -> {
                // The driver must already have passed the entry on this route.
                val entry = route.maneuvers.getOrNull(index - 1) ?: return
                if (step.isStop || entry.type != 26 || entry.isStop || entry.beginIndex > segment ||
                    distanceM > PromptSchedule.nowM(speedMps)) return
                "circle_out"
            }
            else -> turn(step) ?: return
        }

        if (!arrival && !exit && !prompt.farPassed && distanceM < PromptSchedule.alertM(speedMps)) {
            prompt.farPassed = true
            if (!miles && !calling && PromptSchedule.alertWorthIt(distanceM, speedMps)) {
                val metres = SpokenDistance.roundMetres(distanceM)
                if (metres in 150..2000) {
                    playing = index
                    voice.speakKore(listOf("d_$metres", action))
                }
            }
        }

        if (distanceM >= PromptSchedule.nearM(speedMps)) return
        val nearAt = prompt.nearAtMs
        val remainingMs = when {
            !fix.hasSpeed || speedMps < 0 -> null
            distanceM == 0.0 -> 0.0
            speedMps == 0.0 -> Double.POSITIVE_INFINITY
            else -> distanceM * 1000 / speedMps
        }
        if (nearAt == null || catchUp) {
            prompt.nearAtMs = fix.fixAtMs
            if (calling) {
                missed = index
                cue()
                return
            }
            missed = -1
            val chain = if (!arrival && !exit && remainingMs != null) chain(route, index, action, remainingMs) else null
            playing = index
            voice.speakKore(chain ?: listOf(action))
            return
        }

        if (arrival || exit || step.type == 26 || distanceM > PromptSchedule.nowM(speedMps) ||
            fix.fixAtMs - nearAt < PromptSchedule.NOW_MIN_GAP_MS) return
        prompt.finished = true
        if (calling) {
            cue()
        } else if (remainingMs != null && fits(listOf(action), remainingMs)) {
            playing = index
            voice.speakKore(listOf(action))
        }
    }

    private fun chain(route: Route, index: Int, action: String, remainingMs: Double): List<String>? {
        val step = route.maneuvers[index]
        val following = route.maneuvers.getOrNull(index + 1) ?: return null
        if (!(step.lengthM > 0 && step.lengthM < NavigationController.THEN_M) ||
            following.beginIndex <= step.beginIndex || following.beginIndex !in route.shape.indices) return null
        val second = turn(following) ?: return null
        val clips = listOf(action, "then", second)
        return clips.takeIf { fits(it, remainingMs) }
    }

    // A device may fall back to normal speed when it cannot speed up the output.
    private fun fits(clips: List<String>, remainingMs: Double) =
        KoreClips.durationMs(clips) <= remainingMs * voice.guidanceRate.coerceIn(0.75f, 1f)

    companion object {
        /** Deliberately excludes arrivals, roundabout exits, departures and name changes. */
        fun turn(step: Maneuver): String? {
            if (step.isStop) return null
            return when (step.type) {
                8 -> "straight"
                9 -> "slight_right"
                10 -> "right"
                11 -> "sharp_right"
                12 -> "uturn_right"
                13 -> "uturn_left"
                14 -> "sharp_left"
                15 -> "left"
                16 -> "slight_left"
                17 -> "ramp"
                18 -> "ramp_right"
                19 -> "ramp_left"
                20 -> "exit_right"
                21 -> "exit_left"
                22 -> "keep_straight"
                23 -> "keep_right"
                24 -> "keep_left"
                25 -> "merge"
                26 -> if (step.roundaboutExit in 1..12) "circle_${step.roundaboutExit}" else "circle_in"
                28 -> "ferry_in"
                29 -> "ferry_out"
                37 -> "merge_right"
                38 -> "merge_left"
                else -> null
            }
        }
    }
}
