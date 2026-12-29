package com.ridedeck.app.ui

import android.content.pm.ActivityInfo
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.ridedeck.app.GpsUi
import com.ridedeck.app.R
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.MapFallback
import com.ridedeck.app.data.NavigationController
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteOptions
import com.ridedeck.app.data.Routing
import com.ridedeck.app.data.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** No real trip, service, position permission or routing server is needed for a cold start. */
class HybridLocationUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val origin = GeoPoint(39.9208, 32.8541)
    private val fallback = MapFallback(origin, 85, cached = false)

    @Before fun landscape() {
        compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        compose.waitForIdle()
    }

    @Test fun locationWithoutSpeedIsNotAStopOrAGpsFailure() {
        // The dashboard and map request a new frame indefinitely. Drive those loops with the test clock.
        compose.mainClock.autoAdvance = false
        var point by mutableStateOf<MapFallback?>(fallback.copy(cached = true))
        var live by mutableStateOf(false)
        compose.setContent {
            DeckTheme {
                SpeedCard(GpsUi(hasFix = live), limit = null, modifier = Modifier.size(380.dp, 310.dp),
                    locationGranted = live, mapFallback = point, speedProvider = { null })
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText(context.getString(R.string.location_recent)).assertIsDisplayed()
        compose.onNodeWithText("--").assertIsDisplayed()
        compose.runOnUiThread { point = fallback }
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithText(context.getString(R.string.location_ready)).assertIsDisplayed()
        compose.runOnUiThread { live = true; point = null }
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithText(context.getString(R.string.location_ready)).assertIsDisplayed()
        compose.onNodeWithText("--").assertIsDisplayed()
    }

    @Test fun startFromNetworkPositionThenHandOffToGpsWithoutASecondTap() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val fixes = MutableStateFlow(LocationState(locationPermissionGranted = false, hasSpeed = false))
        var point by mutableStateOf<MapFallback?>(fallback)
        var starts = 0
        val dest = Place("Atatürk Bulvarı", "", origin.copy(lat = origin.lat + 0.0045))
        val route = Route((0..5).map { origin.copy(lat = origin.lat + it * 0.0009) }, listOf(
            Maneuver(1, "Depart", "", "Head north", 500.0, 0),
            Maneuver(4, "Arrive", "", "Arrive", 0.0, 5),
        ), 500.0, 60.0)
        val nav = NavigationController(context::getString, scope, fixes, object : Speaker {
            override fun speak(text: String) {}
            override fun stop() {}
            override fun shutdown() {}
        }, repo = object : Routing {
            override suspend fun search(query: String, near: GeoPoint?) = Result.success(emptyList<Place>())
            override suspend fun route(from: GeoPoint, to: GeoPoint, options: RouteOptions) = Result.success(route)
        }, beforeStart = { starts++; true }, mapFallback = { point })
        try {
            compose.setContent {
                val current by fixes.collectAsStateWithLifecycle()
                DeckTheme {
                    MapScreen(nav, fixes, current.speedKmh, inputLocked = false, modifier = Modifier.fillMaxSize(),
                        speedShown = current.speedKmh.takeIf { current.hasSpeed }, speedLimit = null,
                        isDay = false, lowPower = false, places = emptyList(), onSavePlace = { _, _ -> },
                        onRemovePlace = {}, onClose = {}, onStartNavigation = nav::startNavigation,
                        onContinueNavigation = {}, mapFallback = point)
                }
            }
            compose.runOnIdle { nav.selectPlace(dest, addToRecents = false) }
            compose.waitUntil(5_000) { nav.ui.value.route != null }
            compose.onNodeWithText(context.getString(R.string.start)).performClick()
            compose.onNodeWithText(dest.name).assertIsDisplayed()
            compose.runOnIdle {
                assertTrue(nav.ui.value.navigating && nav.ui.value.approximateGuidance)
                assertEquals(0, starts)
            }
            // Optional viewing time when inspecting the real MapLibre layers on the emulator.
            val hold = InstrumentationRegistry.getArguments().getString("observeMapMs")?.toLongOrNull()?.coerceIn(0, 10_000) ?: 0
            if (hold > 0) SystemClock.sleep(hold)
            compose.mainClock.autoAdvance = false
            compose.runOnUiThread {
                point = null
                fixes.value = LocationState(lat = origin.lat, lon = origin.lon, speedKmh = 36, speedMps = 10f,
                    fixAtMs = System.currentTimeMillis(), elapsedRealtimeMs = SystemClock.elapsedRealtime(),
                    locationPermissionGranted = true, gpsProviderEnabled = true, bearing = 0f)
            }
            compose.waitUntil(5_000) { !nav.ui.value.approximateGuidance }
            compose.mainClock.advanceTimeBy(900)
            compose.runOnUiThread {
                assertTrue(nav.ui.value.navigating)
                assertFalse(nav.ui.value.arrived)
                assertEquals(1, starts)
            }
            if (hold > 0) SystemClock.sleep(hold.coerceAtMost(3_500))
        } finally {
            compose.runOnUiThread { nav.shutdown(); scope.cancel() }
        }
    }
}
