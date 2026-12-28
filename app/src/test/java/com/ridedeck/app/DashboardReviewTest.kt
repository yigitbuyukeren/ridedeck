package com.ridedeck.app

import com.ridedeck.app.data.DashCard
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.ParkingSpot
import com.ridedeck.app.ui.dashboardCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardReviewTest {
    private val defaultSlots = listOf(DashCard.NAV, DashCard.MEDIA)

    @Test fun noSetupOrExternalAppsWhileMoving() {
        val legacy = listOf(DashCard.APPS, DashCard.MEDIA)
        assertEquals(emptyList<DashCard>(), dashboardCards(legacy, true, false, false, false))
        assertEquals(listOf(DashCard.NAV), dashboardCards(defaultSlots, true, false, false, false))
        assertEquals(defaultSlots, dashboardCards(defaultSlots, false, false, false, false))
    }

    @Test fun guidancePrioritisesDirectionsAndKeepsConnectedPlayer() {
        assertEquals(listOf(DashCard.NAV), dashboardCards(defaultSlots, false, true, true, false))
        assertEquals(listOf(DashCard.NAV), dashboardCards(emptyList(), true, true, false, false))
        assertEquals(defaultSlots, dashboardCards(defaultSlots, true, true, true, true))
        assertEquals(listOf(DashCard.NAV), dashboardCards(defaultSlots, true, true, false, true))
    }

    private val location = LocationState(lat = 39.9, lon = 32.8, fixAtMs = 1000, elapsedRealtimeMs = 500,
        locationPermissionGranted = true, gpsProviderEnabled = true)

    @Test fun parkingRequiresFreshValidLocationAndNoMotionLock() {
        assertNull(ParkingSpot.capture(location, 2000, 1500, true))
        assertNull(ParkingSpot.capture(location, 2000, 5500, false))
        assertNull(ParkingSpot.capture(location.copy(locationPermissionGranted = null), 2000, 1500, false))
        assertNull(ParkingSpot.capture(location.copy(locationPermissionGranted = false), 2000, 1500, false))
        assertNull(ParkingSpot.capture(location.copy(gpsProviderEnabled = false), 2000, 1500, false))
        assertNull(ParkingSpot.capture(location.copy(lat = Double.NaN), 2000, 1500, false))
    }

    @Test fun parkingRoundTripAndCorruptInput() {
        val spot = ParkingSpot.capture(location, 2000, 1500, false)
        assertEquals(ParkingSpot(GeoPoint(39.9, 32.8), 2000), spot)
        assertEquals(spot, ParkingSpot.decode(spot?.encode()))
        listOf(null, "", "0,1,2", "1,NaN,2", "1,2,181", "bad,1,2").forEach { assertNull(ParkingSpot.decode(it)) }
    }
}
