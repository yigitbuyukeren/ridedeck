package com.ridedeck.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.ridedeck.app.BuildConfig
import com.ridedeck.app.RideDeckApplication
import com.ridedeck.app.data.NavUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SimulationTileTest {
    @get:Rule val compose = createComposeRule()

    @Test fun previewReplaysInIsolationOnlyInTheSimulationBuild() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RideDeckApplication
        val (route, destination) = sampleDrive(app)
        val preview = NavUi(route = route, destination = destination.copy(name = "Test 42"))
        val realRoute = app.rideNavigation.nav.ui.value.route
        compose.setContent { DeckTheme { SimulationTile(preview, isDay = false, lowPower = false) } }
        val button = compose.onNodeWithTag("simulation-start")
        if (!BuildConfig.SIMULATION) {
            button.assertDoesNotExist()
            return
        }
        // The moving map requests frames continuously. Advance the clock explicitly while it is open.
        compose.mainClock.autoAdvance = false
        button.performClick()
        val banner = compose.onNodeWithTag("map-maneuver-banner", useUnmergedTree = true)
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.mainClock.advanceTimeBy(64)
            banner.isDisplayed()
        }
        compose.onNodeWithText("Test 42").assertIsDisplayed()
        banner.assertIsDisplayed()
        compose.onNodeWithTag("simulation-stop").performClick()
        compose.mainClock.advanceTimeBy(250)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("simulation-screen").assertDoesNotExist()
        assertEquals(realRoute, app.rideNavigation.nav.ui.value.route)
        assertFalse(app.rideNavigation.nav.ui.value.navigating)
        assertFalse(app.rideTracking.session.state.value.running)
    }
}
