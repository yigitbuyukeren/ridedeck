package com.ridedeck.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteOptions
import com.ridedeck.app.data.RouteHistory
import com.ridedeck.app.data.IstanbulIndex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationPanelDesignTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun render(width: Dp, height: Dp, content: @Composable () -> Unit) {
        compose.setContent {
            DeckTheme {
                val density = Density(LocalDensity.current.density, fontScale = 1f)
                CompositionLocalProvider(LocalDensity provides density) {
                    Box(Modifier.size(width, height)) { content() }
                }
            }
        }
    }

    @Test fun nearbyFollowingTurnExposesFullInstructionAndClearsWhenNoLongerClose() {
        val current = Maneuver(10, "Turn right.", "", "", 120.0, 0)
        val following = Maneuver(
            15, "Turn left onto Oak Street.", "", "", 800.0, 1, streetNames = listOf("Oak Street"),
        )
        val route = Route(emptyList(), listOf(current, following), 1_000.0, 180.0)
        val preview = mutableStateOf(route)
        render(356.dp, 260.dp) {
            ManeuverBanner(NavUi(route = preview.value, navigating = true, maneuverIndex = 0, distToNextM = 80))
        }
        val spoken = compose.onNodeWithContentDescription(following.instruction.trimEnd('.'), substring = true)
        spoken.assertIsDisplayed()
        compose.runOnIdle {
            preview.value = route.copy(maneuvers = listOf(current.copy(lengthM = 800.0), following))
        }
        spoken.assertDoesNotExist()
        compose.onNodeWithTag("map-maneuver-banner").assertIsDisplayed()
    }

    @Test fun compactTripFinishKeepsA64DpTouchTargetAndStopsOnce() {
        var stops = 0
        render(260.dp, 260.dp) {
            MapPanelColumn(
                ui = NavUi(navigating = true, remainingS = 5_400, remainingM = 123_000),
                onStop = { stops++ }, modifier = Modifier.fillMaxSize(), status = {}, panel = {},
            )
        }
        compose.onNodeWithTag("map-trip-finish").assertIsDisplayed().assertHasClickAction()
            .assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp)
            .performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, stops) }
    }

    @Test fun historyIsReadOnlyOnDemandAndShowsTheMatchingSection() {
        var reads = 0
        render(340.dp, 210.dp) {
            HistoryComparison {
                reads++
                RouteHistory(500, 4, 120)
            }
        }
        compose.runOnIdle { assertEquals(0, reads) }
        compose.onNodeWithTag("map-history-compare").assertHeightIsAtLeast(64.dp).performClick()
        compose.onNode(hasTestTag("map-history-result") and hasText(formatDistance(500), substring = true))
            .assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, reads) }
    }

    @Test fun cityIndexRequiresATapAndShowsTheActualValue() {
        var calls = 0
        render(340.dp, 260.dp) {
            androidx.compose.foundation.layout.Column {
                IstanbulTrafficPanel {
                    calls++
                    IstanbulIndex(54, System.currentTimeMillis() - 2000)
                }
            }
        }
        compose.runOnIdle { assertEquals(0, calls) }
        compose.onNodeWithTag("map-istanbul-request").assertHeightIsAtLeast(64.dp).performClick()
        compose.onNode(hasTestTag("map-istanbul-result") and hasText("54/99", substring = true))
            .assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, calls) }
    }

    @Test fun reroutingTakesPrecedenceOverTheLocalSlowdown() {
        val rerouting = mutableStateOf(false)
        render(320.dp, 180.dp) {
            MapStatusChips(rerouting.value, false, null, true, slowdownS = 120, historyDelayS = 180)
        }
        val delay = compose.onNode(hasText(formatDuration(compose.activity, 120), substring = true))
        delay.assertIsDisplayed()
        compose.runOnIdle { rerouting.value = true }
        delay.assertDoesNotExist()
        compose.onNodeWithTag("map-status-chip").assertIsDisplayed()
    }

    @Test fun previewAddsPersonalHistoryDelayToDurationAndShowsNotice() {
        val route = Route(emptyList(), emptyList(), 9_000.0, 600.0)
        render(356.dp, 440.dp) {
            RouteCard(
                ui = NavUi(
                    route = route,
                    destination = Place("Park", "", GeoPoint(41.0, 29.0)),
                    historyDelayS = 240,
                ),
                options = RouteOptions(), onOptions = {}, canOpenExternal = false, saved = false,
                onSave = {}, onStart = {}, onCancel = {}, onChoose = {},
                onAddStop = {}, onRemoveStop = {},
            )
        }
        compose.onNode(hasText(formatDuration(compose.activity, 840))).assertIsDisplayed()
        compose.onNodeWithTag("map-history-eta-badge").assertIsDisplayed()
    }

    @Test fun previewChoicesPairDurationWithDistanceAndSwitchBothWays() {
        val routes = listOf(
            Route(emptyList(), emptyList(), 9_000.0, 600.0),
            Route(emptyList(), emptyList(), 7_000.0, 780.0),
        )
        val selected = mutableStateOf(0)
        render(356.dp, 440.dp) {
            RouteCard(
                ui = NavUi(
                    route = routes[selected.value], choices = routes,
                    destination = Place("Park", "", GeoPoint(41.0, 29.0)),
                ),
                options = RouteOptions(), onOptions = {}, canOpenExternal = false, saved = false,
                onSave = {}, onStart = {}, onCancel = {}, onChoose = { selected.value = it },
                onAddStop = {}, onRemoveStop = {},
            )
        }
        for (index in listOf(1, 0)) {
            val route = routes[index]
            val tag = "map-choice-$index"
            val choice = compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            val inChoice = hasAnyAncestor(hasTestTag(tag))
            val duration = formatDuration(compose.activity, route.durationS.toInt())
            val distance = formatDistance(route.distanceM.toInt())
            for (label in listOf(duration, distance)) {
                compose.onNode(inChoice and hasText(label, substring = true), useUnmergedTree = true)
                    .assertIsDisplayed()
            }
            choice.performClick()
            compose.runOnIdle { assertEquals(index, selected.value) }
            val outsideChoices = !hasAnyAncestor(hasTestTag("map-choice-0") or hasTestTag("map-choice-1"))
            compose.onNode(outsideChoices and hasText(duration), useUnmergedTree = true)
                .performScrollTo().assertIsDisplayed()
        }
    }
}
