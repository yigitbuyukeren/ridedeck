package com.ridedeck.app

import com.ridedeck.app.data.SpeechPriority
import com.ridedeck.app.data.SpeechSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KoreSpeechSessionTest {
    private class Rig {
        var focus = true
        var accepted = true
        var abandoned = 0
        var ttsStops = 0
        var koreStops = 0
        val spoken = mutableListOf<Pair<String, String>>()
        val played = mutableListOf<Pair<List<String>, String>>()
        val session = SpeechSession(
            requestFocus = { focus },
            abandonFocus = { abandoned++ },
            speak = { text, id -> spoken += text to id; true },
            stopEngine = { ttsStops++ },
            playKore = { clips, id -> played += clips to id; accepted },
            stopKorePlayer = { koreStops++ },
        )
    }

    @Test fun messageContentCannotStartClipsAndStopKoreLeavesTtsAlone() {
        val r = Rig()
        val literal = "kore://nav/turn_left"
        r.session.announce(literal, SpeechPriority.MESSAGE)
        r.session.stopKore()
        assertEquals(literal, r.spoken.single().first)
        assertTrue(r.played.isEmpty())
        assertEquals(0, r.ttsStops)
        assertEquals(0, r.abandoned)
    }

    @Test fun sosCutsOffKoreAndStaleCallbacksCannotFinishSos() {
        val r = Rig()
        r.session.announceKore(listOf("turn"))
        val old = r.played.single().second
        r.session.announce("SOS", SpeechPriority.SOS)
        r.session.announceKore(listOf("pending"))
        r.session.announce("message", SpeechPriority.MESSAGE)
        r.session.stopKore()
        r.session.complete(old)
        r.session.timeout(old)
        assertEquals(SpeechPriority.SOS, r.session.activePriority)
        assertEquals(1, r.koreStops)
        assertEquals(0, r.ttsStops)
        assertEquals(1, r.abandoned)
        r.session.complete(r.spoken.single().second)
        assertEquals(1, r.played.size)
        assertEquals("message", r.spoken.last().first)
    }

    @Test fun stopKorePreservesWaitingNavigationTextAndReleasesWaitingMessages() {
        val r = Rig()
        r.session.announce("SOS", SpeechPriority.SOS)
        r.session.announce("English navigation")
        r.session.stopKore()
        r.session.complete(r.spoken.single().second)
        assertEquals("English navigation", r.spoken.last().first)
        r.session.announceKore(listOf("turn"))
        assertEquals(1, r.ttsStops)
        r.session.announce("weather", SpeechPriority.WEATHER)
        r.session.stopKore()
        assertEquals(1, r.koreStops)
        assertEquals("weather", r.spoken.last().first)
    }

    @Test fun onlyNewestPhraseWaitsBehindSosAndItsClipsAreSnapshotted() {
        val r = Rig()
        r.session.announce("SOS", SpeechPriority.SOS)
        r.session.announceKore(listOf("old"))
        val phrase = mutableListOf("distance", "turn")
        r.session.announceKore(phrase)
        phrase.clear()
        assertTrue(r.played.isEmpty())
        r.session.complete(r.spoken.single().second)
        assertEquals(listOf("distance", "turn"), r.played.single().first)
        r.session.complete(r.played.single().second)
        assertEquals(2, r.abandoned)
        assertNull(r.session.activePriority)
    }

    @Test fun languageChangeClearsOldClipsEvenDuringSosAndStopsRecordedSpeechWithoutTts() {
        val r = Rig()
        r.session.announce("SOS", SpeechPriority.SOS)
        r.session.announceKore(listOf("old"))
        r.session.languageChanged()
        assertEquals(SpeechPriority.SOS, r.session.activePriority)
        r.session.complete(r.spoken.single().second)
        assertTrue(r.played.isEmpty())
        r.session.announceKore(listOf("turn"))
        r.session.languageChanged()
        assertEquals(1, r.koreStops)
        assertEquals(0, r.ttsStops)
        assertNull(r.session.activePriority)
    }

    @Test fun focusDenialRejectionCallTimeoutAndCloseNeverLeakOwnership() {
        val r = Rig()
        val phrase = listOf("turn")
        r.focus = false
        r.session.announceKore(phrase)
        assertTrue(r.played.isEmpty())
        r.focus = true
        r.accepted = false
        r.session.announceKore(phrase)
        assertEquals(1, r.abandoned)
        r.accepted = true
        r.session.announceKore(phrase)
        r.session.suspendForCall(true)
        r.session.announceKore(phrase)
        r.session.suspendForCall(false)
        assertEquals(2, r.played.size)
        r.session.announceKore(phrase)
        r.session.timeout(r.played.last().second)
        r.session.announceKore(phrase)
        r.session.close()
        r.session.announceKore(phrase)
        assertEquals(4, r.played.size)
        assertEquals(4, r.abandoned)
        assertEquals(3, r.koreStops)
        assertNull(r.session.activePriority)
    }
}
