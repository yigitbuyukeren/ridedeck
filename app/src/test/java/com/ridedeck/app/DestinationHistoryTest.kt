package com.ridedeck.app

import com.ridedeck.app.data.DestinationHistory
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Place
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationHistoryTest {
    private val old = Place("Ankara", "", GeoPoint(39.9, 32.8))
    private val fresh = Place("Bursa", "", GeoPoint(40.2, 29.1))

    @Test fun clearIsImmediateAndUndoMergesLaterChoicesOnce() = runTest {
        val disk = mutableListOf<List<Place>>()
        val gate = CompletableDeferred<Unit>()
        val history = DestinationHistory(backgroundScope, true, listOf(old)) { _, places ->
            gate.await()
            disk.add(places)
        }
        history.clear()
        assertTrue(history.places.value.isEmpty())
        yield()
        history.choose(fresh)
        history.undo(listOf(old))
        history.undo(listOf(old))
        assertEquals(listOf(fresh, old), history.places.value)
        gate.complete(Unit)
        yield()
        assertEquals(listOf(emptyList(), listOf(fresh, old)), disk)
    }

    @Test fun disabledHistoryRejectsUndoAndReportsWriteErrors() = runTest {
        val disk = mutableListOf<Pair<Boolean, List<Place>>>()
        val history = DestinationHistory(backgroundScope, true, listOf(old)) { enabled, places ->
            disk.add(enabled to places)
            disk.size > 1
        }
        history.clear()
        yield()
        assertTrue(history.writeFailed.value)
        history.setEnabled(false)
        history.undo(listOf(old))
        history.choose(fresh)
        yield()
        assertTrue(history.places.value.isEmpty())
        assertFalse(history.writeFailed.value)
        assertEquals(false to emptyList<Place>(), disk.last())
    }
}
