package com.ridedeck.app

import com.ridedeck.app.data.ActiveTripSnapshot
import com.ridedeck.app.data.RouteGeometryDecision
import com.ridedeck.app.data.RouteGeometryPersistence
import com.ridedeck.app.data.CachedRoutePreview
import com.ridedeck.app.data.FuelFinder
import com.ridedeck.app.data.StopKind
import com.ridedeck.app.data.StopSource
import com.ridedeck.app.data.FuelStation
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.MapFallback
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.NavigationController
import com.ridedeck.app.data.NavigationTermination
import com.ridedeck.app.data.NavigationRideLifecycle
import com.ridedeck.app.data.RideSessionController
import com.ridedeck.app.data.RidePhase
import com.ridedeck.app.data.RideFailure
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteOptions
import com.ridedeck.app.data.RouteSpeedProfile
import com.ridedeck.app.data.Routing
import com.ridedeck.app.data.Speaker
import com.ridedeck.app.ui.afterRidePermissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

private const val STEP = 0.0009 // about 100 m of latitude

/** A straight road north: depart at 0, turn at point 15, arrive at point 20 (2 km). */
private fun straightRoute(from: GeoPoint = GeoPoint(41.0, 29.0), points: Int = 21, turnAt: Int = 15): Route {
    val shape = (0 until points).map { GeoPoint(from.lat + it * STEP, from.lon) }
    val maneuvers = listOf(
        Maneuver(1, "Depart", "", "Head north", 1500.0, 0),
        Maneuver(10, "Turn right", "Turn right ahead", "Turn right now", 500.0, turnAt),
        Maneuver(4, "Arrive", "", "You have arrived", 0.0, points - 1),
    )
    val length = (points - 1) * 100.0
    return Route(shape, maneuvers, length, length / 10)
}

private class FakeRouting(private val routes: ArrayDeque<Route>) : Routing {
    val requests = mutableListOf<Pair<GeoPoint, GeoPoint>>()
    val vias = mutableListOf<List<GeoPoint>>()
    val optionsSeen = mutableListOf<RouteOptions>()
    var routeHandler: (suspend (GeoPoint, GeoPoint) -> Result<Route>)? = null
    override suspend fun route(from: GeoPoint, to: GeoPoint, options: RouteOptions): Result<Route> {
        requests += from to to
        optionsSeen += options
        routeHandler?.let { return it(from, to) }
        return Result.success(routes.removeFirstOrNull() ?: straightRoute(from))
    }
    override suspend fun routeVia(points: List<GeoPoint>, options: RouteOptions): Result<Route> {
        vias += points
        return route(points.first(), points.last(), options)
    }
    var searchResults: List<Place> = emptyList()
    var searchHandler: (suspend (String) -> Result<List<Place>>)? = null
    val searches = mutableListOf<String>()
    var searchNear: GeoPoint? = null
    override suspend fun search(query: String, near: GeoPoint?): Result<List<Place>> {
        searches += query
        searchNear = near
        searchHandler?.let { return it(query) }
        return Result.success(searchResults)
    }
    var address: Place? = null
    var reverseHandler: (suspend (GeoPoint) -> Result<Place?>)? = null
    override suspend fun reverse(point: GeoPoint): Result<Place?> {
        reverseHandler?.let { return it(point) }
        return Result.success(address)
    }
    var alternativesHandler: (suspend (GeoPoint, GeoPoint) -> Result<List<Route>>)? = null
    override suspend fun alternatives(from: GeoPoint, to: GeoPoint, options: RouteOptions): Result<List<Route>> {
        alternativesHandler?.let { return it(from, to) }
        return Result.success(emptyList())
    }
}

private class RecordingSpeaker : Speaker {
    val said = mutableListOf<String>()
    override var usesKore = false
    val clips = mutableListOf<List<String>>()
    var koreStops = 0
    var globalStops = 0
    override fun speakKore(clips: List<String>) { this.clips.add(clips) }
    override fun stopKore() { koreStops++ }
    override fun speak(text: String) { said += text }
    override fun stop() { globalStops++ }
    override fun shutdown() {}
}

private class FakeFuel : FuelFinder {
    var nearCalls = 0
    var alongCalls = 0
    var alongPoints = 0
    var sourcesSeen: List<StopSource> = emptyList()
    private val station = FuelStation(Place("Opet", "", GeoPoint(41.05, 29.0)), 300)
    override suspend fun near(here: GeoPoint, sources: List<StopSource>): Result<List<FuelStation>> { nearCalls++; sourcesSeen = sources; return Result.success(listOf(station)) }
    override suspend fun along(route: List<GeoPoint>, here: GeoPoint, sources: List<StopSource>): Result<List<FuelStation>> {
        alongCalls++; sourcesSeen = sources; alongPoints = route.size; return Result.success(listOf(station))
    }
}

class NavigationControllerTest {
    private val start = GeoPoint(41.0, 29.0)
    private val dest = Place("Dest", "", GeoPoint(41.018, 29.0))
    private val text = { id: Int -> "t$id" }

    private lateinit var scope: CoroutineScope
    private lateinit var location: MutableStateFlow<LocationState>
    private lateinit var speaker: RecordingSpeaker
    private lateinit var routing: FakeRouting
    private lateinit var fuel: FakeFuel
    private lateinit var nav: NavigationController
    private var clock = 1L

    private fun fixAt(p: GeoPoint) = LocationState(
        speedKmh = 50, fixAtMs = ++clock, lat = p.lat, lon = p.lon, accuracyM = 5,
        gpsProviderEnabled = true, locationPermissionGranted = true,
    )

    private fun drive(index: Int) {
        location.value = fixAt(GeoPoint(start.lat + index * STEP, start.lon))
    }

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        location = MutableStateFlow(fixAt(start))
        speaker = RecordingSpeaker()
        routing = FakeRouting(ArrayDeque(listOf(straightRoute())))
        fuel = FakeFuel()
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock })
    }

    @After
    fun tearDown() { nav.shutdown(); scope.cancel() }

    private fun startGuidance() {
        nav.selectPlace(dest)
        nav.startNavigation()
    }

    @Test fun koreNeverUsesDepartureRoadNamesOrPostTurnTextAndAnnouncesArrivalOnce() {
        speaker.usesKore = true
        val route = straightRoute().let { r ->
            r.copy(maneuvers = r.maneuvers.map {
                it.copy(alert = "", verbal = "Private street", streetNames = listOf("Private street"),
                    postVerbal = "Continue on Private street", type = if (it.type == 4) 5 else it.type)
            })
        }
        routing.routeHandler = { _, _ -> Result.success(route) }
        startGuidance()
        assertTrue(speaker.clips.isEmpty())
        for (i in listOf(12, 14, 14, 16, 19, 20, 20)) drive(i)
        assertEquals(listOf(listOf("d_300", "right"), listOf("right"), listOf("ahead_right"), listOf("arrived")), speaker.clips)
        assertTrue(speaker.said.isEmpty())
        assertTrue(nav.ui.value.arrived)
        assertEquals(0, speaker.globalStops)
    }

    @Test fun koreWaitsForAConfidentLiveMatchAndCancelsTheTurnOnDeviation() {
        speaker.usesKore = true
        startGuidance()
        val near = straightRoute().shape[14]
        clock += 60_000
        location.value = fixAt(near).copy(fixAtMs = 1L)
        location.value = fixAt(near).copy(accuracyM = null)
        location.value = fixAt(near).copy(accuracyM = 100)
        location.value = fixAt(near).copy(bearing = 180f)
        assertTrue(speaker.clips.isEmpty())
        drive(14)
        assertEquals(listOf(listOf("right")), speaker.clips)
        val stops = speaker.koreStops
        location.value = fixAt(GeoPoint(near.lat, near.lon + 0.004))
        assertEquals(stops + 1, speaker.koreStops)
        nav.stopNavigation()
        assertEquals(0, speaker.globalStops)
        assertEquals(listOf(listOf("right")), speaker.clips)
    }

    @Test fun koreCuesDuringCallsAndDoesNotRepeatImmediatelyAfterCatchUp() {
        speaker.usesKore = true
        var call = true
        var cues = 0
        nav = NavigationController(text, scope, location, speaker, routing, fuel,
            nowMs = { clock }, inCall = { call }, cue = { cues++ })
        startGuidance()
        drive(12)
        drive(14)
        assertEquals(1, cues)
        assertTrue(speaker.clips.isEmpty())
        clock += 6_000
        call = false
        repeat(2) { location.value = fixAt(GeoPoint(start.lat + 14.6 * STEP, start.lon)) }
        assertEquals(listOf(listOf("right")), speaker.clips)
        assertTrue(speaker.said.isEmpty())
    }

    @Test fun koreStopsOldRouteAudioAndTreatsFuelLegAsAStop() {
        speaker.usesKore = true
        startGuidance()
        drive(12)
        val stops = speaker.koreStops
        nav.detourVia(Place("Fuel", "", GeoPoint(start.lat + 32 * STEP, start.lon)))
        assertTrue(speaker.koreStops > stops)
        drive(31)
        drive(32)
        assertEquals(listOf(listOf("d_300", "right"), listOf("stop_ahead"), listOf("stop_arrived")), speaker.clips)
        assertTrue(speaker.said.isEmpty())
        assertEquals(0, speaker.globalStops)
    }

    @Test fun koreOnlyAnnouncesConfirmedRerouteTransitionsAndSuspendsOldTurns() {
        speaker.usesKore = true
        startGuidance()
        val answer = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> answer.await() }
        val off = GeoPoint(start.lat + 5 * STEP, start.lon + 0.0036)
        fun retry() { clock += 11_000; repeat(4) { location.value = fixAt(off) } }
        retry()
        assertTrue(nav.ui.value.rerouting)
        drive(14)
        assertEquals(listOf(listOf("reroute")), speaker.clips)
        answer.complete(Result.success(straightRoute()))
        routing.routeHandler = { _, _ -> Result.failure(IOException()) }
        retry()
        retry()
        retry()
        assertTrue(nav.ui.value.guidanceDegraded)
        routing.routeHandler = { from, _ -> Result.success(straightRoute(from)) }
        retry()
        assertFalse(nav.ui.value.guidanceDegraded)
        assertEquals(listOf("reroute", "reroute", "unavailable", "updated"), speaker.clips.map { it.single() })
        assertTrue(speaker.said.isEmpty())
    }

    @Test fun koreTrackingErrorsAnnounceStopWithoutFlushingEmergencySpeech() {
        speaker.usesKore = true
        startGuidance()
        location.value = location.value.copy(gpsProviderEnabled = false)
        assertEquals(NavigationTermination.LOCATION_DISABLED, nav.ui.value.termination)
        drive(0)
        startGuidance()
        location.value = location.value.copy(locationPermissionGranted = false)
        assertEquals(NavigationTermination.LOCATION_PERMISSION_REVOKED, nav.ui.value.termination)
        drive(0)
        nav.shutdown()
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock },
            locationUpdates = flow { throw IOException() })
        startGuidance()
        assertEquals(NavigationTermination.TRACKING_ERROR, nav.ui.value.termination)
        assertEquals(List(3) { listOf("nav_stopped") }, speaker.clips)
        assertEquals(0, speaker.globalStops)
        assertTrue(speaker.said.isEmpty())
    }

    @Test fun koreKeepsTheIndependentWrongWayWarningOnTts() {
        speaker.usesKore = true
        startGuidance()
        for (i in 1..3) location.value = oppositeFix(i)
        assertEquals(listOf("t${R.string.wrong_way_uturn_voice}"), speaker.said)
        assertTrue(speaker.clips.isEmpty())
    }

    @Test
    fun sustainedSlowProgressChangesEtaOnceAndUnknownSpeedClearsTheEstimate() {
        startGuidance()
        for (s in 1..75) {
            clock += 999
            location.value = fixAt(Geo.offset(start, 0.0, s * 3.0)).copy(speedKmh = 11)
        }
        val slow = nav.ui.value
        assertTrue(slow.slowdownS in 170..180)
        assertEquals(location.value.fixAtMs, slow.slowdownFixMs)
        assertEquals(slow.remainingM / 10 + slow.slowdownS, slow.remainingS)
        location.value = fixAt(Geo.offset(start, 0.0, 228.0)).copy(hasSpeed = false)
        assertEquals(0, nav.ui.value.slowdownS)
        assertEquals(0L, nav.ui.value.slowdownFixMs)
        assertTrue(nav.ui.value.navigating)
    }

    @Test
    fun aLongGpsGapOnADenseRouteDoesNotTriggerAReroute() {
        // 10 m segments, 2 km long: 80 segments cover only 800 m, a 60 s tunnel at 50 km/h covers 830 m.
        val dense = (0 until 201).map { GeoPoint(start.lat + it * (STEP / 10), start.lon) }
        val route = Route(dense, listOf(
            Maneuver(1, "Depart", "", "Head north", 1500.0, 0),
            Maneuver(10, "Turn right", "Turn right ahead", "Turn right now", 500.0, 180),
            Maneuver(4, "Arrive", "", "You have arrived", 0.0, 200),
        ), 2000.0, 200.0)
        routing.routeHandler = { _, _ -> Result.success(route) }
        startGuidance()
        val requestsBefore = routing.requests.size
        location.value = fixAt(dense[5])
        location.value = fixAt(dense[6])
        // Tunnel: no fixes for 60 s, then one 1.3 km further on.
        clock += 60_000
        location.value = fixAt(dense[136])
        location.value = fixAt(dense[137])
        location.value = fixAt(dense[138])
        location.value = fixAt(dense[139])
        assertEquals(requestsBefore, routing.requests.size)
        assertTrue(nav.ui.value.progressIndex in 138..139)
        assertFalse(nav.ui.value.rerouting)
    }

    @Test
    fun selectingAPlaceRoutesFromTheCurrentFix() {
        nav.selectPlace(dest)
        assertNotNull(nav.ui.value.route)
        assertEquals(start to dest.point, routing.requests.single())
        assertFalse(nav.ui.value.navigating)
    }

    private fun withMapFallback(
        fallback: () -> MapFallback? = { MapFallback(start, 300, cached = false) },
        beforeStart: () -> Boolean = { true },
    ) {
        location.value = LocationState(locationPermissionGranted = false, gpsProviderEnabled = false)
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock },
            mapFallback = fallback, beforeStart = beforeStart)
    }

    @Test fun approximateOriginSupportsSearchMapPointStopsAndOptionsButLiveFixWins() {
        withMapFallback()
        val near = Place("Nearby", "", GeoPoint(41.001, 29.0))
        routing.searchResults = listOf(dest, near)
        nav.onQueryChange("cafe")
        nav.search()
        assertEquals(start, routing.searchNear)
        assertEquals(listOf(near, dest), nav.ui.value.results)
        nav.findFuel()
        assertEquals(1, fuel.nearCalls)
        nav.selectPoint(dest.point)
        assertEquals(start to dest.point, routing.requests.single())
        assertTrue(nav.ui.value.approximatePreview)
        nav.addStop(near)
        nav.setOptions(RouteOptions(avoidTolls = true))
        assertEquals(listOf(start, near.point, dest.point), routing.vias.last())
        assertTrue(nav.ui.value.approximatePreview)
        val precise = GeoPoint(41.0002, 29.0)
        location.value = fixAt(precise)
        assertTrue(nav.ui.value.approximatePreview)
        assertFalse(nav.ui.value.navigating)
        nav.removeStop(0)
        assertEquals(precise to dest.point, routing.requests.last())
        assertFalse(nav.ui.value.approximatePreview)
    }

    @Test fun approximateStartOpensNavigationButWaitsForLiveGpsBeforeSpeakingOrStartingTheRide() {
        var starts = 0
        withMapFallback { starts++; true }
        nav.selectPlace(dest)
        nav.startNavigation()
        assertTrue(nav.ui.value.navigating)
        assertTrue(nav.ui.value.approximateGuidance)
        assertEquals(2000, nav.ui.value.remainingM)
        nav.startNavigation()
        location.value = fixAt(dest.point).copy(locationPermissionGranted = false)
        location.value = fixAt(dest.point).copy(gpsProviderEnabled = false)
        location.value = fixAt(dest.point).copy(fixAtMs = 0L)
        nav.checkArrivalWithoutFix(clock + 60_000)
        assertFalse(nav.ui.value.arrived)
        assertEquals(0, nav.ui.value.progressIndex)
        assertEquals(1, routing.requests.size)
        assertTrue(speaker.said.isEmpty())
        assertEquals(0, starts)
        drive(0)
        assertTrue(nav.ui.value.navigating)
        assertFalse(nav.ui.value.approximateGuidance)
        assertFalse(nav.ui.value.approximatePreview)
        assertEquals("Head north", speaker.said.single())
        assertTrue(nav.ui.value.distToNextM > 0)
        location.value = fixAt(GeoPoint(start.lat + 3.5 * STEP, start.lon))
        assertEquals(3, nav.ui.value.progressIndex)
        assertEquals(1, starts)
    }

    @Test fun precisePositionArrivingDuringPreviewReplansOnFirstStartTap() {
        var starts = 0
        withMapFallback { starts++; true }
        nav.selectPlace(dest)
        val precise = GeoPoint(41.0, 29.01)
        location.value = fixAt(precise)
        nav.startNavigation()
        assertEquals(2, routing.requests.size)
        assertEquals(precise to dest.point, routing.requests.last())
        assertEquals(1, starts)
        assertTrue(nav.ui.value.turnByTurn)
        assertFalse(nav.ui.value.canRefreshPreview)
    }

    @Test fun approximateRouteIsNeverStoredAsAnActiveRide() {
        withMapFallback()
        nav.selectPlace(dest)
        nav.startNavigation()
        val state = nav.ui.value
        assertTrue(state.navigating)
        assertFalse(ActiveTripSnapshot.from(state, nav.options.value).guiding)
        assertEquals(RouteGeometryDecision.None, RouteGeometryPersistence.decide(state, nav.options.value))
    }

    @Test fun firstDistantFixReplansWithStopsAndChecksTheCurrentPositionAgainBeforeHandoff() {
        var starts = 0
        withMapFallback { starts++; true }
        nav.selectPlace(dest)
        val stop = Place("Stop", "", GeoPoint(41.01, 29.0))
        nav.addStop(stop)
        nav.startNavigation()
        val first = GeoPoint(41.0, 29.03)
        val second = GeoPoint(41.0, 29.05)
        val reply = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> reply.await() }
        location.value = fixAt(first)
        assertTrue(nav.ui.value.rerouting)
        assertEquals(listOf(first, stop.point, dest.point), routing.vias.last())
        location.value = fixAt(second)
        reply.complete(Result.success(straightRoute(first)))
        assertTrue(nav.ui.value.approximateGuidance)
        assertFalse(nav.ui.value.rerouting)
        assertEquals(0, starts)
        assertTrue(speaker.said.isEmpty())
        routing.routeHandler = null
        clock += NavigationController.REROUTE_RETRY_MS
        location.value = fixAt(second)
        assertFalse(nav.ui.value.approximateGuidance)
        assertEquals(1, starts)
        assertEquals(second, nav.ui.value.route!!.shape.first())
        assertEquals(listOf(stop), nav.ui.value.stops)
        assertEquals("Head north", speaker.said.last())
    }

    @Test fun cancellingPendingNavigationPreventsADelayedRerouteFromStartingTheRide() {
        var starts = 0
        withMapFallback { starts++; true }
        nav.selectPlace(dest)
        nav.startNavigation()
        val reply = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> withContext(NonCancellable) { reply.await() } }
        val moved = GeoPoint(41.0, 29.01)
        location.value = fixAt(moved)
        assertTrue(nav.ui.value.rerouting)
        nav.stopNavigation()
        reply.complete(Result.success(straightRoute(moved)))
        drive(0)
        assertNull(nav.ui.value.route)
        assertFalse(nav.ui.value.navigating)
        assertEquals(0, starts)
        assertTrue(speaker.said.isEmpty())
    }

    @Test fun failedServiceStartReturnsToPreviewAndDoesNotRetryOnEveryFix() {
        var starts = 0
        withMapFallback { starts++; false }
        nav.selectPlace(dest)
        nav.startNavigation()
        drive(0)
        drive(1)
        assertEquals(1, starts)
        assertFalse(nav.ui.value.navigating)
        assertFalse(nav.ui.value.approximateGuidance)
        assertEquals("t${R.string.ride_start_error}", nav.ui.value.error)
        assertNotNull(nav.ui.value.route)
        assertTrue(speaker.said.isEmpty())
    }

    @Test fun expiredFallbackAndStaleRouteCannotStartUntilExplicitRefresh() {
        var fallback: MapFallback? = MapFallback(start, 200, cached = true)
        withMapFallback(fallback = { fallback })
        nav.selectPlace(dest)
        fallback = null
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertEquals("t${R.string.gps_waiting}", nav.ui.value.error)
        fallback = MapFallback(start, 100, cached = false)
        clock += NavigationController.ROUTE_STALE_MS + 1
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertTrue(nav.ui.value.canRefreshPreview)
        assertTrue(nav.refreshPreview())
        assertTrue(nav.ui.value.approximatePreview)
        nav.startNavigation()
        assertTrue(nav.ui.value.approximateGuidance)
    }

    @Test fun fallbackCannotRestoreATripOrStartCachedOrRestoredGeometry() {
        withMapFallback()
        nav.restoreTrip(dest, null)
        assertTrue(routing.requests.isEmpty())
        assertTrue(nav.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), straightRoute())))
        assertFalse(nav.refreshCachedPreview())
        nav.startNavigation()
        assertTrue(nav.ui.value.cachedPreviewStartBlocked)
        assertFalse(nav.ui.value.navigating)
        drive(0)
        nav.restoreTrip(dest, null)
        assertNotNull(nav.ui.value.route)
        clock += 6_000
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
    }

    @Test fun fallbackCannotMoveAnActiveRideOrReplanItsStopsWhenGpsGoesStale() {
        withMapFallback()
        drive(0)
        startGuidance()
        clock += 6_000
        val stop = Place("Stop", "", GeoPoint(41.004, 29.0))
        nav.addStop(stop)
        nav.detourVia(stop)
        nav.replaceDestination(stop)
        nav.findFuel()
        assertEquals(1, routing.requests.size)
        assertEquals(0, fuel.alongCalls)
        assertEquals(dest, nav.ui.value.destination)
        assertTrue(nav.ui.value.navigating)
        assertFalse(nav.ui.value.approximateGuidance)
    }

    @Test
    fun appLanguageChangeRefreshesThePreviewInstruction() {
        val english = straightRoute()
        val turkish = english.copy(maneuvers = english.maneuvers.mapIndexed { i, m -> if (i == 0) m.copy(verbal = "Kuzeye git") else m })
        routing = FakeRouting(ArrayDeque(listOf(english, turkish)))
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock })

        nav.selectPlace(dest)
        assertEquals("Head north", nav.ui.value.route?.maneuvers?.first()?.verbal)

        nav.onGuidanceLanguageChanged()
        assertEquals(2, routing.requests.size)
        assertEquals("Kuzeye git", nav.ui.value.route?.maneuvers?.first()?.verbal)
        assertEquals(dest, nav.ui.value.destination)
        assertFalse(nav.ui.value.loading)
        assertFalse(nav.ui.value.navigating)
    }

    @Test
    fun appLanguageChangeReroutesActiveGuidanceInTheNewLanguage() {
        val english = straightRoute()
        val turkish = english.copy(maneuvers = english.maneuvers.mapIndexed { i, m -> if (i == 0) m.copy(verbal = "Kuzeye git") else m })
        routing = FakeRouting(ArrayDeque(listOf(english, turkish)))
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock })

        nav.selectPlace(dest)
        nav.startNavigation()
        assertEquals("Head north", nav.ui.value.route?.maneuvers?.first()?.verbal)

        nav.onGuidanceLanguageChanged()
        assertEquals(2, routing.requests.size)
        assertEquals("Kuzeye git", nav.ui.value.route?.maneuvers?.first()?.verbal)
        assertTrue(nav.ui.value.navigating)
        assertFalse(nav.ui.value.rerouting)
    }

    @Test
    fun appLanguageChangeWithoutARouteDoesNotRequestOne() {
        nav.onGuidanceLanguageChanged()
        assertTrue(routing.requests.isEmpty())
    }

    @Test
    fun appLanguageChangeWaitsForAFreshFixBeforeRefreshingThePreview() {
        nav.selectPlace(dest)
        assertEquals(1, routing.requests.size)

        location.value = LocationState()
        nav.onGuidanceLanguageChanged()
        assertEquals(1, routing.requests.size)

        location.value = fixAt(start)
        assertEquals(2, routing.requests.size)
    }

    @Test
    fun appLanguageChangeWhileARouteIsLoadingRefreshesAfterItFinishes() {
        val first = CompletableDeferred<Result<Route>>()
        var calls = 0
        routing.routeHandler = { _, _ ->
            calls++
            if (calls == 1) first.await() else Result.success(straightRoute())
        }
        nav.selectPlace(dest)
        assertEquals(1, routing.requests.size)

        nav.onGuidanceLanguageChanged()
        assertEquals(1, routing.requests.size)

        first.complete(Result.success(straightRoute()))
        assertEquals(2, routing.requests.size)
    }

    @Test
    fun appLanguageChangeRefreshesACachedPreviewAndClearsTheCacheFlag() {
        val english = straightRoute()
        val turkish = english.copy(maneuvers = english.maneuvers.mapIndexed { i, m -> if (i == 0) m.copy(verbal = "Kuzeye git") else m })
        routing = FakeRouting(ArrayDeque(listOf(turkish)))
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock })

        assertTrue(nav.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), english)))
        nav.onGuidanceLanguageChanged()

        assertEquals(1, routing.requests.size)
        assertEquals("Kuzeye git", nav.ui.value.route?.maneuvers?.first()?.verbal)
        assertFalse(nav.ui.value.cachedPreview)
        assertFalse(nav.ui.value.cachedRoute)
    }

    @Test
    fun failedLanguageRefreshKeepsTheCachedRouteUsable() {
        routing.routeHandler = { _, _ -> Result.failure(IOException("offline")) }
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock })
        val cached = straightRoute()
        assertTrue(nav.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), cached)))

        nav.onGuidanceLanguageChanged()

        assertTrue(nav.ui.value.cachedPreview)
        assertEquals(cached, nav.ui.value.route)
        assertFalse(nav.ui.value.loading)
    }

    @Test
    fun aPickedPointIsRenamedWhenItsAddressArrives() {
        routing.address = Place("Cadde 12", "Fatih, İstanbul", dest.point)
        nav.selectPoint(dest.point)
        assertEquals("Cadde 12", nav.ui.value.destination?.name)
        assertEquals("Cadde 12", nav.ui.value.query)
        assertNotNull(nav.ui.value.route)
    }

    @Test
    fun aPickedPointWithoutAnAddressKeepsTheGenericName() {
        nav.selectPoint(dest.point)
        assertEquals("t${R.string.selected_place}", nav.ui.value.destination?.name)
    }

    @Test
    fun changingTheOptionsInThePreviewRoutesAgainWithThem() {
        val saved = mutableListOf<RouteOptions>()
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock }, onOptionsChanged = { saved += it })
        nav.selectPlace(dest)
        assertEquals(RouteOptions(), routing.optionsSeen.last())

        nav.setOptions(RouteOptions(avoidHighways = true))
        assertEquals(2, routing.requests.size)
        assertEquals(RouteOptions(avoidHighways = true), routing.optionsSeen.last())
        assertEquals(listOf(RouteOptions(avoidHighways = true)), saved)
        assertFalse(nav.ui.value.loading)

        nav.setOptions(RouteOptions(avoidHighways = true)) // no change, no new request
        assertEquals(2, routing.requests.size)
    }

    @Test
    fun optionsChosenBeforeRoutingAreUsedForTheFirstRoute() {
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock }, initialOptions = RouteOptions(avoidTolls = true))
        nav.selectPlace(dest)
        assertEquals(RouteOptions(avoidTolls = true), routing.optionsSeen.single())
    }

    @Test
    fun optionsChangedWhileGuidingApplyToTheNextRerouteOnly() {
        startGuidance()
        nav.setOptions(RouteOptions(avoidTolls = true))
        assertEquals(1, routing.requests.size) // guidance is not interrupted
        val off = GeoPoint(start.lat + 5 * STEP, start.lon + 0.003)
        repeat(4) { location.value = fixAt(off) }
        assertEquals(RouteOptions(avoidTolls = true), routing.optionsSeen.last())
    }

    @Test
    fun withoutGpsFixSelectingShowsAnErrorAndDoesNotRoute() {
        location.value = LocationState()
        nav.selectPlace(dest)
        assertEquals("t${R.string.gps_waiting}", nav.ui.value.error)
        assertTrue(routing.requests.isEmpty())
    }

    @Test
    fun startingGuidanceSpeaksTheFirstInstruction() {
        startGuidance()
        assertTrue(nav.ui.value.navigating)
        assertEquals(listOf("Head north"), speaker.said)
    }

    @Test
    fun turnIsAnnouncedAt600AndAt150MetresOnlyOnce() {
        startGuidance()
        speaker.said.clear()
        // Turn at point 15 = 1500 m. Point 9 is 600 m away, point 14 is 100 m away.
        for (i in 1..14) drive(i)
        repeat(3) { drive(14) } // more fixes in the same spot must not repeat anything
        // The far warning is the distance template (the test text provider returns the id), the full instruction unchanged.
        assertEquals(listOf("t${R.string.alert_distance_fmt}", "Turn right now"), speaker.said)
    }

    @Test
    fun theNowCueComesAtTheTurnAndContinueAfterALongStretch() {
        val route = straightRoute().let { r ->
            r.copy(maneuvers = listOf(
                Maneuver(1, "Depart", "", "Head north", 1500.0, 0, postVerbal = "Continue for 1.5 km"),
                Maneuver(10, "Turn right", "Turn right ahead", "Turn right now", 500.0, 15, postVerbal = "Continue for 500 m"),
                Maneuver(4, "Arrive", "", "You have arrived", 0.0, 20),
            ))
        }
        routing.routeHandler = { _, _ -> Result.success(route) }
        startGuidance()
        // A long first stretch: the departure says how far it goes.
        assertEquals(listOf("Head north Continue for 1.5 km"), speaker.said)
        speaker.said.clear()
        for (i in 1..14) drive(i)
        clock += 6_000 // the full instruction was a while ago: the "now" cue is allowed
        location.value = fixAt(GeoPoint(start.lat + 15 * STEP - 0.0002, start.lon)) // ~22 m before the turn
        assertEquals("Turn right ahead", speaker.said.last())
        // Past the turn, on a 500 m stretch: "continue for 500 m" once.
        drive(16)
        assertTrue(speaker.said.toString(), speaker.said.contains("Continue for 500 m"))
        drive(17)
        assertEquals(1, speaker.said.count { it == "Continue for 500 m" })
    }

    @Test
    fun routeRequestsCarryTheHeadingOnlyWhileMoving() {
        val headings = mutableListOf<Double?>()
        val routing = object : Routing {
            override suspend fun route(from: GeoPoint, to: GeoPoint, options: RouteOptions) = route(from, to, options, null)
            override suspend fun route(from: GeoPoint, to: GeoPoint, options: RouteOptions, headingDeg: Double?): Result<Route> {
                headings += headingDeg; return Result.success(straightRoute(from))
            }
            override suspend fun search(query: String, near: GeoPoint?) = Result.success(emptyList<Place>())
        }
        val nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock })
        location.value = LocationState(speedKmh = 50, fixAtMs = ++clock, lat = start.lat, lon = start.lon, bearing = 12f)
        nav.selectPlace(dest)
        assertEquals(12.0, headings.last()!!, 0.01)
        location.value = LocationState(speedKmh = 0, fixAtMs = ++clock, lat = start.lat, lon = start.lon, bearing = 12f)
        nav.selectPlace(dest)
        assertNull(headings.last())
        nav.shutdown()
    }

    @Test
    fun repeatedRerouteFailuresAreToldOnceAndRecoveryOnce() {
        var online = true
        routing.routeHandler = { from, _ -> if (routing.requests.size == 1 || online) Result.success(straightRoute(from)) else Result.failure(IllegalStateException("offline")) }
        startGuidance()
        online = false
        val off = GeoPoint(start.lat + 5 * STEP, start.lon + 0.0036)
        fun tryReroute() { clock += 11_000; repeat(4) { location.value = fixAt(off) } }
        tryReroute()
        assertFalse(nav.ui.value.guidanceDegraded)
        tryReroute()
        assertTrue(nav.ui.value.guidanceDegraded)
        assertEquals(1, speaker.said.count { it == "t${R.string.reroute_unavailable_voice}" })
        tryReroute()
        assertEquals(1, speaker.said.count { it == "t${R.string.reroute_unavailable_voice}" })
        assertTrue(nav.ui.value.navigating)
        assertNotNull(nav.ui.value.route) // the old route stays on screen
        online = true
        tryReroute()
        assertFalse(nav.ui.value.guidanceDegraded)
        assertEquals(1, speaker.said.count { it == "t${R.string.route_updated_voice}" })
    }

    @Test
    fun comingToRestAtTheDoorCountsAsArrival() {
        startGuidance()
        for (i in 1..19) drive(i)
        assertFalse(nav.ui.value.arrived)
        // Pull into a car park 50 m beside the end of the road and stand still for 16 s.
        val door = GeoPoint(start.lat + 20 * STEP, start.lon + 0.0006)
        repeat(17) { clock += 1000; location.value = LocationState(speedKmh = 0, fixAtMs = clock, lat = door.lat, lon = door.lon) }
        assertTrue(nav.ui.value.arrived)
        assertFalse(nav.ui.value.navigating)
    }

    @Test
    fun losingGpsAtTheDoorCountsAsArrivalOnTheClock() {
        startGuidance()
        for (i in 1..19) drive(i)
        location.value = fixAt(GeoPoint(start.lat + 19.5 * STEP, start.lon)) // 50 m before the end
        nav.checkArrivalWithoutFix(clock + 5_000)
        assertFalse(nav.ui.value.arrived)
        nav.checkArrivalWithoutFix(clock + 21_000)
        assertTrue(nav.ui.value.arrived)
    }

    @Test
    fun duringACallTheInstructionBecomesACueAndIsReadWhenTheCallEnds() {
        var onCall = false
        var cues = 0
        val nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock }, inCall = { onCall }, cue = { cues++ })
        nav.selectPlace(dest); nav.startNavigation()
        speaker.said.clear()
        onCall = true
        for (i in 1..14) drive(i) // past the far warning (600 m) and the full instruction (100 m)
        assertEquals(1, cues)
        assertTrue(speaker.said.toString(), speaker.said.none { it == "Turn right now" })
        onCall = false
        location.value = fixAt(GeoPoint(start.lat + 14.3 * STEP, start.lon))
        assertEquals(listOf("Turn right now"), speaker.said.filter { it == "Turn right now" })
        location.value = fixAt(GeoPoint(start.lat + 14.5 * STEP, start.lon))
        assertEquals(1, speaker.said.count { it == "Turn right now" })
        nav.shutdown()
    }

    @Test
    fun aMapPickJoinsTheRecentsOnceItHasAName() {
        val chosen = mutableListOf<Place>()
        val named = Place("Bağdat Caddesi 12", "Kadıköy", GeoPoint(start.lat + 0.01, start.lon))
        val routing = object : Routing {
            override suspend fun route(from: GeoPoint, to: GeoPoint, options: RouteOptions) = Result.success(straightRoute(from))
            override suspend fun search(query: String, near: GeoPoint?) = Result.success(emptyList<Place>())
            override suspend fun reverse(point: GeoPoint): Result<Place?> = Result.success(named)
        }
        val nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock }, onPlaceChosen = { chosen += it })
        nav.selectPoint(named.point)
        assertEquals(listOf(named), chosen)
        assertEquals(named, nav.ui.value.destination)
        nav.shutdown()
    }

    @Test
    fun searchResultsComeNearestFirst() {
        val far = Place("Far", "", GeoPoint(start.lat + 0.5, start.lon))
        val close = Place("Near", "", GeoPoint(start.lat + 0.01, start.lon))
        val mid = Place("Mid", "", GeoPoint(start.lat + 0.1, start.lon))
        val routing = object : Routing {
            override suspend fun route(from: GeoPoint, to: GeoPoint, options: RouteOptions) = Result.success(straightRoute(from))
            override suspend fun search(query: String, near: GeoPoint?): Result<List<Place>> = Result.success(listOf(far, close, mid))
        }
        val nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock })
        nav.onQueryChange("kafe"); nav.search()
        assertEquals(listOf("Near", "Mid", "Far"), nav.ui.value.results.map { it.name })
        nav.shutdown()
    }

    @Test
    fun aRerouteStartsAheadOfTheDriverAlongTheHeading() {
        startGuidance()
        val before = routing.requests.size
        // 300 m east of the road, heading north at 72 km/h (20 m/s): four fixes off the route.
        val off = GeoPoint(start.lat + 5 * STEP, start.lon + 0.0036)
        repeat(4) { location.value = LocationState(speedKmh = 72, fixAtMs = ++clock, lat = off.lat, lon = off.lon, bearing = 0f) }
        assertEquals(before + 1, routing.requests.size)
        val from = routing.requests.last().first
        // 20 m/s × 1.5 s = 30 m further north, same longitude.
        assertEquals(30.0, Geo.distance(off, from), 2.0)
        assertTrue(from.lat > off.lat)
        assertEquals(off.lon, from.lon, 1e-9)
    }

    @Test
    fun remainingDistanceAndNextManeuverFollowTheDriver() {
        startGuidance()
        drive(10)
        val ui = nav.ui.value
        assertEquals(1, ui.maneuverIndex)
        assertEquals(1000.0, ui.remainingM.toDouble(), 30.0)
        assertEquals(500.0, ui.distToNextM.toDouble(), 30.0)
    }

    @Test
    fun fourFixesOffTheRouteTriggerOneReroute() {
        startGuidance()
        val off = GeoPoint(start.lat + 5 * STEP, start.lon + 0.003) // roughly 250 m east of the road
        repeat(3) { location.value = fixAt(off) }
        assertEquals(1, routing.requests.size)
        location.value = fixAt(off)
        assertEquals(2, routing.requests.size)
        assertEquals(off, routing.requests.last().first)
        assertTrue(speaker.said.contains("t${R.string.rerouting_voice}"))
        assertFalse(nav.ui.value.rerouting)
    }

    @Test
    fun aSingleStrayFixDoesNotReroute() {
        startGuidance()
        location.value = fixAt(GeoPoint(start.lat + 5 * STEP, start.lon + 0.003))
        drive(6)
        drive(7)
        drive(8)
        drive(9)
        assertEquals(1, routing.requests.size)
    }

    @Test
    fun reachingTheEndStopsGuidanceAndSaysArrived() {
        startGuidance()
        for (i in 1..20) drive(i)
        val ui = nav.ui.value
        assertTrue(ui.arrived)
        assertFalse(ui.navigating)
        assertEquals(NavigationTermination.ARRIVED, ui.termination)
        assertEquals("You have arrived", speaker.said.last()) // the service's own arrival sentence (names the side)
    }

    @Test
    fun stoppingResetsEverything() {
        startGuidance()
        nav.stopNavigation()
        assertNull(nav.ui.value.route)
        assertNull(nav.ui.value.destination)
        assertFalse(nav.ui.value.navigating)
        assertEquals(NavigationTermination.USER_CANCELLED, nav.ui.value.termination)
    }

    @Test
    fun locationTrackingFailureStopsGuidanceWithTypedErrorNotArrivalOrCancellation() {
        nav.shutdown()
        nav = NavigationController(
            text, scope, location, speaker, routing, fuel,
            nowMs = { clock },
            locationUpdates = flow { throw IllegalStateException("sensor stream failed") },
        )
        nav.selectPlace(dest)
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertFalse(nav.ui.value.arrived)
        assertEquals(NavigationTermination.TRACKING_ERROR, nav.ui.value.termination)
        assertEquals("t${R.string.voice_navigation_tracking_failed}", nav.ui.value.error)
    }

    @Test
    fun gpsProviderDisabledStopsGuidanceWithItsOwnReason() {
        startGuidance()
        location.value = location.value.copy(gpsProviderEnabled = false)
        assertFalse(nav.ui.value.navigating)
        assertFalse(nav.ui.value.arrived)
        assertEquals(NavigationTermination.LOCATION_DISABLED, nav.ui.value.termination)
        assertEquals("t${R.string.voice_navigation_location_disabled}", nav.ui.value.error)
    }

    @Test
    fun locationPermissionRevokedStopsGuidanceWithItsOwnReason() {
        startGuidance()
        location.value = location.value.copy(locationPermissionGranted = false)
        assertFalse(nav.ui.value.navigating)
        assertFalse(nav.ui.value.arrived)
        assertEquals(NavigationTermination.LOCATION_PERMISSION_REVOKED, nav.ui.value.termination)
        assertEquals("t${R.string.voice_navigation_permission_revoked}", nav.ui.value.error)
    }

    @Test
    fun fuelSearchUsesTheRoadAheadWhileGuidingAndTheSurroundingsOtherwise() {
        nav.findFuel()
        assertEquals(1, fuel.nearCalls)
        assertEquals(0, fuel.alongCalls)
        assertFalse(nav.fuel.value.alongRoute)

        startGuidance()
        nav.findFuel()
        assertEquals(1, fuel.alongCalls)
        assertTrue(fuel.alongPoints >= 2)
        assertTrue(nav.fuel.value.alongRoute)
        assertEquals("Opet", nav.fuel.value.stations.single().place.name)
    }

    @Test
    fun theStopSearchLooksForFuel() {
        nav.findFuel()
        assertEquals(listOf(StopKind.FUEL), fuel.sourcesSeen.map { it.kind })
    }

    @Test
    fun detourSetsTheStopAsDestinationAndRemembersTheFinalOne() {
        startGuidance()
        drive(3)
        val stop = Place("Opet", "", GeoPoint(start.lat + 0.005 + 3 * STEP, start.lon))
        nav.detourVia(stop)
        val ui = nav.ui.value
        assertEquals(stop, ui.destination)
        assertEquals(dest, ui.finalDestination)
        assertTrue(ui.navigating)
        assertEquals(stop.point, routing.requests.last().second)
        assertFalse(nav.fuel.value.visible)
    }

    @Test
    fun arrivingAtTheStopOffersToContinueAndContinuingRoutesToTheFinalDestination() {
        startGuidance()
        drive(3)
        val stop = Place("Opet", "", GeoPoint(start.lat + 3 * STEP + 5 * STEP, start.lon))
        nav.detourVia(stop) // the fake returns a 2 km straight road from the driver; shape ends at point 23
        location.value = fixAt(nav.ui.value.route!!.shape.last())
        assertTrue(nav.ui.value.arrived)
        assertEquals("t${R.string.stop_arrived}", speaker.said.last())

        nav.continueToFinal()
        val ui = nav.ui.value
        assertTrue(ui.navigating)
        assertFalse(ui.arrived)
        assertEquals(dest, ui.destination)
        assertNull(ui.finalDestination)
        assertEquals(dest.point, routing.requests.last().second)
    }

    // ---- typo tolerance ----

    private fun typoNav(known: List<Place> = emptyList(), chosen: MutableList<Place> = mutableListOf()) {
        nav.shutdown()
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock }, knownPlaces = { known }, onPlaceChosen = { chosen += it }, searchGapMs = 0)
    }

    @Test
    fun aMistypedPlaceFindsResultsThroughACorrectedSpellingWithoutStartingARoute() {
        typoNav()
        val taksim = Place("Taksim Meydanı", "İstanbul", GeoPoint(41.037, 28.985))
        routing.searchHandler = { q -> Result.success(if (q == "Taksim") listOf(taksim) else emptyList()) }
        nav.onQueryChange("taksm")
        nav.search()
        assertEquals(listOf("taksm", "Taksim"), routing.searches)
        assertEquals(listOf(taksim), nav.ui.value.results)
        assertEquals("Taksim", nav.ui.value.resultsFor)
        assertNull(nav.ui.value.error)
        assertTrue(routing.requests.isEmpty())
        assertNull(nav.ui.value.route)
    }

    @Test
    fun anExactHitNeverTriggersExtraSearches() {
        typoNav()
        routing.searchResults = listOf(dest)
        nav.onQueryChange("Dest")
        nav.search()
        assertEquals(listOf("Dest"), routing.searches)
        assertNull(nav.ui.value.resultsFor)
    }

    @Test
    fun nothingFoundAnywhereOffersADidYouMeanWithoutRouting() {
        typoNav()
        nav.onQueryChange("taksm")
        nav.search()
        assertTrue(nav.ui.value.results.isEmpty())
        assertEquals("Taksim", nav.ui.value.suggestion)
        assertEquals("t${R.string.no_results}", nav.ui.value.error)
        assertTrue(routing.requests.isEmpty())
        assertTrue(routing.searches.size in 2..4)
    }

    @Test
    fun anUnrelatedQueryGetsNoSuggestion() {
        typoNav()
        nav.onQueryChange("qwzxv")
        nav.search()
        assertNull(nav.ui.value.suggestion)
        assertEquals("t${R.string.no_results}", nav.ui.value.error)
    }

    @Test
    fun editingTheQueryClearsTheSuggestionAndTheNote() {
        typoNav()
        nav.onQueryChange("taksm")
        nav.search()
        nav.onQueryChange("taksim")
        assertNull(nav.ui.value.suggestion)
        assertNull(nav.ui.value.resultsFor)
    }

    @Test
    fun aVeryCloseSavedPlaceIsListedEvenWhenTheNetworkFindsNothing() {
        val iskele = Place("Kadıköy İskele", "", GeoPoint(40.99, 29.02))
        typoNav(known = listOf(iskele))
        nav.onQueryChange("kadikoy iskele")
        nav.search()
        assertTrue(iskele in nav.ui.value.results)
        assertNull(nav.ui.value.suggestion)
        assertTrue(routing.requests.isEmpty())
    }

    @Test
    fun aFailedSearchDoesNotTryCorrectedSpellings() {
        typoNav()
        routing.searchHandler = { Result.failure(java.io.IOException("offline")) }
        nav.onQueryChange("taksm")
        nav.search()
        assertEquals(listOf("taksm"), routing.searches)
        assertEquals("t${R.string.search_failed}", nav.ui.value.error)
    }

    @Test
    fun chosenPlacesAreReportedButAMapPointIsNot() {
        val chosen = mutableListOf<Place>()
        typoNav(chosen = chosen)
        nav.selectPlace(dest)
        assertEquals(listOf(dest), chosen)
        nav.selectPoint(GeoPoint(41.02, 29.01))
        assertEquals(listOf(dest), chosen)
    }

    @Test fun parkingRouteDoesNotCopyTheSpotIntoRecentDestinations() {
        val chosen = mutableListOf<Place>()
        typoNav(chosen = chosen)
        nav.selectPlace(dest, addToRecents = false)
        assertEquals(dest, nav.ui.value.destination)
        assertNotNull(nav.ui.value.route)
        assertTrue(chosen.isEmpty())
    }

    @Test fun unsafeDetourPreservesTheActiveRouteAndDestination() {
        startGuidance()
        drive(8)
        val before = nav.ui.value
        routing.routeHandler = { _, _ -> Result.success(straightRoute(start)) }
        nav.detourVia(Place("Station", "", GeoPoint(41.03, 29.0)))
        val after = nav.ui.value
        assertTrue(after.navigating)
        assertFalse(after.rerouting)
        assertEquals(before.destination, after.destination)
        assertEquals(before.route, after.route)
        assertEquals(before.progressIndex, after.progressIndex)
        assertEquals("t${R.string.route_failed}", after.error)
    }

    @Test fun staleFixCannotStartARouteOrAdvanceGuidance() {
        clock += 6_000
        nav.selectPlace(dest)
        assertTrue(routing.requests.isEmpty())
        assertEquals("t${R.string.gps_waiting}", nav.ui.value.error)
        drive(0)
        startGuidance()
        val remaining = nav.ui.value.remainingM
        location.value = location.value.copy(fixAtMs = clock - 6_000, lat = dest.point.lat)
        assertTrue(nav.ui.value.navigating)
        assertFalse(nav.ui.value.arrived)
        assertEquals(remaining, nav.ui.value.remainingM)
    }

    @Test fun selectingNewDestinationDuringGuidanceReturnsToPreview() {
        startGuidance()
        drive(10)
        speaker.said.clear()
        nav.selectPlace(Place("Other", "", GeoPoint(41.03, 29.0)))
        assertFalse(nav.ui.value.navigating)
        drive(14)
        assertTrue(speaker.said.isEmpty())
        nav.startNavigation()
        assertTrue(nav.ui.value.navigating)
    }

    @Test fun confirmedReplacementKeepsGuidingUntilTheNewRouteIsReadyWithoutRestartingTheRide() {
        nav.shutdown()
        var starts = 0
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock },
            beforeStart = { starts++; true })
        val ride = bindRide()
        nav.selectPlace(dest)
        nav.addStop(Place("Via", "", GeoPoint(41.012, 29.0)))
        nav.startNavigation()
        nav.detourVia(Place("Pump", "", dest.point))
        drive(2)
        val previous = nav.ui.value
        val pending = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> pending.await() }
        val next = straightRoute(previous.route!!.shape[2])
        val replacement = Place("Other", "", next.shape.last())
        nav.replaceDestination(replacement)
        assertTrue(nav.ui.value.rerouting)
        assertEquals(previous.destination, nav.ui.value.destination)
        assertEquals(previous.route, nav.ui.value.route)
        assertEquals(dest, nav.ui.value.finalDestination)
        drive(3)
        assertTrue(nav.ui.value.remainingM < previous.remainingM)
        pending.complete(Result.success(next))
        val ui = nav.ui.value
        assertEquals(replacement, ui.destination)
        assertEquals(next, ui.route)
        assertNull(ui.finalDestination)
        assertTrue(ui.stops.isEmpty())
        assertTrue(ui.navigating)
        assertFalse(ui.rerouting)
        assertNull(ui.error)
        assertEquals(1, starts)
        assertTrue(keepsRideAlive)
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
        drive(8)
        assertTrue(nav.ui.value.remainingM < ui.remainingM)
    }

    @Test fun failedCancelledOrUnsafeReplacementKeepsTheOriginalRouteAndProgress() {
        val chosen = mutableListOf<Place>()
        typoNav(chosen = chosen)
        startGuidance()
        drive(8)
        val original = nav.ui.value
        val replacement = Place("Other", "", GeoPoint(41.03, 29.0))
        routing.routeHandler = { _, _ -> Result.failure(IOException("offline")) }
        nav.replaceDestination(replacement)
        assertEquals("t${R.string.route_failed}", nav.ui.value.error)
        routing.routeHandler = { _, _ -> throw CancellationException("cancelled") }
        nav.replaceDestination(replacement)
        assertFalse(nav.ui.value.rerouting)
        routing.routeHandler = { _, _ -> Result.success(straightRoute(start)) } // Already 800 m behind.
        nav.replaceDestination(replacement)
        assertEquals("t${R.string.route_failed}", nav.ui.value.error)
        assertEquals(original.route, nav.ui.value.route)
        assertEquals(original.destination, nav.ui.value.destination)
        assertEquals(original.remainingM, nav.ui.value.remainingM)
        assertEquals(listOf(dest), chosen)
        drive(10)
        assertTrue(nav.ui.value.navigating)
        assertTrue(nav.ui.value.remainingM < original.remainingM)
    }

    @Test fun lateReplacementCannotOverrideANewerChoiceOrReviveStoppedGuidance() {
        startGuidance()
        val old = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> withContext(NonCancellable) { old.await() } }
        nav.replaceDestination(Place("Old", "", dest.point))
        val latest = dest.copy(name = "Latest")
        routing.routeHandler = null
        nav.replaceDestination(latest)
        old.complete(Result.success(straightRoute()))
        assertEquals(latest, nav.ui.value.destination)
        assertTrue(nav.ui.value.navigating)
        val pending = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> withContext(NonCancellable) { pending.await() } }
        nav.replaceDestination(dest)
        nav.stopNavigation()
        pending.complete(Result.success(straightRoute()))
        assertFalse(nav.ui.value.navigating)
        assertNull(nav.ui.value.route)
        assertEquals(NavigationTermination.USER_CANCELLED, nav.ui.value.termination)
    }

    @Test fun invalidRoutingRepliesBecomeErrorsInsteadOfCrashingGuidance() {
        val valid = straightRoute()
        for (bad in listOf(valid.copy(shape = emptyList()), valid.copy(maneuvers = emptyList()),
            valid.copy(distanceM = Double.NaN), valid.copy(maneuvers = listOf(valid.maneuvers[0].copy(beginIndex = 999))))) {
            routing.routeHandler = { _, _ -> Result.success(bad) }
            nav.selectPlace(dest)
            nav.startNavigation()
            assertNull(nav.ui.value.route)
            assertFalse(nav.ui.value.navigating)
            assertEquals("t${R.string.route_failed}", nav.ui.value.error)
        }
    }

    @Test fun providerLossCancelsAnInFlightDetour() = runBlocking {
        startGuidance()
        val result = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> result.await() }
        nav.detourVia(Place("Stop", "", GeoPoint(41.01, 29.0)))
        assertTrue(nav.ui.value.rerouting)
        location.value = location.value.copy(gpsProviderEnabled = false)
        result.complete(Result.success(straightRoute()))
        assertFalse(nav.ui.value.navigating)
        assertFalse(nav.ui.value.rerouting)
        assertEquals(dest, nav.ui.value.destination)
        assertNull(nav.ui.value.finalDestination)
        assertEquals(NavigationTermination.LOCATION_DISABLED, nav.ui.value.termination)
    }

    @Test fun editingQueryCancelsTheOldSearchBeforeItCanPublish() = runBlocking {
        val result = CompletableDeferred<Result<List<Place>>>()
        routing.searchHandler = { result.await() }
        nav.onQueryChange("Old place")
        nav.search()
        assertTrue(nav.ui.value.searching)
        nav.onQueryChange("New place")
        result.complete(Result.success(listOf(dest)))
        assertFalse(nav.ui.value.searching)
        assertTrue(nav.ui.value.results.isEmpty())
        assertEquals("New place", nav.ui.value.query)
    }

    @Test fun editingClearsVisibleResultsAndACancelledReplyCannotOverwriteTheSameQuery() {
        routing.searchResults = listOf(dest)
        nav.onQueryChange("Dest")
        nav.search()
        assertEquals(listOf(dest), nav.ui.value.results)
        nav.onQueryChange("D")
        assertTrue(nav.ui.value.results.isEmpty())
        val pending = CompletableDeferred<Result<List<Place>>>()
        routing.searchHandler = { withContext(NonCancellable) { pending.await() } }
        nav.onQueryChange("Dest")
        nav.search()
        nav.onQueryChange("De")
        nav.onQueryChange("Dest")
        val fresh = listOf(dest.copy(name = "New result"))
        routing.searchHandler = { Result.success(fresh) }
        nav.search()
        pending.complete(Result.success(listOf(dest)))
        assertEquals(fresh, nav.ui.value.results)
        assertNull(nav.ui.value.error)
        assertFalse(nav.ui.value.searching)
    }

    @Test fun aLateMapAddressCannotReplaceTheStopSearchQuery() {
        val address = CompletableDeferred<Result<Place?>>()
        routing.reverseHandler = { address.await() }
        nav.selectPoint(dest.point)
        nav.onQueryChange("Stop")
        val stop = Place("Stop", "", start)
        routing.searchResults = listOf(stop)
        nav.search()
        address.complete(Result.success(dest))
        assertEquals(dest, nav.ui.value.destination)
        assertEquals("Stop", nav.ui.value.query)
        assertEquals(listOf(stop), nav.ui.value.results)
    }

    @Test fun routePreviewCannotStartGuidanceWithAnExpiredFix() {
        nav.selectPlace(dest)
        clock += 6_000
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertTrue(speaker.said.isEmpty())
        assertEquals("t${R.string.gps_waiting}", nav.ui.value.error)
    }

    @Test fun optionChangeWhileLoadingReplacesThePendingRouteRequest() = runBlocking {
        val first = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> first.await() }
        nav.selectPlace(dest)
        routing.routeHandler = { from, _ -> Result.success(straightRoute(from)) }
        nav.setOptions(RouteOptions(avoidTolls = true))
        assertEquals(2, routing.requests.size)
        assertFalse(nav.ui.value.loading)
        assertNotNull(nav.ui.value.route)
        first.complete(Result.success(straightRoute()))
        assertTrue(nav.options.value.avoidTolls)
    }

    @Test fun failedOptionChangeCannotStartTheOldRouteWithDifferentOptions() {
        nav.selectPlace(dest)
        routing.routeHandler = { _, _ -> Result.failure(java.io.IOException("offline")) }
        nav.setOptions(RouteOptions(avoidTolls = true))
        assertNull(nav.ui.value.route)
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertEquals("t${R.string.route_failed}", nav.ui.value.error)
    }

    @Test fun rejectedForegroundTrackingDoesNotStartGuidanceOrSpeakDeparture() {
        nav.shutdown()
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock }, beforeStart = { false })
        nav.selectPlace(dest)
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertTrue(speaker.said.isEmpty())
        assertEquals("t${R.string.ride_start_error}", nav.ui.value.error)
    }

    @Test fun repeatedStartDoesNotResetProgressOrRepeatDeparture() {
        startGuidance()
        drive(10)
        val remaining = nav.ui.value.remainingM
        val said = speaker.said.toList()
        nav.startNavigation()
        assertEquals(remaining, nav.ui.value.remainingM)
        assertEquals(said, speaker.said)
    }

    @Test fun finishingAlsoCancelsAPendingSearch() = runBlocking {
        val result = CompletableDeferred<Result<List<Place>>>()
        routing.searchHandler = { result.await() }
        nav.onQueryChange("Old place")
        nav.search()
        nav.stopNavigation()
        result.complete(Result.success(listOf(dest)))
        assertTrue(nav.ui.value.results.isEmpty())
        assertFalse(nav.ui.value.searching)
    }

    @Test fun failedContinuationKeepsTheStopAndOffersRetry() {
        startGuidance()
        nav.detourVia(Place("Stop", "", dest.point))
        location.value = fixAt(nav.ui.value.route!!.shape.last())
        assertTrue(nav.ui.value.arrived)
        routing.routeHandler = { _, _ -> Result.failure(java.io.IOException("offline")) }
        nav.continueToFinal()
        assertTrue(nav.ui.value.arrived)
        assertEquals(dest, nav.ui.value.finalDestination)
        assertFalse(nav.ui.value.loading)
    }

    private var keepsRideAlive = false
    private var token = 0L
    private fun bindRide(): RideSessionController {
        val ride = RideSessionController(scope, { null }, { token = it }, {}, {}, { true }, {}, { clock })
        NavigationRideLifecycle(scope, nav, ride) { keepsRideAlive = it }
        assertTrue(ride.requestStart(true))
        assertTrue(ride.serviceStarted(token))
        return ride
    }

    @Test fun finalArrivalEndsTheRideWithoutClearingTheArrivalSummary() {
        val ride = bindRide()
        startGuidance()
        assertTrue(keepsRideAlive)
        drive(20)
        assertEquals(RidePhase.IDLE, ride.state.value.phase)
        assertTrue(nav.ui.value.arrived)
        assertEquals(NavigationTermination.ARRIVED, nav.ui.value.termination)
        assertFalse(keepsRideAlive)
    }

    @Test fun acknowledgingFinalArrivalClearsSummaryAndKeepsArrivalReason() {
        startGuidance()
        drive(20)
        assertTrue(nav.ui.value.arrived)
        nav.dismissArrival()
        assertFalse(nav.ui.value.arrived)
        assertNull(nav.ui.value.route)
        assertNull(nav.ui.value.destination)
        assertEquals(NavigationTermination.ARRIVED, nav.ui.value.termination)
    }

    @Test fun dismissingAnOldArrivalCannotCancelGuidanceOrAPlannedStop() {
        val ride = bindRide()
        startGuidance()
        nav.dismissArrival()
        assertTrue(nav.ui.value.navigating)
        nav.detourVia(Place("Stop", "", dest.point))
        location.value = fixAt(nav.ui.value.route!!.shape.last())
        assertTrue(nav.ui.value.arrived)
        nav.dismissArrival()
        assertEquals(dest, nav.ui.value.finalDestination)
        assertTrue(nav.ui.value.arrived)
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
    }

    @Test fun plannedStopAndFailedContinuationKeepTheRideAliveUntilUserFinishes() {
        val ride = bindRide()
        startGuidance()
        nav.detourVia(Place("Stop", "", dest.point))
        location.value = fixAt(nav.ui.value.route!!.shape.last())
        assertTrue(keepsRideAlive)
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
        routing.routeHandler = { _, _ -> Result.failure(java.io.IOException("offline")) }
        nav.continueToFinal()
        assertTrue(keepsRideAlive)
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
        nav.stopNavigation()
        assertEquals(RidePhase.IDLE, ride.state.value.phase)
        assertFalse(keepsRideAlive)
    }

    @Test fun stopArrivalAndContinuationDoNotEndTheRideBetweenLegs() {
        val ride = bindRide()
        startGuidance()
        nav.detourVia(Place("Stop", "", dest.point))
        location.value = fixAt(nav.ui.value.route!!.shape.last())
        nav.continueToFinal()
        assertTrue(nav.ui.value.navigating)
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
        assertTrue(keepsRideAlive)
    }

    @Test fun notificationStopAtAStopCancelsThePendingContinuationAndLateReply() = runBlocking {
        val ride = bindRide()
        startGuidance()
        nav.detourVia(Place("Stop", "", dest.point))
        location.value = fixAt(nav.ui.value.route!!.shape.last())
        val result = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> result.await() }
        nav.continueToFinal()
        assertTrue(nav.ui.value.loading)
        val announcements = speaker.said.toList()
        ride.stop()
        result.complete(Result.success(straightRoute()))
        assertEquals(RidePhase.IDLE, ride.state.value.phase)
        assertFalse(nav.ui.value.navigating)
        assertFalse(nav.ui.value.loading)
        assertNull(nav.ui.value.finalDestination)
        assertEquals(announcements, speaker.said)
        assertFalse(keepsRideAlive)
    }

    @Test fun serviceDestructionStopsGuidanceAndFreshGpsCannotReviveIt() {
        val ride = bindRide()
        startGuidance()
        ride.serviceDestroyed(token)
        drive(10)
        assertEquals(RideFailure.INTERRUPTED, ride.state.value.failure)
        assertFalse(nav.ui.value.navigating)
        assertFalse(keepsRideAlive)
    }

    @Test fun permissionLossEndsTheRideAndPreservesTheTypedNavigationError() {
        val ride = bindRide()
        startGuidance()
        location.value = location.value.copy(locationPermissionGranted = false)
        assertEquals(RidePhase.IDLE, ride.state.value.phase)
        assertEquals(RideFailure.PERMISSION, ride.state.value.failure)
        assertEquals(NavigationTermination.LOCATION_PERMISSION_REVOKED, nav.ui.value.termination)
        assertEquals("t${R.string.voice_navigation_permission_revoked}", nav.ui.value.error)
    }

    @Test fun oldCancellationUiDoesNotStopANewManualRideWhenQueryChanges() {
        val ride = bindRide()
        startGuidance()
        nav.stopNavigation()
        assertEquals(RidePhase.IDLE, ride.state.value.phase)
        assertTrue(ride.requestStart(true))
        assertTrue(ride.serviceStarted(token))
        nav.onQueryChange("Another destination")
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
    }

    @Test fun cachedPreviewNearRouteShowsWithoutHttpUntilExplicitRefresh() {
        val route = straightRoute()
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
        )
        val preview = CachedRoutePreview(dest, emptyList(), RouteOptions(), route)
        assertTrue(guarded.restoreCachedPreview(preview))
        assertTrue(guarded.ui.value.cachedPreview)
        assertFalse(guarded.ui.value.cachedPreviewStartBlocked)
        assertFalse(guarded.ui.value.navigating)
        assertTrue(routing.requests.isEmpty())

        assertTrue(guarded.refreshCachedPreview())
        assertEquals(1, routing.requests.size)
        assertFalse(guarded.ui.value.cachedPreview)
        guarded.shutdown()
    }

    @Test fun farAwayCachedStartIsBlockedWithoutBeforeStartVoiceOrService() {
        val before = intArrayOf(0)
        val route = straightRoute()
        location.value = fixAt(GeoPoint(42.0, 29.0))
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { before[0]++; true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        assertTrue(guarded.ui.value.cachedPreviewStartBlocked)
        val announcements = speaker.said.toList()

        guarded.startNavigation()

        assertFalse(guarded.ui.value.navigating)
        assertEquals(0, before[0])
        assertEquals(announcements, speaker.said)
        assertTrue(routing.requests.isEmpty())
        guarded.shutdown()
    }

    @Test fun failedCachedRefreshKeepsCachedRouteAndDoesNotInvalidatePersistedFallback() {
        var invalidated = 0
        val route = straightRoute()
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
            onUserRouteChoice = { invalidated++ },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        routing.routeHandler = { _, _ -> Result.failure(IOException("offline")) }

        assertTrue(guarded.refreshCachedPreview())

        assertTrue(guarded.ui.value.cachedPreview)
        assertTrue(guarded.ui.value.cachedPreviewRefreshFailed)
        assertEquals(route, guarded.ui.value.route)
        assertEquals(0, invalidated)
        guarded.shutdown()
    }

    @Test fun invalidCachedGeometryIsRejectedWithoutChangingPreview() {
        val before = nav.ui.value
        val bad = straightRoute().copy(distanceM = 50_000.0)
        assertFalse(nav.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), bad)))
        assertEquals(before, nav.ui.value)
    }

    @Test fun cachedStartAt149mIsBlockedAndDoesNotAnnouncePassedInstruction() {
        val before = intArrayOf(0)
        val route = straightRoute()
        location.value = fixAt(GeoPoint(41.00134, 29.0)) // ~149 m along the saved route
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { before[0]++; true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        assertTrue(guarded.ui.value.cachedPreviewStartBlocked)
        val announcements = speaker.said.toList()

        guarded.startNavigation()

        assertFalse(guarded.ui.value.navigating)
        assertEquals(0, before[0])
        assertEquals(announcements, speaker.said)
        assertTrue(routing.requests.isEmpty())
        guarded.shutdown()
    }

    @Test fun cachedStartNearOriginSpeaksDepartureButNotPassedStop() {
        val route = straightRoute()
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        assertFalse(guarded.ui.value.cachedPreviewStartBlocked)

        guarded.startNavigation()

        assertTrue(guarded.ui.value.navigating)
        assertTrue(speaker.said.contains("Head north"))
        assertFalse(speaker.said.any { it.contains("Stop") })
        assertTrue(routing.requests.isEmpty())
        guarded.shutdown()
    }

    @Test fun cachedRefreshLateReplyAfterCancelIsIgnored() = runBlocking {
        val route = straightRoute()
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        val result = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> result.await() }
        assertTrue(guarded.refreshCachedPreview())
        assertTrue(guarded.ui.value.loading)

        guarded.stopNavigation()
        result.complete(Result.success(straightRoute(GeoPoint(41.1, 29.0))))

        assertNull(guarded.ui.value.route)
        assertNull(guarded.ui.value.destination)
        assertFalse(guarded.ui.value.navigating)
        assertFalse(guarded.ui.value.loading)
        guarded.shutdown()
    }

    @Test fun cachedStartUsesElapsedFixAgeAndRequiresLocationPermission() {
        val before = intArrayOf(0)
        val route = straightRoute()
        location.value = LocationState(
            speedKmh = 0, fixAtMs = clock, elapsedRealtimeMs = 1_000,
            lat = start.lat, lon = start.lon, gpsProviderEnabled = true, locationPermissionGranted = false,
        )
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { before[0]++; true }, nowMs = { clock }, nowElapsedMs = { 100_000 },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        assertTrue(guarded.ui.value.cachedPreviewStartBlocked)
        guarded.startNavigation()
        assertFalse(guarded.ui.value.navigating)
        assertEquals(0, before[0])
        guarded.shutdown()
    }

    @Test fun cachedPreviewEditingApisAreHardBlockedWithoutHttp() {
        val route = straightRoute()
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        val before = guarded.ui.value
        val options = guarded.options.value

        guarded.addStop(Place("Blocked", "", GeoPoint(41.01, 29.0)))
        guarded.removeStop(0)
        guarded.chooseRoute(0)
        guarded.setOptions(RouteOptions(avoidHighways = true, avoidTolls = true))

        assertEquals(before, guarded.ui.value)
        assertEquals(options, guarded.options.value)
        assertTrue(routing.requests.isEmpty())
        guarded.shutdown()
    }

    @Test fun leavingCachedPreviewInvalidatesPersistedTripBeforeProcessDeath() {
        var invalidated = 0
        val route = straightRoute()
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
            onUserRouteChoice = { invalidated++ },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        assertTrue(guarded.refreshCachedPreview())
        assertEquals(1, invalidated)

        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        guarded.selectPlace(Place("New", "", GeoPoint(41.02, 29.0)))
        assertEquals(2, invalidated)
        guarded.shutdown()
    }

    @Test fun cachedStartRejectsWhenStopIsAlreadyAtOrBehindProgress() {
        val shortShape = (0..3).map { GeoPoint(41.0 + it * 0.0001, 29.0) } // ~10 m segments
        val stop = Place("S", "", shortShape[1])
        val stopRoute = Route(
            shortShape,
            listOf(
                Maneuver(1, "Go", "", "Go", 10.0, 0),
                Maneuver(4, "Stop", "", "Stop", 0.0, 1, isStop = true),
                Maneuver(4, "Arrive", "", "Arrive", 0.0, 3),
            ),
            30.0,
            10.0,
            listOf(1),
        )
        location.value = fixAt(shortShape[2])
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(Place("D", "", shortShape.last()), listOf(stop), RouteOptions(), stopRoute)))
        assertTrue(guarded.ui.value.cachedPreviewStartBlocked)
        guarded.startNavigation()
        assertFalse(guarded.ui.value.navigating)
        assertTrue(routing.requests.isEmpty())
        guarded.shutdown()
    }

    @Test fun explicitRouteChoiceNotifiesOwnerEvenWithoutCachedPreview() {
        var invalidated = 0
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
            onUserRouteChoice = { invalidated++ },
        )
        guarded.selectPlace(dest)
        assertEquals(1, invalidated)
        guarded.shutdown()
    }

    @Test fun noOpRouteCommandsDoNotInvalidatePersistedRecord() {
        var invalidated = 0
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
            onUserRouteChoice = { invalidated++ },
        )
        guarded.addStop(Place("S", "", GeoPoint(41.01, 29.0)))
        guarded.removeStop(0)
        guarded.setOptions(RouteOptions())
        guarded.chooseRoute(0)
        assertEquals(0, invalidated)
        assertEquals(0L, guarded.userRouteChoiceCount())
        guarded.shutdown()
    }

    @Test fun stopNavigationNotifiesOwnerSynchronouslyBeforeReturn() {
        var invalidated = 0
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
            onUserRouteChoice = { invalidated++ },
        )
        guarded.stopNavigation()
        assertEquals(1, invalidated)
        guarded.shutdown()
    }

    @Test fun cachedRouteNeedsNetworkIsExplicitAndDoesNotRoute() {
        nav.markCachedRouteNeedsNetwork()
        assertTrue(nav.ui.value.cachedRouteNeedsNetwork)
        assertTrue(routing.requests.isEmpty())
        assertFalse(nav.ui.value.navigating)
    }

    @Test fun slicedCachedStartSpeaksNextLegNotPassedStop() {
        val shape = (0..4).map { GeoPoint(41.0 + it * 0.0009, 29.0) }
        val stop = Place("Stop1", "", shape[2])
        val full = Route(
            shape,
            listOf(
                Maneuver(1, "Go1", "", "Go1", 100.0, 0),
                Maneuver(4, "Stop1", "", "Stop1", 0.0, 2, isStop = true),
                Maneuver(1, "Go2", "", "Go2", 100.0, 2),
                Maneuver(4, "Arrive", "", "Arrive", 0.0, 4),
            ),
            400.0,
            20.0,
            listOf(2),
        )
        val sliced = com.ridedeck.app.data.RouteGeometrySlice.afterPassedStop(full, listOf(stop), 1)!!
        location.value = fixAt(sliced.shape.first())
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(Place("D", "", sliced.shape.last()), emptyList(), RouteOptions(), sliced)))
        guarded.startNavigation()

        assertTrue(guarded.ui.value.navigating)
        assertEquals("Go2", guarded.ui.value.route!!.maneuvers.first().instruction)
        assertTrue(speaker.said.any { it.contains("Go2") })
        assertFalse(speaker.said.any { it.contains("Stop1") })
        guarded.shutdown()
    }

    private fun oppositeFix(index: Int) = LocationState(
        speedKmh = 50, fixAtMs = ++clock, lat = start.lat + index * STEP, lon = start.lon, bearing = 180f,
        gpsProviderEnabled = true, locationPermissionGranted = true,
    )

    @Test fun wrongWayDrivingAnnouncesUTurnOnceAndRecomputesTheRoute() {
        startGuidance()
        speaker.said.clear()
        val before = routing.requests.size
        location.value = oppositeFix(1)
        location.value = oppositeFix(2)
        assertEquals("two wrong-way fixes are not enough", before, routing.requests.size)
        location.value = oppositeFix(3)
        assertEquals("wrong-way must trigger one re-route", before + 1, routing.requests.size)
        assertEquals(1, speaker.said.count { it == "t${R.string.wrong_way_uturn_voice}" })
        // The episode is announced once, not on every further reversed fix.
        location.value = oppositeFix(4)
        location.value = oppositeFix(5)
        assertEquals(1, speaker.said.count { it == "t${R.string.wrong_way_uturn_voice}" })
    }

    @Test fun wrongWayMatchBehindProgressCountsAsOffRouteWithoutRewinding() {
        startGuidance()
        for (i in 1..10) drive(i)
        val progress = nav.ui.value.progressIndex
        assertTrue(progress >= 8)
        val behind = (progress - 3).coerceAtLeast(0)
        location.value = fixAt(GeoPoint(start.lat + behind * STEP, start.lon))
        assertEquals("a match three segments back must not move progress", progress, nav.ui.value.progressIndex)
        assertFalse(nav.ui.value.arrived)
        assertTrue(nav.ui.value.navigating)
    }

    @Test fun midRouteStandstillNearTheDestinationDoesNotArrive() {
        val mid = Place("Mid", "", GeoPoint(start.lat + 10 * STEP + 0.0004, start.lon))
        routing.routeHandler = { _, _ -> Result.success(straightRoute()) }
        nav.selectPlace(mid)
        nav.startNavigation()
        for (i in 1..10) drive(i)
        assertFalse(nav.ui.value.arrived)
        repeat(17) {
            clock += 1_000
            location.value = LocationState(
                speedKmh = 0, fixAtMs = clock, lat = mid.point.lat, lon = mid.point.lon,
                gpsProviderEnabled = true, locationPermissionGranted = true,
            )
        }
        assertFalse("standing near the destination mid-route is not arrival", nav.ui.value.arrived)
        assertTrue(nav.ui.value.navigating)
    }

    @Test fun standingStillAtTheRoutesEndStillArrives() {
        routing.routeHandler = { _, _ -> Result.success(straightRoute()) }
        nav.selectPlace(dest)
        nav.startNavigation()
        for (i in 1..19) drive(i)
        assertFalse(nav.ui.value.arrived)
        repeat(17) {
            clock += 1_000
            location.value = LocationState(
                speedKmh = 0, fixAtMs = clock, lat = start.lat + 20 * STEP, lon = start.lon,
                gpsProviderEnabled = true, locationPermissionGranted = true,
            )
        }
        assertTrue(nav.ui.value.arrived)
        assertFalse(nav.ui.value.navigating)
    }

    @Test fun losingGpsNearTheDestinationMidRouteDoesNotArrive() {
        val mid = Place("Mid", "", GeoPoint(start.lat + 10 * STEP + 0.0004, start.lon))
        routing.routeHandler = { _, _ -> Result.success(straightRoute()) }
        nav.selectPlace(mid)
        nav.startNavigation()
        for (i in 1..10) drive(i)
        location.value = fixAt(GeoPoint(mid.point.lat, mid.point.lon))
        nav.checkArrivalWithoutFix(clock + 5_000)
        assertEquals(1000.0, nav.ui.value.remainingM.toDouble(), 100.0)
        nav.checkArrivalWithoutFix(clock + 21_000)
        assertFalse("a mid-route pass near the destination is not arrival", nav.ui.value.arrived)
        assertTrue(nav.ui.value.navigating)
    }

    @Test fun anOldRouteCannotStartUntilItIsRefreshed() {
        nav.selectPlace(dest)
        assertNotNull(nav.ui.value.route)
        clock += NavigationController.ROUTE_STALE_MS + 1
        location.value = fixAt(start)
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertEquals("t${R.string.route_stale_error}", nav.ui.value.error)
        assertEquals(1, routing.requests.size)
        assertTrue(nav.ui.value.canRefreshPreview)
        assertTrue(nav.refreshPreview())
        assertFalse(nav.ui.value.canRefreshPreview)
        assertNull(nav.ui.value.error)
        assertFalse(nav.ui.value.navigating)
        nav.startNavigation()
        assertTrue(nav.ui.value.navigating)
    }

    @Test fun aRouteWhoseStartIsFarAwayCannotStart() {
        nav.selectPlace(dest)
        location.value = fixAt(GeoPoint(start.lat, start.lon + 0.005))
        nav.startNavigation()
        assertFalse(nav.ui.value.navigating)
        assertEquals("t${R.string.route_start_far_error}", nav.ui.value.error)
        assertEquals(1, routing.requests.size)
    }

    @Test fun rejectedStartDoesNotRequestTrackingOrStopAManualRideAndRetryClearsTheError() {
        nav.shutdown()
        var starts = 0
        val requestStart = { starts++; true }
        nav = NavigationController(text, scope, location, speaker, routing, fuel, nowMs = { clock }, beforeStart = requestStart)
        val ride = bindRide()
        nav.selectPlace(dest)
        drive(10)
        afterRidePermissions(startTracking = false, requestStart = requestStart, onStarted = nav::startNavigation)
        assertTrue(nav.ui.value.canRefreshPreview)
        assertEquals(0, starts)
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
        assertTrue(speaker.said.isEmpty())
        drive(0)
        afterRidePermissions(startTracking = false, requestStart = requestStart, onStarted = nav::startNavigation)
        assertEquals(1, starts)
        assertTrue(nav.ui.value.navigating)
        assertNull(nav.ui.value.error)
        assertFalse(nav.ui.value.canRefreshPreview)
        assertFalse(nav.refreshPreview())
    }

    @Test fun manualRideStillRequiresTrackingToStartAfterPermissions() {
        var requests = 0
        var started = 0
        val requestStart = { ++requests == 2 }
        afterRidePermissions(startTracking = true, requestStart = requestStart) { started++ }
        assertEquals(0, started)
        afterRidePermissions(startTracking = true, requestStart = requestStart) { started++ }
        assertEquals(2, requests)
        assertEquals(1, started)
    }

    @Test fun failedRefreshPreservesThePreviewAndRetryUsesCurrentFixStopsAndOptions() {
        val stops = listOf(Place("Via", "", GeoPoint(41.01, 29.0)), Place("Via 2", "", GeoPoint(41.015, 29.0)))
        val options = RouteOptions(avoidTolls = true)
        nav.restoreTrip(dest, null, stops, options)
        val initial = nav.ui.value.route
        val moved = GeoPoint(41.001, 29.01)
        location.value = fixAt(moved)
        nav.startNavigation()
        assertTrue(nav.ui.value.canRefreshPreview)
        routing.routeHandler = { _, _ -> Result.failure(IOException("offline")) }
        assertTrue(nav.refreshPreview())
        assertEquals(initial, nav.ui.value.route)
        assertEquals(dest, nav.ui.value.destination)
        assertEquals(stops, nav.ui.value.stops)
        assertTrue(nav.ui.value.canRefreshPreview)
        assertEquals("t${R.string.route_failed}", nav.ui.value.error)
        assertFalse(nav.ui.value.loading)
        routing.routeHandler = null
        assertTrue(nav.refreshPreview())
        assertEquals(listOf(moved) + stops.map { it.point } + dest.point, routing.vias.last())
        assertEquals(options, routing.optionsSeen.last())
        assertEquals(moved, nav.ui.value.route!!.shape.first())
        assertNull(nav.ui.value.error)
        assertFalse(nav.ui.value.canRefreshPreview)
        assertFalse(nav.ui.value.navigating)
    }

    @Test fun aLateRefreshCannotReplaceANewPreview() {
        nav.selectPlace(dest)
        drive(10)
        nav.startNavigation()
        val pending = CompletableDeferred<Result<Route>>()
        routing.routeHandler = { _, _ -> withContext(NonCancellable) { pending.await() } }
        assertTrue(nav.refreshPreview())
        assertFalse(nav.refreshPreview())
        val other = Place("New", "", GeoPoint(41.03, 29.0))
        routing.routeHandler = null
        nav.selectPlace(other)
        val newPreview = nav.ui.value
        pending.complete(Result.success(straightRoute()))
        assertEquals(newPreview, nav.ui.value)
        assertEquals(other, nav.ui.value.destination)
        assertFalse(nav.ui.value.canRefreshPreview)
    }

    @Test fun cachedPreviewKeepsItsOwnStartRulesEvenWhenTheSavedRouteIsOld() {
        val route = straightRoute()
        val guarded = NavigationController(
            text, scope, location, speaker, routing, fuel,
            beforeStart = { true }, nowMs = { clock },
        )
        assertTrue(guarded.restoreCachedPreview(CachedRoutePreview(dest, emptyList(), RouteOptions(), route)))
        clock += NavigationController.ROUTE_STALE_MS + 1
        location.value = fixAt(start)
        guarded.startNavigation()
        assertTrue(guarded.ui.value.navigating)
        guarded.shutdown()
    }

    @Test fun stoppingCancelsPendingChoiceRequestsAndLateRepliesCannotPublish() = runBlocking {
        var cancelled = false
        val pending = CompletableDeferred<Result<List<Route>>>()
        routing.alternativesHandler = { _, _ ->
            try {
                pending.await()
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
        }
        nav.selectPlace(dest)
        nav.stopNavigation()
        pending.complete(Result.success(listOf(straightRoute(GeoPoint(41.4, 29.0)))))
        yield()
        assertTrue("the pending alternatives request must be cancelled", cancelled)
        assertTrue(nav.ui.value.choices.isEmpty())
        assertNull(nav.ui.value.route)
    }

    @Test fun stoppingCancelsAPendingAddressLookup() = runBlocking {
        var cancelled = false
        val pending = CompletableDeferred<Result<Place?>>()
        routing.reverseHandler = {
            try {
                pending.await()
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
        }
        nav.selectPoint(dest.point)
        nav.stopNavigation()
        pending.complete(Result.success(Place("Late address", "", dest.point)))
        yield()
        assertTrue("the pending reverse lookup must be cancelled", cancelled)
        assertNull(nav.ui.value.destination)
        assertEquals("", nav.ui.value.query)
    }

    @Test fun selectingANewPlaceCancelsTheOldAlternativeRequest() = runBlocking {
        var cancelled = false
        val pending = CompletableDeferred<Result<List<Route>>>()
        routing.alternativesHandler = { _, _ ->
            try {
                pending.await()
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
        }
        nav.selectPlace(dest)
        routing.alternativesHandler = null
        nav.selectPlace(Place("Second", "", GeoPoint(41.03, 29.0)))
        assertTrue("choosing a new place must cancel the old alternatives", cancelled)
        pending.complete(Result.success(listOf(straightRoute(GeoPoint(41.4, 29.0)))))
        yield()
        assertTrue(nav.ui.value.choices.isEmpty())
        assertEquals("Second", nav.ui.value.destination?.name)
    }

    @Test fun cancellingARoutePreviewDoesNotStopAManuallyStartedRide() {
        val ride = bindRide()
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
        nav.selectPlace(dest)
        nav.stopNavigation()
        assertEquals(RidePhase.ACTIVE, ride.state.value.phase)
        assertTrue(ride.state.value.running)
    }

    @Test fun finishingGuidanceStopsTheRide() {
        val ride = bindRide()
        startGuidance()
        nav.stopNavigation()
        assertEquals(RidePhase.IDLE, ride.state.value.phase)
    }

    @Test fun permissionLossDuringADetourPreservesTheErrorAndReleasesGuidance() {
        val ride = bindRide()
        startGuidance()
        nav.detourVia(Place("Stop", "", dest.point))
        assertNotNull(nav.ui.value.finalDestination)
        location.value = location.value.copy(locationPermissionGranted = false)
        assertEquals(RidePhase.IDLE, ride.state.value.phase)
        assertEquals(NavigationTermination.LOCATION_PERMISSION_REVOKED, nav.ui.value.termination)
        assertFalse(keepsRideAlive)
    }

    @Test fun automaticRouteHistoryAdjustsPreviewAndGuidanceEtaWithoutDoubleCounting() {
        val profile = RouteSpeedProfile(
            stepM = 200.0,
            cumulativeExtraS = doubleArrayOf(0.0, 0.0, 0.0, 60.0, 120.0, 180.0, 180.0, 180.0, 180.0, 180.0, 180.0),
            matchedDays = 4,
            matchedSections = 3,
        )
        nav.shutdown()
        nav = NavigationController(
            text, scope, location, speaker, routing, fuel,
            nowMs = { clock },
            routeHistoryEta = { _, _ -> profile },
        )
        nav.selectPlace(dest)
        assertEquals(180, nav.ui.value.historyDelayS)

        nav.startNavigation()
        val plannedStart = nav.ui.value.route!!.durationS.toInt()
        assertEquals(plannedStart + 180, nav.ui.value.remainingS)
        assertEquals(180, nav.ui.value.historyDelayS)

        // Drive past the congested 600–1000 m stretch; historical delay drops cleanly to 0.
        drive(12)
        assertEquals(0, nav.ui.value.historyDelayS)
    }
}
