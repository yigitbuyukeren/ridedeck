package com.ridedeck.app

import com.ridedeck.app.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapFallbackTest {
    private val point = GeoPoint(41.0, 29.0)
    private val fix = MapSample(point, 25.2f, 1_000_000L, false)

    private class Source(scope: TestScope) : MapLocationSource {
        var permission: MapAccess? = MapAccess.FINE
        var known = emptyList<MapSample>()
        var gps: LocationState? = LocationState()
        var subscriptions = 0
        var listener: ((MapSample?) -> Unit)? = null
        val tracker = MapFallbackTracker(scope.backgroundScope, this, { 1_000_000L + scope.testScheduler.currentTime }) { gps }
        val displayed get() = tracker.state.value
        override fun access() = permission
        override fun lastKnown(access: MapAccess) = known
        override fun subscribe(update: (MapSample?) -> Unit): () -> Unit {
            assertNull(listener)
            subscriptions++
            listener = update
            return { listener = null }
        }
    }

    @Test fun rejectsUnknownFutureStaleInvalidAndUnboundedMeasurements() {
        val now = fix.measuredMs
        assertTrue(fix.copy(accuracyM = 3_000f).validAt(now))
        assertTrue(fix.validAt(now + 119_999))
        assertFalse(fix.validAt(now + 120_000))
        assertFalse(fix.validAt(now - 1))
        assertFalse(fix.copy(measuredMs = 0).validAt(1))
        for (radius in listOf(Float.NaN, 0f, -1f, 3_000.1f, Float.POSITIVE_INFINITY)) {
            assertFalse(fix.copy(accuracyM = radius).validAt(now))
        }
        for (position in listOf(GeoPoint(Double.NaN, 0.0), GeoPoint(91.0, 0.0), GeoPoint(0.0, -181.0))) {
            assertFalse(fix.copy(point = position).validAt(now))
        }
    }

    @Test fun startupPrefersNewestThenMostAccurateAndLiveExpiresWithoutAnotherCallback() = runTest {
        val source = Source(this)
        source.known = listOf(
            fix.copy(cached = true, measuredMs = 999_999, accuracyM = 1f),
            fix.copy(cached = true, accuracyM = 100f),
            fix.copy(cached = true),
        )
        source.tracker.setVisible(true)
        assertEquals(MapFallback(point, 26, true), source.displayed)
        source.listener!!(fix)
        source.listener!!(fix.copy(measuredMs = 999_998, accuracyM = 2f))
        source.tracker.setVisible(true)
        assertEquals(1, source.subscriptions)
        assertEquals(MapFallback(point, 26, false), source.displayed)
        advanceTimeBy(15_000)
        runCurrent()
        assertEquals(MapFallback(point, 26, true), source.displayed)
        advanceTimeBy(105_000)
        runCurrent()
        assertNull(source.displayed)
        assertNotNull(source.listener)
    }

    @Test fun gpsImmediatelyStopsUpdatesAndSilenceRestoresOnlyTheLastPosition() = runTest {
        val source = Source(this)
        source.tracker.setVisible(true)
        val previous = source.listener!!
        previous(fix)
        source.gps = LocationState(
            lat = 42.0, lon = 30.0, speedKmh = 70, accuracyM = 5, fixAtMs = 1,
            elapsedRealtimeMs = 999_000, gpsProviderEnabled = true, locationPermissionGranted = true,
        )
        source.tracker.gpsChanged()
        assertNull(source.listener)
        assertNull(source.displayed)
        advanceTimeBy(3_999)
        assertNull(source.listener)
        advanceTimeBy(1)
        runCurrent()
        previous(fix)
        assertEquals(MapFallback(GeoPoint(42.0, 30.0), 5, true), source.displayed)
        source.listener!!(fix.copy(measuredMs = 1_004_000))
        assertEquals(MapFallback(point, 26, false), source.displayed)
        assertEquals(70, source.gps!!.speedKmh)
        source.gps = null // Debug replay
        source.tracker.gpsChanged()
        assertNull(source.listener)
        assertNull(source.displayed)
    }

    @Test fun downgradeRejectsTheTriggeringFixAndQueuedFineCallbacks() = runTest {
        val source = Source(this)
        source.gps = LocationState(
            lat = 42.0, lon = 30.0, accuracyM = 5, fixAtMs = 1, elapsedRealtimeMs = 990_000,
            gpsProviderEnabled = true, locationPermissionGranted = true,
        )
        source.tracker.setVisible(true)
        assertNotNull(source.displayed)
        val fine = source.listener!!
        source.permission = MapAccess.COARSE
        fine(fix)
        assertNull(source.displayed)
        val coarse = source.listener!!
        coarse(fix.copy(accuracyM = 2_000f))
        fine(fix)
        assertEquals(MapFallback(point, 2_000, false), source.displayed)
        source.permission = null
        source.tracker.setVisible(true)
        coarse(fix)
        assertNull(source.listener)
        assertNull(source.displayed)
    }

    @Test fun systemCoarseCacheSurvivesThrottlingButExpiresAndNeverCountsAsLive() = runTest {
        val source = Source(this)
        source.permission = MapAccess.COARSE
        source.known = listOf(fix.copy(measuredMs = 820_000L, accuracyM = 2_000f, cached = true))
        source.tracker.setVisible(true)
        assertEquals(MapFallback(point, 2_000, true), source.displayed)
        advanceTimeBy(420_000L)
        runCurrent()
        assertNull(source.displayed)
    }

    @Test fun hiddenScreenCancelsUpdatesAndPendingGpsLossUntilResumed() = runTest {
        val source = Source(this)
        source.gps = LocationState(fixAtMs = 1, elapsedRealtimeMs = 1_000_000)
        source.tracker.setVisible(true)
        source.tracker.setVisible(false)
        advanceTimeBy(6_000)
        assertEquals(0, source.subscriptions)
        source.known = listOf(fix.copy(cached = true))
        source.tracker.setVisible(true)
        assertNotNull(source.displayed)
        val callback = source.listener!!
        source.known = emptyList()
        callback(null) // Providers disabled
        assertNull(source.displayed)
        callback(fix)
        source.tracker.setVisible(false)
        callback(fix)
        assertNull(source.listener)
        assertNull(source.displayed)
    }
}
