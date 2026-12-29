package com.ridedeck.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.ridedeck.app.R
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.MediaRepository
import com.ridedeck.app.data.MediaState
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MusicRefreshUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val media by lazy { MediaRepository(context) }
    private val state = mutableStateOf(MediaState(
        hasAccess = true, hasSession = true, title = "Track", artist = "Artist",
        durationMs = 100_000, canSeek = true, itemGeneration = 1,
    ))
    private val nav = mutableStateOf<NavUi?>(null)
    private val locked = mutableStateOf(false)

    private fun render() {
        compose.setContent {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val scale = minOf(1f, maxWidth / 700.dp, maxHeight / 320.dp)
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * scale)) {
                    DeckTheme {
                        NowPlayingScreen(
                            state.value, media, {}, Modifier.size(700.dp, 320.dp),
                            navUi = nav.value, inputLocked = locked.value,
                        )
                    }
                }
            }
        }
    }

    private fun control(id: Int) = compose.onNodeWithContentDescription(context.getString(id))

    @Test fun approachingTurnReplacesOnlyStatusAndLeavesControlsInPlace() {
        render()
        val controls = listOf(R.string.volume_down, R.string.volume_up, R.string.media_previous, R.string.play, R.string.media_next)
        val bounds = controls.map { control(it).assertIsDisplayed().getUnclippedBoundsInRoot() }
        assertTrue(bounds[1].right <= bounds[2].left)
        compose.onNodeWithText(context.getString(R.string.music_paused)).assertIsDisplayed()
        compose.runOnIdle {
            nav.value = NavUi(
                navigating = true, distToNextM = 350,
                route = Route(
                    listOf(GeoPoint(40.0, 32.0), GeoPoint(40.004, 32.0), GeoPoint(40.004, 32.001)),
                    listOf(Maneuver(10, "Turn right onto Main Street.", "Turn right.", "", 100.0, 1)), 530.0, 45.0,
                ),
            )
        }
        compose.onNodeWithText("Turn right").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.music_paused)).assertDoesNotExist()
        assertEquals(bounds, controls.map { control(it).getUnclippedBoundsInRoot() })
        compose.runOnIdle { nav.value = nav.value?.copy(approximateGuidance = true) }
        compose.onNodeWithText(context.getString(R.string.music_paused)).assertIsDisplayed()
    }

    @Test fun podcastChoiceIsParkedOnlyAndNeverTransfersToANewItem() {
        render()
        control(R.string.media_previous).assertIsDisplayed()
        control(R.string.music_podcast_mode).performClick()
        control(R.string.music_back_15).assertIsDisplayed()
        control(R.string.music_forward_15).assertIsDisplayed()
        compose.runOnIdle { locked.value = true }
        control(R.string.music_podcast_mode).assertDoesNotExist()
        control(R.string.music_forward_15).assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(itemGeneration = 2) }
        control(R.string.media_next).assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(podcastGenre = true) }
        control(R.string.music_forward_15).assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(canSeek = false) }
        control(R.string.music_forward_15).assertDoesNotExist()
        control(R.string.media_next).assertIsDisplayed()
        control(R.string.music_seek).assertDoesNotExist()
    }
}
