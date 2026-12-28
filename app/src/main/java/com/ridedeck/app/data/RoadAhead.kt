package com.ridedeck.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RoadEventKind { CURVE, LIMIT, TUNNEL, TOLL }

/** The next thing on the road the driver should know about. */
data class RoadEvent(
    val kind: RoadEventKind,
    val distanceM: Int,
    val limitKmh: Int? = null,
    /** Which way a [RoadEventKind.CURVE] goes. */
    val bendsRight: Boolean = true,
)

/** The posted limit at the matched position; [kmh] is null where OpenStreetMap has none. */
data class RouteLimit(val kmh: Int?)

/** Pure choice of what to show and when, so the thresholds are tested without a phone. */
object RoadAheadMath {
    const val CURVE_VOICE_MARGIN_KMH = 10
    private const val REACTION_S = 5.0
    private const val BRAKE_MPS2 = 2.0

    /** Metres needed to hear the warning and slow down gently from [speedMps] to the bend's comfortable speed. */
    fun slowDownM(speedMps: Double, comfortKmh: Int): Double {
        val target = comfortKmh / 3.6
        return speedMps * REACTION_S + ((speedMps * speedMps - target * target) / (2 * BRAKE_MPS2)).coerceAtLeast(0.0)
    }

    /** The next bend taken too fast at the current speed; bends the driver is slow enough for stay silent. */
    fun curve(curves: List<SharpCurve>, travelledM: Double, speedMps: Double, marginKmh: Int = 0): SharpCurve? = curves.firstOrNull { c ->
        val ahead = c.fromM - travelledM
        ahead > 0 && speedMps * 3.6 > c.comfortKmh + marginKmh && ahead <= slowDownM(speedMps, c.comfortKmh)
    }

    fun next(profile: RoadProfile?, curves: List<SharpCurve>, travelledM: Double, speedMps: Double, showLimits: Boolean): RoadEvent? {
        // Slowing down for a bend is the only one of these that cannot wait.
        curve(curves, travelledM, speedMps)?.let { return RoadEvent(RoadEventKind.CURVE, (it.fromM - travelledM).toInt(), bendsRight = it.right) }
        if (profile == null) return null
        fun ahead(items: List<RoadStretch>, windowM: Double) = items.firstOrNull { it.fromM > travelledM && it.fromM - travelledM <= windowM }
        val now = profile.limitAt(travelledM)
        val drop = if (!showLimits || now == null) null else ahead(
            profile.limits.filter { it.limitKmh!! < now && it.toM - it.fromM >= LIMIT_MIN_M }, maxOf(250.0, speedMps * 15),
        )
        return listOfNotNull(
            drop?.let { RoadEvent(RoadEventKind.LIMIT, (it.fromM - travelledM).toInt(), it.limitKmh) },
            ahead(profile.tunnels, maxOf(400.0, speedMps * 25))?.let { RoadEvent(RoadEventKind.TUNNEL, (it.fromM - travelledM).toInt()) },
            ahead(profile.tolls, maxOf(1_000.0, speedMps * 60))?.let { RoadEvent(RoadEventKind.TOLL, (it.fromM - travelledM).toInt()) },
        ).minByOrNull { it.distanceM }
    }

    /** Shorter pieces are usually a junction, not a new limit. */
    private const val LIMIT_MIN_M = 150.0
}

/**
 * Follows the guided route: loads its [RoadProfile] once, keeps [event] and [limit] at the driver's position and calls
 * [onCurve] once per bend that is coming up too fast. Without a profile (offline, unmapped) bends still work.
 */
class RoadAheadController(
    private val scope: CoroutineScope,
    nav: StateFlow<NavUi>,
    private val location: StateFlow<LocationState>,
    private val showLimits: () -> Boolean = { true },
    private val source: RoadProfileSource = RoadProfileRepository(),
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    private val onCurve: () -> Unit,
) {
    private val _event = MutableStateFlow<RoadEvent?>(null)
    val event: StateFlow<RoadEvent?> = _event

    /** Null while the route's own limits cannot be trusted: not loaded, or the vehicle is away from the route. */
    @Volatile var limit: RouteLimit? = null
        private set

    private var route: Route? = null
    private var profile: RoadProfile? = null
    private var curves: List<SharpCurve> = emptyList()
    private var warned = HashSet<SharpCurve>()
    private var loading: Job? = null

    private var lastVoiceAtMs = 0L

    init {
        scope.launch { nav.collect { onNav(it) } }
        // The guidance state stands still while the vehicle leaves the route; the position still has to be checked.
        scope.launch { location.collect { onNav(nav.value) } }
    }

    private fun onNav(ui: NavUi) {
        val current = ui.route?.takeIf { ui.navigating && it.shape.size >= 2 }
        if (current !== route) load(current)
        if (current == null) return
        val fix = location.value
        val i = ui.progressIndex.coerceIn(0, current.shape.size - 2)
        val a = current.shape[i]
        val b = current.shape[i + 1]
        val f = ui.progressFraction.coerceIn(0.0, 1.0)
        val matched = GeoPoint(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
        val onRoute = !ui.rerouting && fix.fixAtMs > 0L && Geo.distance(matched, GeoPoint(fix.lat, fix.lon)) <= ON_ROUTE_M
        if (!onRoute) {
            limit = null
            _event.value = null
            return
        }
        val travelled = current.cumulative[i] + f * (current.cumulative[i + 1] - current.cumulative[i])
        val speedMps = fix.speedKmh / 3.6
        limit = profile?.let { RouteLimit(it.limitAt(travelled)) }
        _event.value = RoadAheadMath.next(profile, curves, travelled, speedMps, showLimits())
        // On a winding road one warning covers the next bends too; a driver who stays too fast hears it again.
        if (fix.fixAtMs - lastVoiceAtMs in 0 until VOICE_GAP_MS) return
        RoadAheadMath.curve(curves, travelled, speedMps, RoadAheadMath.CURVE_VOICE_MARGIN_KMH)?.let {
            if (warned.add(it)) {
                lastVoiceAtMs = fix.fixAtMs
                onCurve()
            }
        }
    }

    private fun load(next: Route?) {
        loading?.cancel()
        route = next
        profile = null
        curves = emptyList()
        warned = HashSet()
        limit = null
        _event.value = null
        if (next == null) return
        loading = scope.launch {
            curves = withContext(compute) { RoadCurves.find(next) }
            // Leaves the public server a pause after the route request itself, and skips routes replaced right away.
            delay(REQUEST_GAP_MS)
            repeat(ATTEMPTS) { attempt ->
                source.profile(next).onSuccess { profile = it; return@launch }
                delay(RETRY_MS * (attempt + 1))
            }
        }
    }

    private companion object {
        /** The guidance state can be one fix behind the position, about 40 m on a motorway. */
        const val ON_ROUTE_M = 80.0
        const val VOICE_GAP_MS = 15_000L
        const val REQUEST_GAP_MS = 1_000L
        const val ATTEMPTS = 3
        const val RETRY_MS = 30_000L
    }
}
