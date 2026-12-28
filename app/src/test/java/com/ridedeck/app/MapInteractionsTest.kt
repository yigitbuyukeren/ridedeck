package com.ridedeck.app

import androidx.compose.ui.unit.dp
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.Route
import com.ridedeck.app.ui.MapLocationIssue
import com.ridedeck.app.ui.MapPointAction
import com.ridedeck.app.ui.mapLocationIssue
import com.ridedeck.app.ui.mapPanelWidth
import com.ridedeck.app.ui.mapPointAction
import com.ridedeck.app.ui.mapSideInsets
import com.ridedeck.app.ui.RoadEventSpot
import com.ridedeck.app.ui.roadEventSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapInteractionsTest {
    @Test fun aMapPointNeverInterruptsGuidanceOrBypassesTheLock() {
        val idle = NavUi()
        val preview = NavUi(route = Route(emptyList(), emptyList(), 500.0, 50.0))
        val guiding = preview.copy(navigating = true)
        assertEquals(MapPointAction.PREVIEW, mapPointAction(idle, locked = false, addingStop = false))
        assertEquals(MapPointAction.ADD_STOP, mapPointAction(preview, locked = false, addingStop = true))
        assertEquals(MapPointAction.CONFIRM, mapPointAction(guiding, locked = false, addingStop = true))
        for (state in listOf(idle, preview, guiding)) {
            assertEquals(MapPointAction.IGNORE, mapPointAction(state, locked = true, addingStop = false))
            assertEquals(MapPointAction.IGNORE, mapPointAction(state, locked = true, addingStop = true))
        }
        assertEquals(MapPointAction.IGNORE, mapPointAction(guiding.copy(rerouting = true), false, false))
        assertEquals(MapPointAction.IGNORE, mapPointAction(preview.copy(arrived = true), false, false))
    }

    @Test fun locationProblemsResolveInOrderAndStaleMeasurementsAreNeverLive() {
        val denied = LocationState(locationPermissionGranted = false, gpsProviderEnabled = false)
        val gpsOff = denied.copy(locationPermissionGranted = true)
        val waiting = gpsOff.copy(gpsProviderEnabled = true)
        val fresh = waiting.copy(fixAtMs = 10_000L, elapsedRealtimeMs = 1_000L)
        assertEquals(MapLocationIssue.PERMISSION, denied.mapLocationIssue(10_000L, 1_000L))
        assertEquals(MapLocationIssue.GPS_OFF, gpsOff.mapLocationIssue(10_000L, 1_000L))
        assertEquals(MapLocationIssue.WAITING, waiting.mapLocationIssue(10_000L, 1_000L))
        assertNull(fresh.mapLocationIssue(10_000L, 1_000L))
        assertEquals(MapLocationIssue.WAITING, fresh.mapLocationIssue(10_000L, 6_000L))
        assertEquals(MapLocationIssue.PERMISSION, fresh.copy(locationPermissionGranted = false).mapLocationIssue(10_000L, 1_000L))
    }

    @Test fun mapSideInsetsAreZeroWhenNarrowAndPanelPlusButtonsWhenWide() {
        assertEquals(0.dp to 0.dp, mapSideInsets(360.dp))
        assertEquals(0.dp to 0.dp, mapSideInsets(569.dp))
        assertEquals(mapPanelWidth(570.dp) to 92.dp, mapSideInsets(570.dp))
        assertEquals(380.dp to 92.dp, mapSideInsets(800.dp))
    }

    @Test fun theRoadAheadChipLeavesTheSpeedRowOnSmallMaps() {
        assertEquals(RoadEventSpot.UNDER_CARD, roadEventSpot(500.dp))
        assertEquals(RoadEventSpot.UNDER_CARD, roadEventSpot(600.dp))
        assertEquals(RoadEventSpot.TOP_OF_MAP, roadEventSpot(645.dp))
        assertEquals(RoadEventSpot.BESIDE_SPEED, roadEventSpot(753.dp))
    }
}
