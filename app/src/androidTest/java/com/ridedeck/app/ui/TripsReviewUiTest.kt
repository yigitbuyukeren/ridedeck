package com.ridedeck.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.ridedeck.app.R
import com.ridedeck.app.data.RidePhase
import com.ridedeck.app.data.RideSessionState
import com.ridedeck.app.data.Trip
import com.ridedeck.app.data.TripPoint
import com.ridedeck.app.data.TripTrace
import com.ridedeck.app.data.TripOutcome
import com.ridedeck.app.data.TripStats
import com.ridedeck.app.util.Units
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TripsReviewUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val trip = Trip(7, 1_000L, 181_000L, TripStats(600.0, 120_000L, 25))
    private val history = mutableStateOf(TripHistoryState(emptyList(), true, false, false, null))
    private val locked = mutableStateOf(false)
    private val sosActive = mutableStateOf(false)
    private var stops = 0
    private var sosRequests = 0

    private fun render(day: Boolean, phase: RidePhase = RidePhase.IDLE, wide: Boolean = false) {
        compose.setContent {
            DeckTheme(isDay = day) {
                val config = Configuration(LocalConfiguration.current)
                if (wide) config.screenWidthDp = 820
                CompositionLocalProvider(
                    LocalSosActive provides sosActive.value,
                    LocalConfiguration provides config,
                    LocalDensity provides if (wide) Density(1.2f) else LocalDensity.current,
                ) {
                    Box(if (wide) Modifier.size(820.dp, 390.dp) else Modifier) {
                        TripsContent(
                            history = history.value,
                            ride = RideSessionState(phase),
                            inputLocked = locked.value,
                            startRide = {},
                            stopRide = { stops++ },
                            onClose = {},
                            onSos = { sosRequests++ },
                            onDelete = { error("Unexpected delete") },
                            onDeleteAll = { error("Unexpected bulk delete") },
                            onLoadPoints = { error("Unexpected location read") },
                        )
                    }
                }
            }
        }
    }

    private fun text(id: Int, vararg args: Any) =
        compose.onNodeWithText(context.getString(id, *args), useUnmergedTree = true)

    @Test fun overviewSwitchesToTraceAndHidesHistoryInMotion() {
        val now = System.currentTimeMillis()
        val current = trip.copy(startedAt = now - 180_000L, endedAt = now)
        val previews = mutableSetOf<Long>()
        val trace = TripTrace.from(listOf(
            TripPoint(now - 90_000, 41.0, 29.0, 30),
            TripPoint(now - 85_000, 41.0001, 29.0003, 30),
            TripPoint(now - 5_000, 41.0005, 29.0008, 30),
            TripPoint(now, 41.0006, 29.001, 30),
        ))
        history.value = history.value.copy(trips = listOf(current), preview = { id -> previews += id; trace })
        render(day = false, wide = true)
        compose.onNodeWithTag("trip-days-30").performClick()
        text(R.string.travel_chart_grouped).assertExists()
        compose.onNodeWithTag("trip-switch").performClick()
        compose.onNodeWithTag("trip-preview").assertIsDisplayed()
        compose.runOnIdle { assertEquals(setOf(trip.id), previews) }
        text(R.string.trip_map_gaps, 1).assertIsDisplayed()
        compose.onNodeWithTag("trip-details").assertIsDisplayed().performClick()
        compose.onNodeWithTag("trip-detail-date", useUnmergedTree = true).assertExists()
        compose.runOnIdle {
            locked.value = true
            history.value = history.value.copy(recording = true,
                liveTrip = com.ridedeck.app.data.LiveTripStats(980.0, 120_000, 29))
        }
        compose.onNodeWithTag("trip-live-summary", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(formatDistance(980), useUnmergedTree = true).assertIsDisplayed()
        text(R.string.travel_average).assertIsDisplayed()
        compose.onNodeWithTag("trip-preview").assertDoesNotExist()
        compose.onNodeWithTag("trip-entry-7").assertDoesNotExist()
        text(R.string.trip_delete).assertDoesNotExist()
    }

    @Test fun emptyHistorySeparatesGpsFromSavingAndOmitsBothPeriodTotals() {
        history.value = history.value.copy(recordingAllowed = false)
        render(day = true, phase = RidePhase.ACTIVE)
        val unit = context.getString(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit)
        val speed = "${Units.speed(8)} $unit"
        text(R.string.trips_gps_active).assertIsDisplayed()
        text(R.string.trips_gps_stop).assertIsDisplayed()
        text(R.string.trips_history_off).assertIsDisplayed()
        text(R.string.trips_history_enable, context.getString(R.string.record_trips_title)).performScrollTo().assertIsDisplayed()
        quantity(R.plurals.trips_history_start, 3, 3, speed).assertDoesNotExist()
        text(R.string.trips_empty, speed).assertDoesNotExist()
        text(R.string.trip_summary_week_label).assertDoesNotExist()
        text(R.string.trip_summary_month_label).assertDoesNotExist()

        compose.runOnIdle { history.value = history.value.copy(recordingAllowed = true) }
        text(R.string.travel_rules).performScrollTo().performClick()
        quantity(R.plurals.trips_history_start, 3, 3, speed).performScrollTo().assertIsDisplayed()
        quantity(R.plurals.trips_history_minimum, 60, formatDistance(300), 60).performScrollTo().assertIsDisplayed()
        text(R.string.trip_summary_none).assertDoesNotExist()
    }

    @Test fun lastResultYieldsToRecordingAndStorageErrors() {
        history.value = history.value.copy(trips = listOf(trip), outcome = TripOutcome.Saved(trip))
        render(day = false)
        text(R.string.trips_last_saved).assertIsDisplayed()
        text(R.string.trips_saved_stats, formatDuration(context, 180), formatDuration(context, 120), formatDistance(600))
            .assertExists()
        compose.runOnIdle { history.value = history.value.copy(recording = true) }
        text(R.string.trip_recording).assertIsDisplayed()
        text(R.string.trips_last_saved).assertDoesNotExist()
        compose.runOnIdle { history.value = history.value.copy(recording = false, storageError = true) }
        text(R.string.trip_storage_error).assertIsDisplayed()
        text(R.string.trips_last_saved).assertDoesNotExist()
    }

    @Test fun shortTripNamesTheUnmetConditions() {
        history.value = history.value.copy(outcome = TripOutcome.Discarded.DISTANCE)
        render(day = true)
        text(R.string.trips_not_saved).assertIsDisplayed()
        text(R.string.trips_short_distance, formatDistance(300)).assertIsDisplayed()
        compose.runOnIdle { history.value = history.value.copy(outcome = TripOutcome.Discarded.MOVING_TIME) }
        quantity(R.plurals.trips_short_moving, 60, 60).assertIsDisplayed()
        compose.runOnIdle { history.value = history.value.copy(outcome = TripOutcome.Discarded.BOTH) }
        quantity(R.plurals.trips_short_both, 60, formatDistance(300), 60).assertIsDisplayed()
    }

    private fun quantity(id: Int, count: Int, vararg args: Any) =
        compose.onNodeWithText(context.resources.getQuantityString(id, count, *args), useUnmergedTree = true)

    @Test fun idleRideCannotLaunchPermissionSetupWhileMoving() {
        render(day = true)
        text(R.string.ride_start).assertIsDisplayed()
        compose.runOnIdle { locked.value = true }
        text(R.string.ride_start).assertDoesNotExist()
        compose.runOnIdle { history.value = history.value.copy(recordingAllowed = false) }
        text(R.string.trips_gps_start).assertDoesNotExist()
        compose.runOnIdle { locked.value = false }
        text(R.string.trips_gps_start).assertIsDisplayed()
    }

    @Test fun movingDismissesHistoryDialogsButKeepsStopAndSosAvailable() {
        history.value = history.value.copy(trips = listOf(trip), outcome = TripOutcome.Saved(trip))
        render(day = false, phase = RidePhase.ACTIVE)
        compose.onNodeWithContentDescription(context.getString(R.string.data_trips_delete_all)).performClick()
        text(R.string.data_trips_delete_all_confirm_title).assertIsDisplayed()
        compose.runOnIdle { locked.value = true }
        text(R.string.data_trips_delete_all_confirm_title).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.data_trips_delete_all)).assertDoesNotExist()
        text(R.string.trip_delete).assertDoesNotExist()
        text(R.string.trip_map_open).assertDoesNotExist()
        text(R.string.trips_last_saved).assertDoesNotExist()
        compose.onNodeWithTag("trip-detail-date", useUnmergedTree = true).assertDoesNotExist()
        text(R.string.trips_history_locked).assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.sos_button_a11y), useUnmergedTree = true)
            .assertHeightIsAtLeast(64.dp).assertWidthIsAtLeast(64.dp).performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(1, sosRequests) }
        compose.onNodeWithText(context.getString(R.string.ride_stop)).assertHeightIsAtLeast(64.dp).performClick()
        compose.onNodeWithTag("ride-stop-confirm").assertIsDisplayed()
        compose.runOnIdle { sosActive.value = true }
        compose.onNodeWithTag("ride-stop-confirm").assertDoesNotExist()
        compose.runOnIdle { sosActive.value = false }
        compose.onNodeWithTag("ride-stop-confirm").performClick()
        compose.runOnIdle {
            assertEquals(1, stops)
            locked.value = false
        }
        text(R.string.data_trips_delete_all_confirm_title).assertDoesNotExist()
        compose.onNodeWithTag("trip-entry-${trip.id}").performScrollTo().performClick()
        text(R.string.trip_delete).assertExists()
    }
}
