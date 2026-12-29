package com.ridedeck.app

import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.MediaState
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.NavigationTermination
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.isPodcastGenre
import com.ridedeck.app.data.podcastTargetMs
import com.ridedeck.app.data.volumePercent
import com.ridedeck.app.ui.MusicTurn
import com.ridedeck.app.ui.musicTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicPlaybackTest {
    private val episode = MediaState(
        hasAccess = true, hasSession = true, playing = true, podcastGenre = true, canSeek = true,
        durationMs = 90_000, positionMs = 30_000, positionAt = 1_000, speed = 1.5f,
    )
    private val step = Maneuver(10, "Turn right onto Main Street.", "Turn right.", "", 100.0, 1)
    private val route = Route(
        listOf(GeoPoint(40.0, 32.0), GeoPoint(40.004, 32.0), GeoPoint(40.004, 32.001)),
        listOf(step), 530.0, 45.0,
    )
    private val guidance = NavUi(navigating = true, route = route, distToNextM = 350)

    @Test fun volumeUsesTheActiveStreamRangeAndRoundsInsteadOfAssumingTenSteps() {
        assertEquals(0, volumePercent(2, 2, 17))
        assertEquals(47, volumePercent(9, 2, 17))
        assertEquals(100, volumePercent(17, 2, 17))
        assertNull(volumePercent(0, 0, 0))
    }

    @Test fun onlyExactPodcastGenreOrExplicitSelectionEnablesSeeking() {
        assertTrue(isPodcastGenre(" Podcast "))
        assertTrue(isPodcastGenre("PODCASTS"))
        for (genre in listOf(null, "", "Music", "Spoken Word", "Podcast theme")) {
            assertFalse(isPodcastGenre(genre))
        }
        val unknown = episode.copy(title = "Podcast", podcastGenre = false)
        assertNull(unknown.podcastTargetMs(3_000, forward = true, selected = false))
        assertEquals(48_000L, unknown.podcastTargetMs(3_000, forward = true, selected = true))
        for (unsupported in listOf(
            episode.copy(canSeek = false), episode.copy(durationMs = 0), episode.copy(positionMs = -1),
            episode.copy(hasSession = false), episode.copy(hasAccess = false),
        )) {
            assertNull(unsupported.podcastTargetMs(3_000, forward = true, selected = true))
        }
    }

    @Test fun skipsUsePlaybackSpeedAndClampToTheEpisode() {
        assertEquals(18_000L, episode.podcastTargetMs(3_000, forward = false, selected = false))
        assertEquals(90_000L, episode.podcastTargetMs(32_000, forward = true, selected = false))
        val paused = episode.copy(playing = false, positionMs = 1_000)
        assertEquals(0L, paused.podcastTargetMs(32_000, forward = false, selected = false))
        assertEquals(16_000L, paused.podcastTargetMs(32_000, forward = true, selected = false))
        assertEquals(45_000L, episode.copy(positionAt = 0).podcastTargetMs(32_000, true, false))
    }

    @Test fun musicUsesOnlyTheCurrentVerifiedApproachingTurn() {
        assertEquals(MusicTurn(10, 350, "Turn right"), guidance.musicTurn())
        assertEquals(500, guidance.copy(distToNextM = 500).musicTurn()?.distanceM)
        for (invalid in listOf(
            guidance.copy(navigating = false), guidance.copy(approximateGuidance = true),
            guidance.copy(arrived = true), guidance.copy(rerouting = true),
            guidance.copy(guidanceDegraded = true), guidance.copy(termination = NavigationTermination.USER_CANCELLED),
            guidance.copy(route = null), guidance.copy(maneuverIndex = -1), guidance.copy(maneuverIndex = 1),
            guidance.copy(distToNextM = 0), guidance.copy(distToNextM = 501),
        )) assertNull(invalid.musicTurn())
        for (invalid in listOf(
            step.copy(type = 4), step.copy(type = 8), step.copy(type = 17), step.copy(type = 99),
            step.copy(isStop = true), step.copy(beginIndex = 10), step.copy(instruction = "", alert = ""),
        )) assertNull(guidance.copy(route = route.copy(maneuvers = listOf(invalid))).musicTurn())
    }
}
