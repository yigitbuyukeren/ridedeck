package com.ridedeck.app

import com.ridedeck.app.data.KorePlayer
import com.ridedeck.app.data.KoreTrack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KorePlayerTest {
    private class Track : KoreTrack {
        var started = false
        var releases = 0
        val end = CompletableDeferred<Unit>()

        override suspend fun playToEnd() {
            started = true
            end.await()
        }

        override fun release() { releases++ }
    }

    @Test fun replacementStopsImmediatelyAndOnlyTheNewPhraseCanComplete() = runTest {
        val first = Track()
        val second = Track()
        val finished = mutableListOf<String>()
        val player = KorePlayer(
            prepare = { clips, rate ->
                assertEquals(1.2f, rate, 0f)
                if (clips == listOf("first")) first else second
            },
            canPlay = { true },
            finished = { finished += it },
            main = StandardTestDispatcher(testScheduler),
            io = StandardTestDispatcher(testScheduler),
        )
        player.play(listOf("first"), 1.2f, "a")
        runCurrent()
        assertTrue(first.started)
        player.play(listOf("second"), 1.2f, "b")
        assertEquals(1, first.releases)
        first.end.complete(Unit)
        runCurrent()
        assertTrue(second.started)
        assertTrue(finished.isEmpty())
        second.end.complete(Unit)
        runCurrent()
        assertEquals(listOf("b"), finished)
        assertEquals(1, first.releases)
        assertEquals(1, second.releases)
        player.close()
    }

    @Test fun closeBetweenLoadingAndMainDispatchDisposesTheBufferWithoutPlaying() = runTest {
        val track = Track()
        lateinit var player: KorePlayer
        player = KorePlayer(
            prepare = { _, _ ->
                // Schedule shutdown before the newly loaded track is delivered to main.
                launch { player.close() }
                track
            },
            canPlay = { true },
            finished = { error("Cancelled playback reported completion") },
            main = StandardTestDispatcher(testScheduler),
            io = StandardTestDispatcher(testScheduler),
        )
        player.play(listOf("turn"), 1f, "a")
        runCurrent()
        assertFalse(track.started)
        assertEquals(1, track.releases)
        assertFalse(player.play(listOf("turn"), 1f, "late"))
    }

    @Test fun missingAssetAndCallDuringLoadBothSettleTheSession() = runTest {
        val track = Track()
        val finished = mutableListOf<String>()
        val player = KorePlayer(
            prepare = { clips, _ ->
                if ("missing" in clips) error("Asset unavailable")
                track
            },
            canPlay = { false },
            finished = { finished += it },
            main = StandardTestDispatcher(testScheduler),
            io = StandardTestDispatcher(testScheduler),
        )
        player.play(listOf("missing"), 1f, "a")
        runCurrent()
        player.play(listOf("turn"), 1f, "b")
        runCurrent()
        assertEquals(listOf("a", "b"), finished)
        assertFalse(track.started)
        assertEquals(1, track.releases)
        player.close()
    }
}
