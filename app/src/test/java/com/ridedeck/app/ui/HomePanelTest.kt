package com.ridedeck.app.ui

import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.MediaState
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.PlaceKind
import com.ridedeck.app.data.SavedPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomePanelTest {
    @Test fun addressRequiresAPreciseMatchAndUsesTheNearestSavedAddress() {
        val fix = LocationState(lat = 41.0, lon = 29.0, accuracyM = 6)
        val places = listOf(
            SavedPlace(PlaceKind.WORK, Place("Work", "", GeoPoint(41.0002, 29.0))),
            SavedPlace(PlaceKind.HOME, Place("Home", "Test Street, City", GeoPoint(41.0, 29.0))),
        )
        assertNull(panelAddress(null, places))
        assertNull(panelAddress(fix.copy(accuracyM = null), places))
        assertNull(panelAddress(fix.copy(accuracyM = 250), places))
        assertNull(panelAddress(fix.copy(lat = 41.1), places))
        assertEquals("Test Street", panelAddress(fix, places))
    }

    @Test fun passiveProgressRequiresKnownPositionAndDurationAndStopsWhilePaused() {
        val track = MediaState(positionMs = 2_000L, positionAt = 1_000L, durationMs = 10_000L)
        assertNull(dashboardProgressFraction(track.copy(durationMs = 0L), 3_000L))
        assertNull(dashboardProgressFraction(track.copy(positionMs = -1L), 3_000L))
        assertNull(dashboardProgressFraction(track.copy(playing = true, positionAt = 0L), 3_000L))
        assertEquals(0.2f, dashboardProgressFraction(track, 3_000L))
        assertEquals(0.6f, dashboardProgressFraction(track.copy(playing = true, speed = 2f), 3_000L))
        assertEquals(1f, dashboardProgressFraction(track.copy(playing = true), 60_000L))
    }
}
