package com.ridedeck.app.data

import com.ridedeck.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class NavigationTermination { NONE, USER_CANCELLED, ARRIVED, LOCATION_DISABLED, LOCATION_PERMISSION_REVOKED, TRACKING_ERROR }

data class CachedRoutePreview(
    val destination: Place,
    val remainingStops: List<Place>,
    val options: RouteOptions,
    val route: Route,
)

/** Explicit driver route commands that can invalidate a pending startup record. */
enum class RouteChoiceReason { DESTINATION, ADD_STOP, REMOVE_STOP, ALTERNATIVE, OPTIONS, CACHED_REFRESH, START, STOP }

data class NavUi(
    val query: String = "",
    val results: List<Place> = emptyList(),
    val searching: Boolean = false,
    val destination: Place? = null,
    /** Set while heading for a fuel stop: where the trip continues afterwards. */
    val finalDestination: Place? = null,
    /** Intermediate stops in order, between the start and [destination]; the first [stopsPassed] are behind the driver. */
    val stops: List<Place> = emptyList(),
    val stopsPassed: Int = 0,
    val route: Route? = null,
    /** While previewing: every route offered to this place (best first), including [route]; empty or one when there is no choice. */
    val choices: List<Route> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val navigating: Boolean = false,
    val rerouting: Boolean = false,
    /** Re-routing has failed repeatedly (offline, server down): the old route is still shown and guidance goes on along it. */
    val guidanceDegraded: Boolean = false,
    /** The arrival time differs from the plan by more than a fifth: the ride is much slower or faster than planned. */
    val etaDrift: Boolean = false,
    /** Extra time already included in the ETA, based solely on the current matched drive. */
    val slowdownS: Int = 0,
    val slowdownFixMs: Long = 0L,
    /** Recurring personal road-memory delay currently included in the preview or guidance ETA. */
    val historyDelayS: Int = 0,
    val arrived: Boolean = false,
    val maneuverIndex: Int = 0,
    /** Matched position on [route]: segment index and fraction along it; the map greys out what lies behind. */
    val progressIndex: Int = 0,
    val progressFraction: Double = 0.0,
    val distToNextM: Int = 0,
    val remainingM: Int = 0,
    val remainingS: Int = 0,
    val termination: NavigationTermination = NavigationTermination.NONE,
    /** "Did you mean": a known name close to a query that found nothing; picking it runs a search, never a route. */
    val suggestion: String? = null,
    /** Set when [results] come from a corrected spelling of the query, so the panel can say so. */
    val resultsFor: String? = null,
    /** Geometry came from the verified local cache rather than a fresh routing request. */
    val cachedRoute: Boolean = false,
    /** A cached route is currently shown as a preview; Start may be blocked by source-position safety. */
    val cachedPreview: Boolean = false,
    /** True when the driver is not close enough to the cached route start/progress; UI must disable Start. */
    val cachedPreviewStartBlocked: Boolean = false,
    /** Explicit online refresh was requested and failed; the cached route remains visible. */
    val cachedPreviewRefreshFailed: Boolean = false,
    /** A saved trip exists but its geometry is missing/invalid and validated network is unavailable. */
    val cachedRouteNeedsNetwork: Boolean = false,
    /**
     * Advisory saved-region bounds comparison for the cached route. It is metadata, not a tile count:
     * [CachedRouteMapCoverage.BOUNDS_ONLY] never means the map is downloaded and ready.
     */
    val cachedPreviewMapCoverage: CachedRouteMapCoverage = CachedRouteMapCoverage.UNKNOWN,
    /** Start was rejected because this online preview is stale or no longer starts near the driver. */
    val canRefreshPreview: Boolean = false,
    /** The visible route was requested from an approximate origin, even if GPS has since arrived. */
    val approximatePreview: Boolean = false,
    /** Start was pressed, but progress and instructions await a verified match with a live fix. */
    val approximateGuidance: Boolean = false,
) {
    /** A verified route may own a ride, persist progress and issue manoeuvre instructions. */
    val turnByTurn: Boolean get() = navigating && !approximateGuidance
}

data class FuelUi(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val stations: List<FuelStation> = emptyList(),
    val error: String? = null,
    /** True when the list covers the road ahead rather than the surroundings. */
    val alongRoute: Boolean = false,
)

/**
 * Search -> route -> turn-by-turn guidance. Matches the GPS fix to the route polyline,
 * announces manoeuvres and re-routes when the driver leaves the route. A fuel stop is routed as its
 * own short trip; arriving there offers to continue to the original destination.
 *
 * Everything outside (routing service, voice, strings, fuel lookup) is injected so the logic is
 * unit tested without Android.
 */
class NavigationController(
    private val text: (Int) -> String,
    private val scope: CoroutineScope,
    private val location: StateFlow<LocationState>,
    private val voice: Speaker,
    private val repo: Routing = RouteRepository(),
    private val fuelFinder: FuelFinder = FuelRepository(),
    initialOptions: RouteOptions = RouteOptions(),
    private val onOptionsChanged: (RouteOptions) -> Unit = {},
    private val locationUpdates: Flow<LocationState> = location,
    private val routeTimeoutMs: Long = ROUTE_TIMEOUT_MS,
    /** Saved and recent places, for fuzzy matching a mistyped query without the network. */
    private val knownPlaces: () -> List<Place> = { emptyList() },
    /** A place the driver picked as a destination (kept as a recent place when the driver allows it). */
    private val onPlaceChosen: (Place) -> Unit = {},
    /** Nominatim allows one request per second: the pause between a query and its corrected spellings. */
    private val searchGapMs: Long = SEARCH_GAP_MS,
    private val nowMs: () -> Long = System::currentTimeMillis,
    /** Optional elapsed-realtime clock for native fix age; null keeps pure unit tests on the wall clock only. */
    private val nowElapsedMs: (() -> Long)? = null,
    private val beforeStart: () -> Boolean = { true },
    /** Spoken distances follow the driver's unit choice. */
    private val miles: () -> Boolean = { false },
    /** Spoken decimal separators follow the app language, not the system locale. */
    private val locale: () -> Locale = { Locale.getDefault() },
    /** A phone call is on: spoken prompts are replaced by a vibration cue and read once the call ends (N10). */
    private val inCall: () -> Boolean = { false },
    private val cue: () -> Unit = {},
    /** Any explicit driver route command; owner decides whether a pending startup record is still current. */
    private val onUserRouteChoice: (RouteChoiceReason) -> Unit = {},
    /**
     * Saved offline-region metadata, observed while a cached preview is visible. It is bounds metadata
     * only: no value proves tile availability. An empty flow keeps the advisory UNKNOWN.
     */
    private val offlineAreas: StateFlow<List<OfflineArea>> = MutableStateFlow<List<OfflineArea>>(emptyList()),
    /** Screen-scoped origin for explicit searches, previews and foreground Start. Never a motion sample. */
    private val mapFallback: () -> MapFallback? = { null },
    /** Optional on-device speed memory estimator for automatic ETA adjustment along the full route. */
    private val routeHistoryEta: suspend (Route, Long) -> RouteSpeedProfile? = { _, _ -> null },
) {
    private val _options = MutableStateFlow(initialOptions)
    val options: StateFlow<RouteOptions> = _options
    private var routeJob: Job? = null
    private var choicesJob: Job? = null
    private var historyJob: Job? = null
    private var reverseJob: Job? = null
    private var cachedEligibilityJob: Job? = null
    private var cachedCoverageJob: Job? = null
    private var languageRefreshJob: Job? = null
    private var languageRefreshPending = false
    private var shutDown = false
    private var routeGeneration = 0L
    /** Wall clock when the currently previewed/guided route was computed; 0 for an un-stamped route. */
    private var routeComputedAtMs = 0L
    /** Only a deliberately selected destination can enter navigation from an approximate location. */
    private var userPreview = false
    /** Monotonic count of explicit route commands; startup restore must not override a driver action. */
    private var userRouteChoices = 0L
    private data class DetourRequest(val stop: Place, val final: Place, val from: GeoPoint, val generation: Long, val stopsAhead: List<Place>)

    private val _ui = MutableStateFlow(NavUi())
    val ui: StateFlow<NavUi> = _ui

    private val _fuel = MutableStateFlow(FuelUi())
    val fuel: StateFlow<FuelUi> = _fuel

    private var searchJob: Job? = null
    private var fuelJob: Job? = null
    private var trackJob: Job? = null
    private var progressIndex = 0
    private var offRouteFixes = 0
    private val spoken = HashSet<Int>()
    /** Fresh fixes whose bearing points against the matched segment; three in a row is wrong-way driving. */
    private var wrongWayFixes = 0
    private var wrongWayAnnounced = false
    /** "Re-routing" is announced once per time off the road, and a failed attempt waits before the next one. */
    private var rerouteSpoken = false
    private var nextRerouteAtMs = 0L
    /** When and how fast the last on-route match was, so a long GPS gap widens the next search (N3). */
    private var lastMatchAtMs = 0L
    private var lastMatchSpeedMps = 0.0
    /** The manoeuvre that was next on the previous fix (to notice one was just passed) and when the full instruction was spoken. */
    private var lastNext = -1
    private var lastNearAtMs = 0L
    /** Consecutive failed re-routes; at [DEGRADED_AFTER_FAILURES] the driver is told once. */
    private var rerouteFailures = 0
    /** For arriving without a precise fix: when the vehicle came to rest, and how near the end the last fix was. */
    private var stillSinceMs = 0L
    /** Remaining distance when the current standstill began; a mid-ride pause must not count as arrival. */
    private var stillRemainingM = Double.MAX_VALUE
    private var lastFixAtMs = 0L
    private var lastNearEndM = Double.MAX_VALUE
    /** Remaining route distance at the last accepted match; standstill arrival needs this to be small too. */
    private var lastRemainingM = Double.MAX_VALUE
    /** Stops the driver actually came close to (index into `route.stopIndices`). */
    private val visitedStops = HashSet<Int>()
    private val eta = EtaEstimator()
    private var routeSpeedProfile: RouteSpeedProfile? = null
    private var routeSpeedRoute: Route? = null
    /** The manoeuvre whose instruction a call swallowed; read once the call ends, if it is still ahead. */
    private var missedPrompt = -1
    private val kore = KoreGuidance(voice, inCall, cue)

    private fun here(): GeoPoint? =
        location.value.takeIf { it.hasFreshFix(nowMs(), nowElapsedMs?.invoke()) }?.let { GeoPoint(it.lat, it.lon) }

    private data class PreviewOrigin(val point: GeoPoint, val approximate: Boolean = false)

    private fun previewOrigin(allowFallback: Boolean = true): PreviewOrigin? {
        here()?.let { return PreviewOrigin(it) }
        val state = _ui.value
        if (!allowFallback || state.navigating || state.finalDestination != null) return null
        return mapFallback()?.let { PreviewOrigin(it.point, approximate = true) }
    }

    /** The direction of travel for a route request, or null when standing still (then the heading is noise). */
    private fun heading(): Double? {
        val fix = location.value
        if (!fix.hasFreshFix(nowMs(), nowElapsedMs?.invoke()) || fix.speedKmh / 3.6 < RouteMatcher.MIN_HEADING_SPEED) return null
        return fix.bearing?.toDouble()?.takeIf { it.isFinite() }
    }

    /**
     * Where the vehicle will be when the routing reply arrives: the fix moved along the heading by [REROUTE_LEAD_S]
     * seconds of travel, so the new route does not begin behind the driver.
     */
    private fun leadPoint(p: GeoPoint, fix: LocationState): GeoPoint {
        val speedMps = fix.speedKmh / 3.6
        val bearing = fix.bearing?.toDouble()?.takeIf { it.isFinite() } ?: return p
        if (speedMps < RouteMatcher.MIN_HEADING_SPEED) return p
        return Geo.offset(p, bearing, speedMps * REROUTE_LEAD_S)
    }

    fun onQueryChange(query: String) {
        searchJob?.cancel()
        _ui.update { it.copy(query = query, results = emptyList(), searching = false, error = null, suggestion = null, resultsFor = null) }
    }

    private class SearchOutcome(val places: List<Place>, val resultsFor: String? = null, val suggestion: String? = null, val failed: Boolean = false)

    private fun knownNames(): List<String> = (knownPlaces().map { it.name } + PlaceQuery.WELL_KNOWN).distinct()

    /**
     * The typed query first; when it finds nothing, very close saved or recent places, then the two or three best
     * corrected spellings one second apart, and as a last resort a "did you mean" name. Results are only listed:
     * a route starts when the driver picks one.
     */
    private suspend fun resolve(query: String): SearchOutcome {
        val first = repo.search(query, previewOrigin()?.point)
        val firstPlaces = nearestFirst(first.getOrElse { return SearchOutcome(emptyList(), failed = true) })
        if (firstPlaces.isNotEmpty()) return SearchOutcome(firstPlaces)
        val local = PlaceQuery.strongLocal(query, knownPlaces())
        for (candidate in PlaceQuery.candidates(query, knownNames()).take(3)) {
            delay(searchGapMs)
            val places = nearestFirst(repo.search(candidate, previewOrigin()?.point).getOrElse { return SearchOutcome(local, failed = local.isEmpty()) })
            if (places.isNotEmpty()) return SearchOutcome(local + places, resultsFor = candidate)
        }
        val suggestion = PlaceQuery.suggest(query, knownNames()).firstOrNull()?.name
        return SearchOutcome(local, suggestion = suggestion.takeIf { local.isEmpty() })
    }

    /** Results from near to far when the driver's position is known; the service's own order otherwise. */
    private fun nearestFirst(places: List<Place>): List<Place> {
        val from = previewOrigin()?.point ?: return places
        return places.sortedBy { Geo.distance(from, it.point) }
    }

    /** Runs on explicit submit only: Nominatim's usage policy forbids search-as-you-type. */
    fun search() {
        val query = _ui.value.query.trim()
        if (query.length < 2) return
        searchJob?.cancel()
        _ui.update { it.copy(searching = true, results = emptyList(), error = null, suggestion = null, resultsFor = null) }
        searchJob = scope.launch {
            val outcome = resolve(query)
            // A provider can return a result even after cancellation, including for an earlier identical query.
            ensureActive()
            _ui.update {
                when {
                    it.query.trim() != query -> it
                    outcome.failed -> it.copy(searching = false, error = text(R.string.search_failed))
                    else -> it.copy(
                        results = outcome.places, searching = false, resultsFor = outcome.resultsFor, suggestion = outcome.suggestion,
                        error = if (outcome.places.isEmpty()) text(R.string.no_results) else null,
                    )
                }
            }
        }
    }

    /** A spot picked on the map: routed at once under a generic name, renamed when its address arrives. */
    fun selectPoint(point: GeoPoint) {
        reverseJob?.cancel()
        reverseJob = null
        val selected = Place(text(R.string.selected_place), "", point)
        selectPlace(selected)
        reverseJob = scope.launch {
            repo.reverse(point).onSuccess { named ->
                ensureActive()
                if (named == null) return@onSuccess
                var stillChosen = false
                _ui.update {
                    if (it.destination != selected) return@update it
                    stillChosen = true
                    // An address may arrive while the driver is already searching for an intermediate stop.
                    it.copy(destination = named, query = if (it.query == selected.name) named.name else it.query)
                }
                // Now that it has a name it is worth remembering.
                if (stillChosen) onPlaceChosen(named)
            }
        }
    }

    fun selectPlace(place: Place, addToRecents: Boolean = true) {
        reverseJob?.cancel()
        reverseJob = null
        userRouteChoices++
        onUserRouteChoice(RouteChoiceReason.DESTINATION)
        if (addToRecents) rememberChosen(place)
        val request = preparePlaceRoute(place, explicit = true) ?: return
        routeJob = scope.launch { calculatePlaceRoute(place, request.first, request.second) }
    }

    /** Confirmed replacement during guidance. Keep matching the old road until the new one is safe to follow. */
    fun replaceDestination(place: Place) {
        if (!_ui.value.navigating || _ui.value.approximateGuidance || shutDown) return
        userRouteChoices++
        val generation = invalidateRoute()
        val from = here()
        if (from == null) {
            _ui.update { it.copy(rerouting = false, error = text(R.string.gps_waiting)) }
            return
        }
        closeFuel()
        searchJob?.cancel()
        reverseJob?.cancel()
        _ui.update { it.copy(rerouting = true, searching = false, error = null) }
        routeJob = scope.launch {
            val route = try {
                routeResult(from, place.point)?.getOrNull()
            } catch (cancelled: CancellationException) {
                if (generation == routeGeneration) _ui.update { it.copy(rerouting = false) }
                throw cancelled
            }
            if (generation != routeGeneration || !_ui.value.navigating) return@launch
            if (route == null) {
                _ui.update { it.copy(rerouting = false, error = text(R.string.route_failed)) }
                return@launch
            }
            val check = currentStart(route)
            if (check == null || check.block != RouteStartBlock.NONE) {
                val error = if (check == null) R.string.gps_waiting else R.string.route_failed
                _ui.update { it.copy(rerouting = false, error = text(error)) }
                return@launch
            }
            onUserRouteChoice(RouteChoiceReason.DESTINATION)
            rememberChosen(place)
            markRouteComputed()
            if (!voice.usesKore) voice.stop()
            begin(route, check.startIndex, replacement = place)
        }
    }

    /**
     * All explicit route commands made in this process: selection, stops, route choice/options, start/stop,
     * fuel detour and continue. A delayed process-death restore must not override any of them.
     */
    fun userRouteChoiceCount(): Long = userRouteChoices

    /**
     * After a process kill: routes to the saved destination through the stops that were still ahead, as a preview
     * ("Start" resumes guidance); a saved fuel stop is not re-planned.
     *
     * [options] restores the choices stored with the trip. They stay session-local so a preview does not overwrite
     * the driver's global preference; null (legacy record) keeps the current choices.
     */
    fun restoreTrip(destination: Place, finalDestination: Place?, stops: List<Place> = emptyList(), options: RouteOptions? = null) {
        if (_ui.value.navigating) return
        val target = finalDestination ?: destination
        val request = preparePlaceRoute(target) ?: return
        // Only mutate session choices after the preview was accepted; a missing fix or active guidance changes nothing.
        if (options != null && _options.value != options) _options.value = options
        val ahead = stops.take(maxStops)
        _ui.update { it.copy(stops = ahead) }
        routeJob = scope.launch { calculatePlaceRoute(target, request.first, request.second, ahead) }
    }

    /**
     * Shows a previously validated local geometry as a preview without any routing HTTP.
     * Start is only enabled when the current fresh fix is close to the route start/progress corridor.
     */
    fun restoreCachedPreview(preview: CachedRoutePreview): Boolean {
        val state = _ui.value
        if (state.navigating || state.finalDestination != null) return false
        if (preview.remainingStops.size > maxStops) return false
        if (!preview.route.isUsable()) return false
        if (!RouteGeometrySnapshot.linkageValid(preview.destination, null, preview.remainingStops, preview.route)) return false

        userPreview = false
        invalidateRoute()
        searchJob?.cancel()
        stopCachedEligibility()
        if (_options.value != preview.options) _options.value = preview.options
        val blocked = !cachedStartEligible(preview.route)
        val coverage = cachedCoverage(preview.route, offlineAreas.value)
        _ui.update {
            it.copy(
                query = preview.destination.name,
                results = emptyList(),
                searching = false,
                suggestion = null,
                resultsFor = null,
                destination = preview.destination,
                finalDestination = null,
                stops = preview.remainingStops,
                stopsPassed = 0,
                route = preview.route,
                approximatePreview = false,
                choices = emptyList(),
                loading = false,
                error = null,
                navigating = false,
                rerouting = false,
                guidanceDegraded = false,
                etaDrift = false,
                arrived = false,
                termination = NavigationTermination.NONE,
                maneuverIndex = 0,
                progressIndex = 0,
                progressFraction = 0.0,
                distToNextM = 0,
                remainingM = preview.route.distanceM.toInt(),
                remainingS = preview.route.durationS.toInt(),
                cachedRoute = true,
                cachedPreview = true,
                cachedPreviewStartBlocked = blocked,
                cachedPreviewRefreshFailed = false,
                cachedRouteNeedsNetwork = false,
                cachedPreviewMapCoverage = coverage,
                canRefreshPreview = false,
            )
        }
        watchCachedEligibility(preview.route)
        watchCachedCoverage(preview.route)
        return true
    }

    /** Metadata-only bounds advice; a provider failure must never block showing the saved route. */
    private fun cachedCoverage(route: Route, areas: List<OfflineArea>): CachedRouteMapCoverage =
        runCatching { CachedRouteCoverage.assess(areas, route.shape) }
            .getOrDefault(CachedRouteMapCoverage.UNKNOWN)

    /** Explicit driver action only: replaces the cached preview with a fresh route; failure keeps the cache. */
    fun refreshCachedPreview(): Boolean {
        userRouteChoices++
        val state = _ui.value
        if (state.route == null) return false
        val destination = state.destination ?: return false
        if (!state.cachedPreview || state.navigating || state.loading || state.rerouting || state.finalDestination != null) return false
        val from = here()
        if (from == null) {
            _ui.update { it.copy(cachedPreviewRefreshFailed = true, error = text(R.string.gps_waiting)) }
            return false
        }

        stopCachedEligibility()
        val ahead = state.stops.drop(state.stopsPassed)
        val generation = invalidateRoute()
        _ui.update { it.copy(loading = true, error = null, cachedPreviewRefreshFailed = false) }
        routeJob = scope.launch {
            val result = try {
                routeResult(from, destination.point, stops = ahead)
            } catch (cancelled: CancellationException) {
                if (generation == routeGeneration) _ui.update { it.copy(loading = false) }
                throw cancelled
            }
            if (generation != routeGeneration) return@launch
            if (result == null || result.isFailure) {
                _ui.update { it.copy(loading = false, cachedPreviewRefreshFailed = true, error = text(R.string.route_failed)) }
                // The cached route stays on screen: resume the watchers that refresh stopped.
                watchCachedEligibility(state.route)
                watchCachedCoverage(state.route)
                return@launch
            }
            val fresh = result.getOrThrow()
            onUserRouteChoice(RouteChoiceReason.CACHED_REFRESH)
            markRouteComputed()
            _ui.update {
                it.copy(
                    route = fresh,
                    choices = emptyList(),
                    loading = false,
                    error = null,
                    cachedRoute = false,
                    cachedPreview = false,
                    cachedPreviewStartBlocked = false,
                    cachedPreviewRefreshFailed = false,
                    cachedRouteNeedsNetwork = false,
                    cachedPreviewMapCoverage = CachedRouteMapCoverage.UNKNOWN,
                    progressIndex = 0,
                    progressFraction = 0.0,
                    maneuverIndex = 0,
                )
            }
            loadChoices(generation, from, destination.point, fresh)
        }
        return true
    }

    private fun watchCachedEligibility(route: Route) {
        cachedEligibilityJob = scope.launch {
            locationUpdates.collect {
                val state = _ui.value
                if (!state.cachedPreview || state.navigating || state.route !== route) return@collect
                val blocked = !cachedStartEligible(route)
                if (state.cachedPreviewStartBlocked != blocked) {
                    _ui.update { current -> if (current.route === route) current.copy(cachedPreviewStartBlocked = blocked) else current }
                }
            }
        }
    }

    /**
     * Re-evaluates advisory bounds while the preview is visible: area metadata can change (new download,
     * deletion, or first OfflineMaps load). It never starts guidance and never turns metadata into a tile count.
     */
    private fun watchCachedCoverage(route: Route) {
        cachedCoverageJob?.cancel()
        cachedCoverageJob = scope.launch {
            offlineAreas.collect { areas ->
                val state = _ui.value
                if (!state.cachedPreview || state.navigating || state.route !== route) return@collect
                val coverage = cachedCoverage(route, areas)
                if (state.cachedPreviewMapCoverage != coverage) {
                    _ui.update { current ->
                        if (current.route === route && current.cachedPreview) {
                            current.copy(cachedPreviewMapCoverage = coverage)
                        } else {
                            current
                        }
                    }
                }
            }
        }
    }

    /** The saved trip cannot be previewed locally; UI must offer an explicit online retry later. */
    fun markCachedRouteNeedsNetwork() {
        _ui.update { it.copy(cachedRouteNeedsNetwork = true) }
    }

    private fun stopCachedEligibility() {
        cachedEligibilityJob?.cancel()
        cachedEligibilityJob = null
        cachedCoverageJob?.cancel()
        cachedCoverageJob = null
    }

    /** Fresh current fix must match the first stretch of the cached route, not its old starting position. */
    private fun cachedStartProgress(route: Route): Int? {
        val fix = location.value
        // Cached Start needs an observed fine-location GPS fix; null/coarse state must not pass as fresh.
        if (fix.locationPermissionGranted != true || fix.gpsProviderEnabled != true) return null
        if (!fix.hasFreshFix(nowMs(), nowElapsedMs?.invoke()) || route.shape.size < 2) return null
        val speedMps = fix.speedKmh / 3.6
        val bearing = fix.bearing?.toDouble()?.takeIf { it.isFinite() && speedMps >= RouteMatcher.MIN_HEADING_SPEED }
        val match = RouteMatcher.match(route.shape, GeoPoint(fix.lat, fix.lon), 0, CACHED_START_SEARCH_SEGMENTS, bearing, speedMps)
        val alongM = route.cumulative[match.index] +
            match.projection.fraction * (route.cumulative[match.index + 1] - route.cumulative[match.index])
        if (route.stopIndices.any { it <= match.index }) return null
        return match.index.takeIf {
            match.projection.distanceM <= RouteMatcher.offRouteM(speedMps, fix.accuracyM) &&
                alongM <= CACHED_START_MAX_ALONG_M
        }
    }

    private fun cachedStartEligible(route: Route): Boolean = cachedStartProgress(route) != null

    private fun rememberChosen(place: Place) {
        if (place.name != text(R.string.selected_place)) onPlaceChosen(place)
    }

    private fun preparePlaceRoute(place: Place, explicit: Boolean = false): Pair<PreviewOrigin, Long>? {
        searchJob?.cancel()
        stopCachedEligibility()
        closeFuel()
        val generation = invalidateRoute()
        val from = previewOrigin(allowFallback = explicit)
        if (from == null) {
            _ui.update { it.copy(loading = false, error = text(R.string.gps_waiting)) }
            return null
        }
        userPreview = explicit
        trackJob?.cancel()
        if (!voice.usesKore) voice.stop()
        _ui.update {
            it.copy(destination = place, finalDestination = null, stops = emptyList(), stopsPassed = 0, route = null, choices = emptyList(), query = place.name,
                results = emptyList(), searching = false, suggestion = null, resultsFor = null, loading = true, error = null,
                canRefreshPreview = false, approximatePreview = false, approximateGuidance = false,
                navigating = false, rerouting = false, arrived = false, termination = NavigationTermination.NONE,
                cachedRoute = false, cachedPreview = false, cachedPreviewStartBlocked = false, cachedPreviewRefreshFailed = false,
                cachedRouteNeedsNetwork = false, cachedPreviewMapCoverage = CachedRouteMapCoverage.UNKNOWN)
        }
        return from to generation
    }

    private suspend fun calculatePlaceRoute(place: Place, origin: PreviewOrigin, generation: Long, stops: List<Place> = emptyList()): Boolean {
        val from = origin.point
        val result = try {
            routeResult(from, place.point, stops = stops)
        } catch (cancelled: CancellationException) {
            if (generation == routeGeneration) {
                _ui.update { it.copy(loading = false, destination = null, route = null) }
            }
            throw cancelled
        }
        if (generation != routeGeneration) return false
        if (result == null) {
            _ui.update { it.copy(loading = false, destination = null, route = null, error = text(R.string.route_failed)) }
            return false
        }
        return result.fold(
            onSuccess = { route ->
                if (generation != routeGeneration) return@fold false
                markRouteComputed()
                _ui.update { it.copy(route = route, approximatePreview = origin.approximate, choices = emptyList(), loading = false, error = null, historyDelayS = 0) }
                loadRouteHistory(route, generation)
                loadChoices(generation, from, place.point, route)
                true
            },
            onFailure = {
                if (generation == routeGeneration) {
                    _ui.update { it.copy(loading = false, destination = null, route = null, error = text(R.string.route_failed)) }
                }
                false
            },
        )
    }

    private suspend fun routeResult(
        from: GeoPoint,
        to: GeoPoint,
        options: RouteOptions = _options.value,
        stops: List<Place> = emptyList(),
    ): Result<Route>? = withTimeoutOrNull(routeTimeoutMs) {
        try {
            val heading = heading()
            val trip = if (stops.isEmpty()) repo.route(from, to, options, heading)
            else repo.routeVia(listOf(from) + stops.map { it.point } + to, options, heading)
            trip.mapCatching { route ->
                require(route.isUsable()) { "Invalid route geometry or maneuvers" }
                route
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    /** Asks for alternative routes after the main one is already on screen; a late or failed reply changes nothing. */
    private fun loadChoices(generation: Long, from: GeoPoint, to: GeoPoint, main: Route) {
        if (_ui.value.stops.isNotEmpty()) return
        choicesJob?.cancel()
        choicesJob = scope.launch {
            val options = _options.value
            val found = try {
                repo.alternatives(from, to, options).getOrNull()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: return@launch
            val extra = found.filter { it.isUsable() && !it.sameAs(main) }.take(2)
            if (generation != routeGeneration || extra.isEmpty()) return@launch
            _ui.update { if (it.route === main && !it.navigating) it.copy(choices = listOf(main) + extra) else it }
        }
    }

    /** Most intermediate stops one trip may have. */
    private val maxStops = ActiveTrip.MAX_STOPS

    /** Adds an intermediate stop before the destination, in the preview or while guiding (the route is re-planned from here). */
    fun addStop(place: Place) {
        if (_ui.value.cachedPreview) return
        val state = _ui.value
        // While heading for a fuel stop the stops belong to the leg after it; they are edited once the trip continues.
        if (state.destination == null || state.finalDestination != null || state.stops.size - state.stopsPassed >= maxStops) return
        closeFuel()
        searchJob?.cancel()
        applyStops(state.stops.drop(state.stopsPassed) + place, RouteChoiceReason.ADD_STOP)
    }

    /** Removes the [index]th stop still ahead. */
    fun removeStop(index: Int) {
        if (_ui.value.cachedPreview) return
        if (_ui.value.finalDestination != null) return
        val ahead = _ui.value.stops.drop(_ui.value.stopsPassed)
        if (index !in ahead.indices) return
        applyStops(ahead.filterIndexed { i, _ -> i != index }, RouteChoiceReason.REMOVE_STOP)
    }

    private fun applyStops(newStops: List<Place>, reason: RouteChoiceReason) {
        val state = _ui.value
        val dest = state.destination ?: return
        if (state.approximateGuidance) return
        val origin = previewOrigin(allowFallback = userPreview)
        if (origin == null) {
            _ui.update { it.copy(error = text(R.string.gps_waiting)) }
            return
        }
        userRouteChoices++
        onUserRouteChoice(reason)
        val guiding = state.navigating
        val previous = state
        val generation = invalidateRoute()
        _ui.update {
            it.copy(stops = newStops, stopsPassed = 0, choices = emptyList(), error = null,
                loading = !guiding, rerouting = guiding)
        }
        routeJob = scope.launch {
            val result = try {
                routeResult(origin.point, dest.point, stops = newStops)
            } catch (cancelled: CancellationException) {
                if (generation == routeGeneration) _ui.update { it.copy(loading = false, rerouting = false) }
                throw cancelled
            }
            if (generation != routeGeneration) return@launch
            val route = result?.getOrNull()
            if (route == null) {
                // Keep the trip as it was.
                _ui.update { it.copy(stops = previous.stops, stopsPassed = previous.stopsPassed, loading = false, rerouting = false, error = text(R.string.route_failed)) }
                return@launch
            }
            if (guiding) {
                progressIndex = 0
                resetArrivalProgress()
                offRouteFixes = 0
                spoken.clear()
                kore.reset()
                lastNext = -1
            }
            markRouteComputed()
            _ui.update { it.copy(route = route, approximatePreview = origin.approximate, loading = false, rerouting = false, error = null, canRefreshPreview = false,
                progressIndex = 0, progressFraction = 0.0, historyDelayS = 0) }
            loadRouteHistory(route, generation)
        }
    }

    /** Picks one of the previewed alternatives. */
    fun chooseRoute(index: Int) {
        val state = _ui.value
        if (state.cachedPreview || state.navigating) return
        val picked = state.choices.getOrNull(index) ?: return
        userRouteChoices++
        onUserRouteChoice(RouteChoiceReason.ALTERNATIVE)
        _ui.update { it.copy(route = picked, historyDelayS = 0) }
        loadRouteHistory(picked, routeGeneration)
    }

    private fun invalidateRoute(): Long {
        if (voice.usesKore) kore.invalidate()
        routeGeneration++
        routeJob?.cancel()
        routeJob = null
        choicesJob?.cancel()
        choicesJob = null
        clearRouteHistory()
        return routeGeneration
    }

    private fun clearRouteHistory() {
        historyJob?.cancel()
        historyJob = null
        routeSpeedProfile = null
        routeSpeedRoute = null
    }

    private fun remainingWithHistory(
        route: Route,
        travelledM: Double,
        plannedS: Double,
        liveAdjustmentS: Int,
    ): Pair<Int, Int> {
        val profile = routeSpeedProfile?.takeIf { routeSpeedRoute === route }
        val totalHistoryS = profile?.remainingExtraS(travelledM) ?: 0.0
        if (profile == null || totalHistoryS < SpeedMemory.MIN_REPORTABLE_EXTRA_S) {
            return (plannedS.toInt() + liveAdjustmentS).coerceAtLeast(0) to 0
        }
        val nearSpanM = if (plannedS > 0.0) {
            (route.distanceM - travelledM).coerceAtLeast(0.0) * (minOf(300.0, plannedS) / plannedS)
        } else 0.0
        val nearHistoryS = profile.extraInSpanS(travelledM, travelledM + nearSpanM).toInt()
        val farHistoryS = (totalHistoryS - nearHistoryS).toInt().coerceAtLeast(0)
        // Avoid double-counting: live slowdown covers the next five minutes; learned history covers
        // the rest of the route and never adds on top of an already-measured slowdown in that span.
        val effectiveExtra = if (liveAdjustmentS > 0) {
            maxOf(liveAdjustmentS, nearHistoryS) + farHistoryS
        } else {
            liveAdjustmentS + nearHistoryS + farHistoryS
        }
        return (plannedS.toInt() + effectiveExtra).coerceAtLeast(0) to totalHistoryS.toInt()
    }

    private fun loadRouteHistory(route: Route, generation: Long) {
        if (routeSpeedRoute === route && routeSpeedProfile != null) {
            applyLoadedHistory(route)
            return
        }
        clearRouteHistory()
        routeSpeedRoute = route
        _ui.update { if (it.route === route) it.copy(historyDelayS = 0) else it }
        historyJob = scope.launch {
            val profile = try {
                routeHistoryEta(route, nowMs())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (generation != routeGeneration || _ui.value.route !== route || shutDown) return@launch
            routeSpeedProfile = profile
            routeSpeedRoute = route
            applyLoadedHistory(route)
        }
    }

    private fun applyLoadedHistory(route: Route) {
        val state = _ui.value
        if (state.route !== route) return
        val travelled = if (state.navigating && !state.approximateGuidance && state.progressIndex in 0 until route.shape.lastIndex) {
            route.cumulative[state.progressIndex] +
                state.progressFraction * (route.cumulative[state.progressIndex + 1] - route.cumulative[state.progressIndex])
        } else 0.0
        val plannedS = route.remainingTimeS(travelled)
        val liveAdj = if (state.navigating && !state.approximateGuidance) state.slowdownS else 0
        val (remainingS, historyDelayS) = remainingWithHistory(route, travelled, plannedS, liveAdj)
        _ui.update { current ->
            if (current.route !== route) current
            else current.copy(
                historyDelayS = historyDelayS,
                remainingS = if (current.navigating) remainingS else current.remainingS,
                etaDrift = if (current.navigating && plannedS > 0.0) {
                    kotlin.math.abs(remainingS - plannedS) > plannedS * 0.2
                } else current.etaDrift,
            )
        }
    }

    /** Remembers when the route now on screen was computed, for the stale-route start check. */
    private fun markRouteComputed() {
        routeComputedAtMs = nowMs()
    }

    /**
     * Avoid-highways / avoid-tolls. While a route is only being previewed it is recomputed at once;
     * during guidance the new choice applies to the next re-route.
     */
    fun setOptions(options: RouteOptions) {
        if (_ui.value.cachedPreview) return
        if (options == _options.value) return
        userRouteChoices++
        onUserRouteChoice(RouteChoiceReason.OPTIONS)
        _options.value = options
        onOptionsChanged(options)
        val state = _ui.value
        val dest = state.destination
        if (dest == null || (state.route == null && !state.loading) || state.navigating) return
        val origin = previewOrigin(allowFallback = userPreview) ?: return
        val from = origin.point
        // The stops stay part of the trip whatever the road preference; a fuel detour has no stops of its own.
        val ahead = if (state.finalDestination != null) emptyList() else state.stops.drop(state.stopsPassed)
        _ui.update { it.copy(loading = true, route = null, choices = emptyList(), approximatePreview = false,
            error = null, canRefreshPreview = false, stops = ahead, stopsPassed = 0) }
        val generation = invalidateRoute()
        routeJob = scope.launch {
            val result = routeResult(from, dest.point, options, stops = ahead)
            if (generation != routeGeneration) return@launch
            result?.onSuccess { route ->
                markRouteComputed()
                _ui.update { it.copy(route = route, approximatePreview = origin.approximate, choices = emptyList(), loading = false, historyDelayS = 0) }
                loadRouteHistory(route, generation)
                loadChoices(generation, from, dest.point, route)
            }
                ?.onFailure { _ui.update { s -> s.copy(loading = false, error = text(R.string.route_failed)) } }
                ?: _ui.update { it.copy(loading = false, error = text(R.string.route_failed)) }
        }
    }

    private fun currentStart(route: Route): RouteStartCheck? {
        val fix = location.value
        val state = _ui.value
        if ((state.approximatePreview || state.approximateGuidance) &&
            (fix.locationPermissionGranted != true || fix.gpsProviderEnabled != true)
        ) return null
        if (!fix.hasFreshFix(nowMs(), nowElapsedMs?.invoke())) return null
        return RouteStartGuard.check(route, GeoPoint(fix.lat, fix.lon), fix.speedKmh / 3.6, fix.accuracyM)
    }

    private fun staleRoute() = routeComputedAtMs > 0L && nowMs() - routeComputedAtMs > ROUTE_STALE_MS

    fun startNavigation() {
        userRouteChoices++
        val state = _ui.value
        if (shutDown || state.navigating || state.loading || state.rerouting) return
        val route = state.route ?: return
        val cached = state.cachedPreview
        val startIndex = if (cached) {
            cachedStartProgress(route) ?: run {
                _ui.update { it.copy(cachedPreviewStartBlocked = true) }
                return
            }
        } else {
            val check = currentStart(route)
            val allowApproximate = userPreview && !state.cachedRoute && !state.canRefreshPreview &&
                state.finalDestination == null && !state.arrived
            if (check == null && (!allowApproximate || mapFallback() == null)) {
                _ui.update { it.copy(error = text(R.string.gps_waiting)) }
                return
            }
            if (staleRoute()) {
                _ui.update { it.copy(error = text(R.string.route_stale_error), canRefreshPreview = true) }
                return
            }
            // A precise fix can arrive while the preview is still open. Recompute an inaccurate
            // origin on the same Start tap, exactly as when the fix arrives just after the tap.
            val needsReplan = allowApproximate && state.approximatePreview && check?.block == RouteStartBlock.OFF_START
            if (check == null || needsReplan) {
                // Start opens the route immediately. No ride service, spoken turn or estimated progress yet.
                onUserRouteChoice(RouteChoiceReason.START)
                nextRerouteAtMs = 0L
                rerouteSpoken = false
                rerouteFailures = 0
                resetArrivalProgress()
                val (approxRemainingS, approxHistoryS) = remainingWithHistory(route, 0.0, route.durationS, 0)
                _ui.update {
                    it.copy(navigating = true, approximateGuidance = true, choices = emptyList(),
                        error = null, termination = NavigationTermination.NONE, guidanceDegraded = false,
                        maneuverIndex = 0, progressIndex = 0, progressFraction = 0.0, distToNextM = 0,
                        remainingM = route.distanceM.toInt(), remainingS = approxRemainingS,
                        historyDelayS = approxHistoryS)
                }
                loadRouteHistory(route, routeGeneration)
                watchLocation()
                return
            }
            if (check.block != RouteStartBlock.NONE) {
                _ui.update { it.copy(error = text(R.string.route_start_far_error), canRefreshPreview = true) }
                return
            }
            check.startIndex
        }
        if (!beforeStart()) {
            _ui.update { it.copy(error = text(R.string.ride_start_error)) }
            return
        }
        onUserRouteChoice(RouteChoiceReason.START)
        if (cached) stopCachedEligibility()
        begin(route, startIndex)
    }

    /**
     * Route replacement must not inherit the old route's arrival counters. Otherwise a freeze
     * taken while stopped on the previous route can satisfy the new route's distance guard.
     */
    private fun resetArrivalProgress() {
        stillSinceMs = 0L
        stillRemainingM = Double.MAX_VALUE
        lastFixAtMs = 0L
        lastNearEndM = Double.MAX_VALUE
        lastRemainingM = Double.MAX_VALUE
    }

    private fun begin(route: Route, startIndex: Int, replacement: Place? = null) {
        val alreadyTracking = _ui.value.navigating
        userPreview = false
        progressIndex = startIndex
        offRouteFixes = 0
        nextRerouteAtMs = 0L
        rerouteSpoken = false
        spoken.clear()
        kore.reset()
        lastMatchAtMs = 0L
        val next = route.maneuvers.indexOfFirst { it.beginIndex > startIndex }.takeIf { it >= 0 } ?: route.maneuvers.lastIndex
        val remaining = (route.distanceM - route.cumulative[startIndex]).coerceAtLeast(0.0)
        val startPlannedS = route.remainingTimeS(route.cumulative[startIndex])
        val (remainingS, initialHistoryS) = remainingWithHistory(route, route.cumulative[startIndex], startPlannedS, 0)
        _ui.update {
            // Publish the new destination, geometry and guidance together. No intermediate preview or stopped ride.
            val trip = if (replacement == null) it else NavUi(query = replacement.name, destination = replacement, route = route)
            trip.copy(route = route, navigating = true, arrived = false, maneuverIndex = next.coerceAtLeast(0),
                approximatePreview = false, approximateGuidance = false, rerouting = false, guidanceDegraded = false,
                error = null, canRefreshPreview = false, choices = emptyList(),
                cachedPreview = false, cachedPreviewStartBlocked = false, cachedPreviewRefreshFailed = false,
                progressIndex = startIndex, progressFraction = 0.0,
                remainingM = remaining.toInt(), remainingS = remainingS,
                etaDrift = startPlannedS > 0.0 && kotlin.math.abs(remainingS - startPlannedS) > startPlannedS * 0.2,
                slowdownS = 0, slowdownFixMs = 0L, historyDelayS = initialHistoryS,
                termination = NavigationTermination.NONE)
        }
        loadRouteHistory(route, routeGeneration)
        if (!voice.usesKore && startIndex == 0) route.maneuvers.firstOrNull()?.let { first ->
            val post = first.postVerbal.takeIf { first.lengthM >= PromptSchedule.POST_MIN_M && route.maneuvers.size > 1 }.orEmpty()
            voice.speak(listOf(first.verbal, post).filter { it.isNotBlank() }.joinToString(" "), SpeechPriority.NAVIGATION)
        }
        lastNext = -1
        lastNearAtMs = 0L
        rerouteFailures = 0
        eta.reset()
        missedPrompt = -1
        resetArrivalProgress()
        wrongWayFixes = 0
        wrongWayAnnounced = false
        visitedStops.clear()
        if (!alreadyTracking) watchLocation()
    }

    private fun watchLocation() {
        trackJob?.cancel()
        trackJob = scope.launch {
            launch {
                // GPS can die in a covered car park: arrive on the clock when the last fix was already at the door.
                while (true) {
                    delay(ARRIVAL_WATCH_MS)
                    checkArrivalWithoutFix(nowMs())
                }
            }
            try {
                locationUpdates.collect(::onFix)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (_ui.value.navigating) {
                    invalidateRoute()
                    if (voice.usesKore) kore.status("nav_stopped") else voice.stop()
                    _ui.update {
                        it.copy(navigating = false, approximateGuidance = false, rerouting = false, error = text(R.string.voice_navigation_tracking_failed),
                            termination = NavigationTermination.TRACKING_ERROR)
                    }
                }
            }
        }
    }

    /** Acknowledge only the completed final leg. A stale UI click must never end a new ride. */
    fun dismissArrival() {
        val state = _ui.value
        if (!state.arrived || state.navigating || state.finalDestination != null) return
        clearNavigation(NavigationTermination.ARRIVED)
    }

    fun stopNavigation() = clearNavigation(NavigationTermination.USER_CANCELLED)

    private fun clearNavigation(termination: NavigationTermination) {
        userRouteChoices++
        onUserRouteChoice(RouteChoiceReason.STOP)
        stopCachedEligibility()
        searchJob?.cancel()
        reverseJob?.cancel()
        reverseJob = null
        choicesJob?.cancel()
        choicesJob = null
        trackJob?.cancel()
        // A route still being computed (re-route, stop detour) must not come back to life after "Finish".
        invalidateRoute()
        fuelJob?.cancel()
        if (!voice.usesKore) voice.stop()
        wrongWayFixes = 0
        wrongWayAnnounced = false
        lastRemainingM = Double.MAX_VALUE
        stillRemainingM = Double.MAX_VALUE
        routeComputedAtMs = 0L
        userPreview = false
        _ui.value = NavUi(termination = termination)
        _fuel.value = FuelUi()
    }

    // ---- fuel -------------------------------------------------------------------------------

    /** Fuel stations along the road ahead while guiding, otherwise around the driver. */
    fun findFuel() {
        val from = here() ?: mapFallback()?.point?.takeIf { !_ui.value.turnByTurn }
        if (from == null) {
            _fuel.value = FuelUi(visible = true, error = text(R.string.gps_waiting))
            return
        }
        val state = _ui.value
        val route = state.route.takeIf { state.navigating }
        val sources = FuelMath.FUEL_ONLY
        fuelJob?.cancel()
        _fuel.value = FuelUi(visible = true, loading = true, alongRoute = route != null)
        fuelJob = scope.launch {
            val result = if (route != null) {
                fuelFinder.along(FuelMath.samplePoints(route.shape, route.cumulative, progressIndex), from, sources)
            } else {
                fuelFinder.near(from, sources)
            }
            result
                .onSuccess { list ->
                    _fuel.update {
                        it.copy(loading = false, stations = list, error = if (list.isEmpty()) text(R.string.fuel_none) else null)
                    }
                }
                .onFailure { _fuel.update { it.copy(loading = false, error = text(R.string.fuel_failed)) } }
        }
    }

    fun closeFuel() {
        fuelJob?.cancel()
        _fuel.value = FuelUi()
    }

    /** Turns the trip into "fuel stop first, then the original destination". */
    fun detourVia(stop: Place) {
        userRouteChoices++
        val request = prepareDetour(stop) ?: return
        routeJob = scope.launch { calculateDetour(request) }
    }

    private fun prepareDetour(stop: Place): DetourRequest? {
        val state = _ui.value
        if (state.approximateGuidance) return null
        val from = here() ?: return null
        val final = state.finalDestination ?: state.destination ?: return null
        closeFuel()
        val generation = invalidateRoute()
        _ui.update { it.copy(rerouting = true) }
        // Planned stops are not lost at the pump: they are kept for the leg that continues to the final destination.
        val ahead = if (state.finalDestination != null) state.stops else state.stops.drop(state.stopsPassed)
        return DetourRequest(stop, final, from, generation, ahead)
    }

    private suspend fun calculateDetour(request: DetourRequest): Boolean {
        val result = try {
            routeResult(request.from, request.stop.point)
        } catch (cancelled: CancellationException) {
            if (request.generation == routeGeneration) _ui.update { it.copy(rerouting = false) }
            throw cancelled
        }
        if (request.generation != routeGeneration) return false
        if (result == null || result.isFailure) {
            _ui.update { it.copy(rerouting = false, loading = false, error = text(R.string.route_failed)) }
            return false
        }
        val route = result.getOrThrow()
        // The response may arrive after the driver has passed the proposed turn or lost GPS.
        val check = currentStart(route)
        if (check == null || check.block != RouteStartBlock.NONE) {
            val reason = if (check == null) R.string.gps_waiting else R.string.route_failed
            _ui.update { it.copy(rerouting = false, error = text(reason)) }
            return false
        }
        eta.reset()
        progressIndex = check.startIndex
        resetArrivalProgress()
        offRouteFixes = 0
        spoken.clear()
        kore.reset()
        markRouteComputed()
        _ui.update {
            it.copy(destination = request.stop, finalDestination = request.final, route = route, rerouting = false, error = null,
                stops = request.stopsAhead, stopsPassed = 0,
                etaDrift = false, slowdownS = 0, slowdownFixMs = 0L, historyDelayS = 0,
                progressIndex = progressIndex, progressFraction = 0.0,
                maneuverIndex = route.maneuvers.indexOfFirst { step -> step.beginIndex > progressIndex }
                    .takeIf { index -> index >= 0 } ?: route.maneuvers.lastIndex,
                remainingM = (route.distanceM - route.cumulative[progressIndex]).coerceAtLeast(0.0).toInt(),
                remainingS = route.remainingTimeS(route.cumulative[progressIndex]).toInt())
        }
        loadRouteHistory(route, request.generation)
        lastNext = -1
        if (!voice.usesKore && progressIndex == 0) route.maneuvers.firstOrNull()?.let { voice.speak(it.verbal, SpeechPriority.NAVIGATION) }
        return true
    }

    /** At the fuel stop: route on to the original destination and keep guiding. */
    fun continueToFinal() {
        userRouteChoices++
        if (_ui.value.loading || _ui.value.navigating) return
        val final = _ui.value.finalDestination ?: return
        val from = here() ?: return
        val ahead = _ui.value.stops
        _ui.update { it.copy(loading = true, error = null) }
        val generation = invalidateRoute()
        routeJob = scope.launch {
            val result = routeResult(from, final.point, stops = ahead)
            if (generation != routeGeneration) return@launch
            (result ?: Result.failure(IllegalStateException("routing timeout")))
                .onSuccess { route ->
                    markRouteComputed()
                    _ui.update { it.copy(destination = final, finalDestination = null, route = route, loading = false,
                        stops = ahead, stopsPassed = 0, arrived = false, termination = NavigationTermination.NONE) }
                    startNavigation()
                }
                .onFailure { _ui.update { s -> s.copy(loading = false, error = text(R.string.route_failed)) } }
        }
    }

    // ---- guidance ---------------------------------------------------------------------------

    /** Only a live fix can confirm the start, including after a delayed routing response. */
    private fun confirmStart(route: Route, startIndex: Int) {
        if (shutDown || !_ui.value.approximateGuidance) return
        val started = beforeStart()
        if (shutDown || !_ui.value.approximateGuidance) return
        if (!started) {
            trackJob?.cancel()
            _ui.update {
                it.copy(navigating = false, approximateGuidance = false, rerouting = false,
                    guidanceDegraded = false, error = text(R.string.ride_start_error))
            }
            return
        }
        if (route !== _ui.value.route) markRouteComputed()
        begin(route, startIndex)
        // Reusing the subscription skips its initial replay. Match now so the first banner has a distance.
        onFix(location.value)
    }

    private fun onFix(fix: LocationState) {
        val state = _ui.value
        val route = state.route ?: return
        if (state.approximateGuidance && (fix.locationPermissionGranted != false || mapFallback() != null)) {
            if (state.rerouting || shutDown) return
            val check = currentStart(route) ?: return
            if (check.block != RouteStartBlock.NONE || staleRoute()) {
                val current = location.value
                if (current.fixAtMs >= nextRerouteAtMs) reroute(GeoPoint(current.lat, current.lon))
            } else {
                confirmStart(route, check.startIndex)
            }
            return
        }
        if (state.navigating && fix.locationPermissionGranted == false) {
            invalidateRoute()
            if (voice.usesKore) kore.status("nav_stopped") else voice.stop()
            _ui.update {
                it.copy(navigating = false, approximateGuidance = false, rerouting = false, error = text(R.string.voice_navigation_permission_revoked),
                    termination = NavigationTermination.LOCATION_PERMISSION_REVOKED)
            }
            trackJob?.cancel()
            return
        }
        if (state.navigating && fix.gpsProviderEnabled == false) {
            invalidateRoute()
            if (voice.usesKore) kore.status("nav_stopped") else voice.stop()
            _ui.update {
                it.copy(navigating = false, rerouting = false, error = text(R.string.voice_navigation_location_disabled),
                    termination = NavigationTermination.LOCATION_DISABLED)
            }
            trackJob?.cancel()
            return
        }
        if (!state.navigating) return
        if (!fix.hasFreshFix(nowMs(), nowElapsedMs?.invoke()) || route.shape.size < 2) {
            if (voice.usesKore) kore.cancelTurn()
            return
        }
        val p = GeoPoint(fix.lat, fix.lon)

        // Match to the best segment near the last known position, preferring the direction of travel.
        // A long gap since the last match (tunnel) widens the search by the distance the vehicle could have covered.
        val speedMps = fix.speedKmh / 3.6
        val bearing = fix.bearing?.toDouble()?.takeIf { it.isFinite() }
        val gapS = if (lastMatchAtMs > 0L) (fix.fixAtMs - lastMatchAtMs) / 1000.0 else 0.0
        val window = RouteMatcher.windowSegments(route.cumulative, progressIndex, gapS, maxOf(speedMps, lastMatchSpeedMps), MATCH_WINDOW)
        val match = RouteMatcher.match(route.shape, p, progressIndex, window, bearing, speedMps)
        val bestIdx = match.index
        val best = match.projection

        // Arrival by coming to rest at the door: the end of the route or the chosen place, whichever is nearer. Checked
        // before the off-route test, because a car park entrance is often 50 m beside the road. A route that merely
        // passes near the destination mid-route must not arrive: the remaining distance has to be short as well.
        val nearEnd = minOf(Geo.distance(p, route.shape.last()), state.destination?.let { Geo.distance(p, it.point) } ?: Double.MAX_VALUE)
        lastNearEndM = nearEnd
        lastFixAtMs = fix.fixAtMs
        // A fix without a speed value is unknown, not zero: a tunnel/mock fix must not start the
        // standstill timer while the vehicle may still be moving.
        if (fix.hasSpeed && fix.speedKmh < STILL_KMH) {
            if (stillSinceMs == 0L) {
                stillSinceMs = fix.fixAtMs
                // Freeze what was left when the vehicle stopped: a re-route during the pause must not hide the door.
                stillRemainingM = lastRemainingM
            }
        } else {
            stillSinceMs = 0L
            stillRemainingM = Double.MAX_VALUE
        }
        if (nearEnd <= ARRIVAL_STILL_M && stillRemainingM <= ARRIVAL_STILL_REMAINING_M &&
            stillSinceMs > 0L && fix.fixAtMs - stillSinceMs >= ARRIVAL_STILL_MS
        ) {
            arrive(state, route)
            return
        }

        // A match far behind the last accepted one is a GPS jump or driving back along the road, not progress.
        // Counting it as off-route (rather than rewinding progress) keeps the greyed-out part of the route stable.
        if (best.distanceM > RouteMatcher.offRouteM(speedMps, fix.accuracyM) || bestIdx < progressIndex - MATCH_BACK_TOLERANCE) {
            if (voice.usesKore) kore.cancelTurn()
            offRouteFixes++
            if (offRouteFixes >= RouteMatcher.offRouteFixes(speedMps) && !state.rerouting && fix.fixAtMs >= nextRerouteAtMs) {
                reroute(p)
            }
            return
        }
        offRouteFixes = 0
        rerouteSpoken = false
        progressIndex = bestIdx

        // Driving against the matched segment while moving is wrong-way driving. Three fresh fixes in a row are
        // needed so a compass glitch does not announce a U-turn; the driver is told once per episode and the route
        // is re-computed from the current position (subject to the normal reroute/retry gates).
        val segmentM = Geo.distance(route.shape[bestIdx], route.shape[bestIdx + 1])
        val wrongWay = bearing != null && speedMps >= RouteMatcher.MIN_HEADING_SPEED && segmentM > 3.0 &&
            RouteMatcher.angleBetween(Geo.bearing(route.shape[bestIdx], route.shape[bestIdx + 1]), bearing) > WRONG_WAY_DEG
        if (wrongWay) {
            if (voice.usesKore) kore.cancelTurn()
            wrongWayFixes++
            if (wrongWayFixes >= WRONG_WAY_FIXES) {
                if (!wrongWayAnnounced) {
                    wrongWayAnnounced = true
                    voice.speak(text(R.string.wrong_way_uturn_voice), SpeechPriority.NAVIGATION)
                }
                if (!_ui.value.rerouting && fix.fixAtMs >= nextRerouteAtMs) reroute(p)
                return
            }
        } else {
            wrongWayFixes = 0
            wrongWayAnnounced = false
        }

        lastMatchAtMs = fix.fixAtMs
        lastMatchSpeedMps = speedMps

        val travelled = route.cumulative[bestIdx] +
            best.fraction * (route.cumulative[bestIdx + 1] - route.cumulative[bestIdx])
        val remaining = (route.distanceM - travelled).coerceAtLeast(0.0)
        lastRemainingM = remaining
        val plannedS = route.remainingTimeS(travelled)
        val reliableMatch = (fix.accuracyM ?: 0) in 0..30 && best.distanceM <= 30 && !wrongWay && !state.rerouting
        val adjustment = if (fix.hasSpeed && reliableMatch && !state.guidanceDegraded) {
            eta.adjustment(fix.fixAtMs, speedMps, travelled, plannedS)
        } else {
            eta.reset()
            0
        }

        if (remaining <= ARRIVAL_M) {
            arrive(state, route)
            return
        }

        // A planned stop counts as passed once the vehicle came within reach of it and then left it behind (or stood there),
        // or when the driver is clearly past it; the match index alone is not enough after a GPS jump.
        route.stopIndices.forEachIndexed { i, stopIdx ->
            if (i < state.stopsPassed) return@forEachIndexed
            val stopPoint = route.shape[stopIdx.coerceIn(0, route.shape.lastIndex)]
            if (Geo.distance(p, stopPoint) <= STOP_REACH_M) visitedStops += i
        }

        val next = route.maneuvers.indexOfFirst { it.beginIndex > bestIdx }
            .takeIf { it >= 0 } ?: route.maneuvers.lastIndex
        val maneuver = route.maneuvers[next]
        val distToNext = (route.cumulative[maneuver.beginIndex.coerceAtMost(route.shape.lastIndex)] - travelled)
            .coerceAtLeast(0.0)

        if (voice.usesKore) {
            if (!reliableMatch || fix.accuracyM == null || state.approximateGuidance) {
                kore.cancelTurn()
            } else {
                kore.onMatch(state, route, next, bestIdx, distToNext, fix, speedMps, miles())
            }
        } else {
            speakTts(route, next, distToNext, speedMps, fix)
        }

        val (remainingS, historyDelayS) = remainingWithHistory(route, travelled, plannedS, adjustment)
        _ui.update {
            it.copy(
                maneuverIndex = next,
                progressIndex = bestIdx,
                progressFraction = best.fraction,
                stopsPassed = it.stopsPassed.coerceAtLeast(route.stopIndices.withIndex().count { (i, s) ->
                    val stopAtM = route.cumulative[s.coerceIn(0, route.shape.lastIndex)]
                    val beyondM = travelled - stopAtM
                    (i in visitedStops && (beyondM > 0 || (stillSinceMs > 0L && fix.fixAtMs - stillSinceMs >= STOP_DWELL_MS))) || beyondM >= STOP_SKIPPED_M
                }),
                distToNextM = distToNext.toInt(),
                remainingM = remaining.toInt(),
                remainingS = remainingS,
                etaDrift = plannedS > 0.0 && kotlin.math.abs(remainingS - plannedS) > plannedS * 0.2,
                slowdownS = adjustment.coerceAtLeast(0),
                slowdownFixMs = if (adjustment > 0 && speedMps >= 0.6) fix.fixAtMs else 0L,
                historyDelayS = historyDelayS,
            )
        }
    }

    private fun speakTts(route: Route, next: Int, distToNext: Double, speedMps: Double, fix: LocationState) {
        val maneuver = route.maneuvers[next]
        // A manoeuvre was just passed: on a long stretch say how far the road goes on ("continue for 2 km").
        if (lastNext in 1 until next) {
            val done = route.maneuvers[lastNext]
            if (done.postVerbal.isNotBlank() && done.lengthM >= PromptSchedule.POST_MIN_M && distToNext > PromptSchedule.nearM(speedMps) + 50 && spoken.add(lastNext * 10 + 4)) {
                voice.speak(done.postVerbal, SpeechPriority.NAVIGATION)
            }
        }
        lastNext = next

        // Far warning with the distance ("in 800 metres, turn right"); skipped when it would land on the full instruction.
        if (distToNext < PromptSchedule.alertM(speedMps) && maneuver.alert.isNotBlank() && spoken.add(next * 10)) {
            if (PromptSchedule.alertWorthIt(distToNext, speedMps)) {
                val dist = SpokenDistance.text(distToNext, miles(), text, locale())
                voice.speak(String.format(locale(), text(R.string.alert_distance_fmt), dist, maneuver.alert), SpeechPriority.NAVIGATION)
            }
        }
        // A call swallowed this manoeuvre's instruction earlier: read it once the line is free, while it is still ahead.
        if (missedPrompt != next) missedPrompt = -1
        if (missedPrompt == next && !inCall() && spoken.add(next * 10 + 5)) {
            missedPrompt = -1
            voice.speak(withFollowUp(route, next), SpeechPriority.NAVIGATION)
        }
        // The full instruction about 11 s out. On a call: a vibration cue instead, the words wait for the call to end.
        if (distToNext < PromptSchedule.nearM(speedMps) && spoken.add(next * 10 + 1)) {
            lastNearAtMs = fix.fixAtMs
            if (inCall()) { cue(); missedPrompt = next }
            else voice.speak(if (maneuver.isStop) text(R.string.stop_approaching) else withFollowUp(route, next), SpeechPriority.NAVIGATION)
        }
        // The short "now" cue at the turn itself; not for arrivals and stops, and not right on top of the full instruction.
        if (!maneuver.isStop && maneuver.type !in ARRIVE_TYPES && distToNext <= PromptSchedule.nowM(speedMps) &&
            fix.fixAtMs - lastNearAtMs >= PromptSchedule.NOW_MIN_GAP_MS && spoken.add(next * 10 + 3)) {
            if (inCall()) cue() else voice.speak(maneuver.alert.ifBlank { maneuver.verbal }, SpeechPriority.NAVIGATION)
        }
        // "Reached" only at the stop itself, not hundreds of metres before it.
        if (maneuver.isStop && distToNext <= ARRIVAL_M && spoken.add(next * 10 + 2)) voice.speak(text(R.string.stop_arrived), SpeechPriority.NAVIGATION)
    }

    private fun arrive(state: NavUi, route: Route) {
        trackJob?.cancel()
        invalidateRoute()
        if (voice.usesKore) {
            kore.arrive(state, route)
        } else {
            // Valhalla's arrival sentence names the side ("your destination is on the right").
            val spoken = if (state.finalDestination != null) text(R.string.stop_arrived)
            else route.maneuvers.lastOrNull()?.verbal?.takeIf { it.isNotBlank() } ?: text(R.string.arrived)
            voice.speak(spoken, SpeechPriority.NAVIGATION)
        }
        _ui.update { it.copy(navigating = false, arrived = true, rerouting = false, guidanceDegraded = false, remainingM = 0, remainingS = 0, distToNextM = 0, termination = NavigationTermination.ARRIVED) }
    }

    /** Called on the clock while guiding: no fix for [ARRIVAL_GPS_LOST_MS] with the last one at the door means arrived. */
    fun checkArrivalWithoutFix(nowMs: Long) {
        val state = _ui.value
        val route = state.route ?: return
        if (!state.navigating || state.approximateGuidance || lastFixAtMs <= 0L) return
        if (nowMs - lastFixAtMs >= ARRIVAL_GPS_LOST_MS && lastNearEndM <= ARRIVAL_GPS_LOST_M &&
            lastRemainingM <= ARRIVAL_GPS_LOST_REMAINING_M
        ) {
            arrive(state, route)
        }
    }

    /** "Turn right now, then left": a second turn closer than [THEN_M] is announced together with the first. */
    private fun withFollowUp(route: Route, index: Int): String {
        val m = route.maneuvers[index]
        val following = route.maneuvers.getOrNull(index + 1) ?: return m.verbal
        if (m.lengthM >= THEN_M || following.type in ARRIVE_TYPES || following.verbal.isBlank()) return m.verbal
        return "${m.verbal.trimEnd('.', ' ')}, ${text(R.string.then_voice)} ${following.verbal.trimEnd('.', ' ')}"
    }

    private fun reroute(at: GeoPoint, countFailures: Boolean = true) {
        val dest = _ui.value.destination ?: return
        wrongWayFixes = 0
        // Ask from where the vehicle will be when the answer comes, not where it was when it left the road.
        val from = leadPoint(at, location.value)
        _ui.update { it.copy(rerouting = true) }
        val generation = invalidateRoute()
        if (!rerouteSpoken && !_ui.value.approximateGuidance) {
            rerouteSpoken = true
            if (voice.usesKore) {
                // A cosmetic refresh is silent. Never replace a wrong-way warning with a status clip.
                if (countFailures && !wrongWayAnnounced) kore.status("reroute")
            } else voice.speak(text(R.string.rerouting_voice), SpeechPriority.NAVIGATION)
        }
        val detour = _ui.value.finalDestination != null
        // On the way to a fuel stop the planned stops belong to the leg after it and stay as they are.
        val ahead = if (detour) _ui.value.stops else _ui.value.stops.drop(_ui.value.stopsPassed)
        routeJob = scope.launch {
            val result = routeResult(from, dest.point, stops = if (detour) emptyList() else ahead)
            if (generation != routeGeneration) return@launch
            val response = result ?: Result.failure(IllegalStateException("routing timeout"))
            val verified: Result<Route> = if (_ui.value.approximateGuidance && response.isSuccess) {
                val route = response.getOrThrow()
                val check = currentStart(route)
                if (check != null && check.block == RouteStartBlock.NONE) {
                    confirmStart(route, check.startIndex)
                    return@launch
                }
                // The fix may have expired or moved again. Keep waiting and use the normal retry backoff.
                Result.failure(IllegalStateException("unconfirmed route start"))
            } else response
            verified
                .onSuccess { route ->
                    progressIndex = 0
                    // Keep the frozen door distance: a reroute to the same destination during a
                    // stop must not hide arrival at the car park beside the road.
                    offRouteFixes = 0
                    nextRerouteAtMs = 0L
                    rerouteFailures = 0
                    wrongWayFixes = 0
                    wrongWayAnnounced = false
                    spoken.clear()
                    kore.reset()
                    lastNext = -1
                    visitedStops.clear()
                    markRouteComputed()
                    eta.reset()
                    val wasDegraded = _ui.value.guidanceDegraded
                    _ui.update { it.copy(route = route, stops = ahead, stopsPassed = 0, rerouting = false, guidanceDegraded = false,
                        error = null, progressIndex = 0, progressFraction = 0.0,
                        remainingM = route.distanceM.toInt(), remainingS = route.durationS.toInt(),
                        etaDrift = false, slowdownS = 0, slowdownFixMs = 0L, historyDelayS = 0) }
                    loadRouteHistory(route, generation)
                    // Back online: say once that the route is current again.
                    if (wasDegraded) {
                        if (voice.usesKore) kore.status("updated") else voice.speak(text(R.string.route_updated_voice), SpeechPriority.NAVIGATION)
                    }
                }
                .onFailure {
                    offRouteFixes = 0
                    // Offline or the server is busy: try again in a few seconds, not on every fourth fix.
                    nextRerouteAtMs = location.value.fixAtMs + REROUTE_RETRY_MS
                    if (countFailures) {
                        rerouteFailures++
                        val degradedNow = rerouteFailures >= DEGRADED_AFTER_FAILURES && !_ui.value.guidanceDegraded
                        _ui.update { it.copy(rerouting = false, guidanceDegraded = it.guidanceDegraded || degradedNow) }
                        // Told once: the old route stays on screen and guidance follows it; retries go on quietly.
                        if (degradedNow && !_ui.value.approximateGuidance) {
                            if (voice.usesKore) kore.status("unavailable") else voice.speak(text(R.string.reroute_unavailable_voice), SpeechPriority.NAVIGATION)
                        }
                    } else {
                        // A language refresh is not a routing failure; it must not degrade route guidance.
                        _ui.update { it.copy(rerouting = false) }
                    }
                }
        }
    }

    /**
     * The Android app language changed while this process stayed alive. Road instructions come from
     * the routing service, so the current route is fetched again in the new language; a failed
     * refresh keeps the old route usable. TTS is re-targeted by its owner before this is called.
     *
     * The config change usually arrives while the driver is in system Settings, where the app may not
     * be receiving GPS updates and another route request may still be in flight. The refresh therefore
     * waits for a fresh fix and for the current route operation to finish instead of being dropped.
     */
    fun onGuidanceLanguageChanged() {
        val initial = _ui.value
        if (shutDown) return
        // A route still being calculated has no geometry yet, but it was requested in the old language.
        if (initial.route == null && !initial.loading && !initial.rerouting) return
        languageRefreshPending = true
        if (languageRefreshJob?.isActive == true) return
        languageRefreshJob = scope.launch {
            while (languageRefreshPending && !shutDown) {
                val state = _ui.value
                if (state.arrived || state.termination != NavigationTermination.NONE) {
                    languageRefreshPending = false
                    break
                }
                if (state.loading || state.rerouting) {
                    _ui.first { !it.loading && !it.rerouting }
                    continue
                }
                if (state.route == null) {
                    languageRefreshPending = false
                    break
                }
                val from = here()
                if (from == null) {
                    locationUpdates.first { it.hasFreshFix(nowMs(), nowElapsedMs?.invoke()) }
                    continue
                }
                languageRefreshPending = false
                if (state.navigating) reroute(from, countFailures = false)
                else refreshPreviewLanguage(from)
                break
            }
        }
    }

    /** Recalculate a rejected online preview. Restored trips still require live GPS. */
    fun refreshPreview(): Boolean {
        val state = _ui.value
        val dest = state.destination ?: return false
        if (!state.canRefreshPreview || state.route == null || state.cachedPreview || state.navigating ||
            state.loading || state.rerouting || state.arrived || state.finalDestination != null || shutDown
        ) return false
        val origin = previewOrigin(allowFallback = userPreview) ?: run {
            _ui.update { it.copy(error = text(R.string.gps_waiting)) }
            return false
        }
        userRouteChoices++
        refreshPreviewRoute(origin.point, dest, state.stops.drop(state.stopsPassed), normalizeStops = true,
            explicit = true, approximate = origin.approximate)
        return true
    }

    /** Preview/cached route: fetch the same trip in the new language, keeping the old one on failure. */
    private fun refreshPreviewLanguage(from: GeoPoint) {
        val state = _ui.value
        val dest = state.destination ?: return
        if (state.finalDestination != null) {
            // A fuel leg keeps the planned stops for the next leg; the leg itself has none.
            refreshPreviewRoute(from, dest, emptyList(), normalizeStops = false)
        } else {
            refreshPreviewRoute(from, dest, state.stops.drop(state.stopsPassed), normalizeStops = true)
        }
    }

    private fun refreshPreviewRoute(
        from: GeoPoint, dest: Place, stops: List<Place>, normalizeStops: Boolean,
        explicit: Boolean = false, approximate: Boolean = false,
    ) {
        stopCachedEligibility()
        val generation = invalidateRoute()
        _ui.update { it.copy(loading = true, error = if (explicit) null else it.error) }
        routeJob = scope.launch {
            val result = try {
                routeResult(from, dest.point, stops = stops)
            } catch (cancelled: CancellationException) {
                if (generation == routeGeneration) _ui.update { it.copy(loading = false) }
                throw cancelled
            }
            if (generation != routeGeneration) return@launch
            val route = result?.getOrNull()
            if (route == null) {
                // Offline or the server is busy: the old route and its instructions stay usable.
                _ui.update { it.copy(loading = false, error = if (explicit) text(R.string.route_failed) else it.error) }
                return@launch
            }
            if (explicit) onUserRouteChoice(RouteChoiceReason.DESTINATION)
            markRouteComputed()
            _ui.update {
                it.copy(
                    route = route,
                    choices = emptyList(),
                    loading = false,
                    error = null,
                    canRefreshPreview = false,
                    approximatePreview = approximate,
                    remainingM = route.distanceM.toInt(),
                    remainingS = route.durationS.toInt(),
                    stops = if (normalizeStops) stops else it.stops,
                    stopsPassed = if (normalizeStops) 0 else it.stopsPassed,
                    progressIndex = 0,
                    progressFraction = 0.0,
                    maneuverIndex = 0,
                    cachedRoute = false,
                    cachedPreview = false,
                    cachedPreviewStartBlocked = false,
                    cachedPreviewRefreshFailed = false,
                    cachedRouteNeedsNetwork = false,
                    cachedPreviewMapCoverage = CachedRouteMapCoverage.UNKNOWN,
                )
            }
            loadChoices(generation, from, dest.point, route)
        }
    }

    fun shutdown() {
        shutDown = true
        languageRefreshPending = false
        languageRefreshJob?.cancel()
        languageRefreshJob = null
        stopCachedEligibility()
        searchJob?.cancel()
        reverseJob?.cancel()
        reverseJob = null
        trackJob?.cancel()
        fuelJob?.cancel()
        invalidateRoute()
        voice.shutdown()
    }

    companion object {
        private const val ROUTE_TIMEOUT_MS = 30_000L
        private const val SEARCH_GAP_MS = 1_000L
        const val MATCH_WINDOW = 80
        const val ARRIVAL_M = 25.0
        const val THEN_M = 250.0
        private val ARRIVE_TYPES = 4..7
        const val REROUTE_RETRY_MS = 10_000L
        /** Seconds of travel the re-route start is moved ahead, roughly the routing round trip. */
        const val REROUTE_LEAD_S = 1.5
        /** Two failed re-routes in a row: the driver is told the route cannot be updated. */
        const val DEGRADED_AFTER_FAILURES = 2
        /** Arrival by standing still near the end, and by losing GPS at the door. */
        const val STILL_KMH = 5
        const val ARRIVAL_STILL_M = 60.0
        const val ARRIVAL_STILL_MS = 15_000L
        /** A mid-route pass within [ARRIVAL_STILL_M] of the destination is not an arrival unless this little is left. */
        const val ARRIVAL_STILL_REMAINING_M = 150.0
        const val ARRIVAL_GPS_LOST_M = 100.0
        const val ARRIVAL_GPS_LOST_REMAINING_M = 200.0
        const val ARRIVAL_GPS_LOST_MS = 20_000L
        const val ARRIVAL_WATCH_MS = 5_000L
        /** A route preview older than this cannot start: the road it was computed from may be far behind. */
        const val ROUTE_STALE_MS = 10 * 60_000L
        /** Matches up to this many segments behind progress are accepted; further back is treated as off-route. */
        const val MATCH_BACK_TOLERANCE = 2
        /** Bearing mismatch over this many degrees, for this many fresh fixes in a row, is wrong-way driving. */
        const val WRONG_WAY_DEG = 120.0
        const val WRONG_WAY_FIXES = 3
        /** A stop is visited within this distance; passed when left behind, or after dwelling; skipped when this far beyond. */
        const val STOP_REACH_M = 40.0
        const val STOP_DWELL_MS = 10_000L
        const val STOP_SKIPPED_M = 300.0
        /** Cached preview may only start near the beginning of the saved route, never at an old stale position. */
        const val CACHED_START_MAX_ALONG_M = 50.0
        const val CACHED_START_SEARCH_SEGMENTS = 20
    }
}
