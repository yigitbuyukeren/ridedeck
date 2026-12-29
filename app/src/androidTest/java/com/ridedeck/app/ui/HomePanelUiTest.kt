package com.ridedeck.app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.ridedeck.app.GpsUi
import com.ridedeck.app.R
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.LiveTripStats
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.MapFallback
import com.ridedeck.app.data.NavUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomePanelUiTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun lowPowerOmitsMiniMapAndDrivingReplacesSearchWithOpenMap() {
        val locked = mutableStateOf(false)
        var searches = 0
        var maps = 0
        compose.setContent {
            DeckTheme {
                NavCard(
                    nav = NavUi(), places = emptyList(), weather = null, me = LocationState(),
                    isDay = false, lowPower = true, driving = locked.value,
                    mapFallback = MapFallback(GeoPoint(41.0, 29.0), 80, cached = true),
                    modifier = Modifier.size(320.dp, 160.dp), onOpenMap = { maps++ }, onGoTo = {},
                    onSearch = { searches++ },
                )
            }
        }
        compose.onNodeWithTag("nav-map-credit", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.panel_search_place)).performClick()
        compose.runOnIdle { locked.value = true }
        compose.onNodeWithText(context.getString(R.string.panel_search_place)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.dock_map)).performClick()
        compose.runOnIdle {
            assertEquals(1, searches)
            assertEquals(1, maps)
        }
    }

    @Test fun onlyActiveRecordingReplacesHistoryAndKeepsSpeedWarning() {
        compose.mainClock.autoAdvance = false
        val recording = mutableStateOf(false)
        compose.setContent {
            DeckTheme {
                SpeedCard(
                    gps = GpsUi(speedKmh = 72, hasFix = true, accuracyM = 5), limit = 50,
                    modifier = Modifier.size(340.dp, 350.dp), recording = recording.value,
                    liveTrip = LiveTripStats(2300.0, 65_000L, 46),
                )
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText(context.getString(R.string.panel_trips)).assertIsDisplayed()
        compose.onNodeWithTag("panel-live-trip", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnUiThread { recording.value = true }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText(context.getString(R.string.panel_trips)).assertDoesNotExist()
        for (label in listOf(R.string.stat_distance, R.string.panel_duration, R.string.panel_avg_speed,
            R.string.panel_recording, R.string.speed_over_label)) {
            compose.onNodeWithText(context.getString(label), useUnmergedTree = true).assertIsDisplayed()
        }
    }
}
