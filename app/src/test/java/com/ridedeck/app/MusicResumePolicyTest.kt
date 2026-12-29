package com.ridedeck.app

import com.ridedeck.app.data.MusicResumePolicy
import com.ridedeck.app.util.MusicApp
import com.ridedeck.app.data.MediaSessionActionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicResumePolicyTest {
    private val apps = listOf(MusicApp("A", "music.a"), MusicApp("B", "music.b"))

    @Test fun explicitChoiceOverridesHistoryWithoutPretendingItPlayed() {
        val sources = MusicResumePolicy.sources(apps, "music.b", "music.a")
        assertEquals(apps[1], sources.selected)
        assertEquals(false, sources.lastUsed)
    }

    @Test fun removedAppFallsBackToRealHistoryOrAnInstalledDefault() {
        val sources = MusicResumePolicy.sources(apps, "removed", "music.b")
        assertEquals(apps[1], sources.selected)
        assertEquals(true, sources.lastUsed)
        assertEquals(apps[0], MusicResumePolicy.sources(apps, null, "removed").selected)
        assertNull(MusicResumePolicy.sources(emptyList(), "music.a", "music.b").selected)
    }

    @Test fun noBlindWakeForAnUnrelatedSystemPlayer() {
        assertEquals(false, MusicResumePolicy.canWake("a", "b", "a", true))
        assertEquals(false, MusicResumePolicy.canWake("a", null, "a", true))
        assertEquals(true, MusicResumePolicy.canWake("a", "a", "b", true))
        assertEquals(false, MusicResumePolicy.canWake("b", null, "a", false))
    }

    @Test fun staleLastPlayerFallsBackToInstalledMusicApp() {
        assertEquals("player.available", MusicResumePolicy.select("player.removed", listOf("player.available")) { it == "player.available" })
    }

    @Test fun unavailablePlayersDoNotPretendMusicCanStart() {
        assertNull(MusicResumePolicy.select("player.removed", listOf("player.other")) { false })
    }

    @Test fun installedLastPlayerHasPriority() {
        assertEquals("player.last", MusicResumePolicy.select("player.last", listOf("player.other")) { true })
    }

    @Test fun unsupportedSessionActionIsNeverPresentedAsAvailable() {
        val play = 1L shl 2
        val skip = 1L shl 4
        assertEquals(true, MediaSessionActionPolicy.supports(play or skip, skip))
        assertEquals(false, MediaSessionActionPolicy.supports(play, skip))
        assertEquals(false, MediaSessionActionPolicy.supports(play, 0L))
    }
}
