package com.ridedeck.app.ui

import android.os.SystemClock
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import com.ridedeck.app.data.DashCard
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import com.ridedeck.app.R
import com.ridedeck.app.data.MediaRepository
import com.ridedeck.app.data.MediaState
import com.ridedeck.app.data.positionAtMs

@Composable
fun MediaCard(
    state: MediaState,
    media: MediaRepository,
    onGrantAccess: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    onResumeLast: () -> Unit = { media.resumeLast() },
) {
    val palette = LocalDeckPalette.current
    val reduce = LocalReduceMotion.current
    val tint = rememberMediaTint(state, palette)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(tint, palette.mediaBase)))
            .border(1.dp, palette.border, RoundedCornerShape(28.dp))
    ) {
        when {
            !state.hasAccess -> Prompt(
                text = stringResource(R.string.media_grant_prompt),
                hint = stringResource(R.string.media_access_settings_hint),
                button = stringResource(R.string.grant_access),
                onClick = onGrantAccess,
            )
            // Nothing running: one tap starts the last music app where it stopped. With no compatible
            // player installed there is nothing to resume, so say that instead of offering a dead button.
            !state.hasSession -> {
                val canResume = remember(media) { media.canResumeLast() }
                if (canResume) {
                    Prompt(
                        text = stringResource(R.string.media_not_playing),
                        hint = stringResource(R.string.media_empty_hint),
                        button = stringResource(R.string.play),
                        onClick = onResumeLast,
                    )
                } else {
                    Prompt(
                        text = stringResource(R.string.media_no_player),
                        hint = null,
                        button = null,
                        onClick = {},
                    )
                }
            }
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                // Reserve both touch rows first. On short landscape panels only the gutters shrink.
                val vertical = ((maxHeight - 144.dp) / 2).coerceIn(0.dp, 16.dp)
                val coverHeight = (maxHeight - vertical * 2 - 76.dp).coerceAtLeast(64.dp)
                val progressFits = maxHeight >= 140.dp
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = vertical),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Top: cover, title and artist; a tap on any of it opens the full music screen.
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp, max = coverHeight)
                            .pressClickable(onClick = onOpenNowPlaying),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The cover slides like on the music screen; it also breathes a little while music plays.
                        val coverScale by animateFloatAsState(if (state.playing || reduce) 1f else 0.92f, spring(stiffness = Spring.StiffnessLow), label = "cover")
                        Box(
                            modifier = Modifier.size(68.dp).graphicsLayer { scaleX = coverScale; scaleY = coverScale }
                                .clip(RoundedCornerShape(16.dp)).background(DeckColors.CardHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            TrackCover(state.title, state.artist, state.art, state.artIsPlaceholder, { media.skipDirection }, 34.dp)
                        }
                        AnimatedContent(
                            targetState = state.title to state.artist,
                            transitionSpec = { trackTransition(media.skipDirection, reduce) },
                            modifier = Modifier.weight(1f).padding(start = 14.dp),
                            label = "cardTitle",
                        ) { (title, artist) ->
                            Column {
                                Text(
                                    title.ifBlank { stringResource(R.string.unknown_track) },
                                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = palette.text,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(artist, fontSize = 16.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (state.playing) Equalizer(Modifier.padding(start = 10.dp))
                    }
                    if (progressFits) DashboardProgress(state)
                    // Bottom: volume, previous, play, next, volume across the whole card width.
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        // Five 64 dp targets need 328 dp of content width. Below that, volume lives on
                        // the full Now Playing screen and the hardware keys; never shrink a target.
                        val compact = maxWidth < CARD_FULL_CONTROLS_WIDTH
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!compact) {
                                ControlButton(Icons.AutoMirrored.Rounded.VolumeDown, stringResource(R.string.volume_down), 64, soft = true, onClick = media::volumeDown)
                            }
                            ControlButton(Icons.Rounded.SkipPrevious, stringResource(R.string.media_previous), 64, onClick = { media.previous() })
                            ControlButton(
                                if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                stringResource(if (state.playing) R.string.media_pause else R.string.play), 72, filled = true,
                                haptic = if (state.playing) RideHaptic.ToggleOff else RideHaptic.ToggleOn, onClick = media::togglePlay,
                            )
                            ControlButton(Icons.Rounded.SkipNext, stringResource(R.string.media_next), 64, onClick = { media.next() })
                            if (!compact) {
                                ControlButton(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.volume_up), 64, soft = true, onClick = media::volumeUp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A passive indicator. Seeking remains available only in Now Playing. */
internal fun dashboardProgressFraction(state: MediaState, nowMs: Long): Float? {
    if (state.durationMs <= 0 || state.positionMs < 0) return null
    if (state.positionAt <= 0 && (state.playing || state.positionMs == 0L)) return null
    return state.positionAtMs(nowMs).toFloat() / state.durationMs
}

@Composable
private fun DashboardProgress(state: MediaState) {
    val initial = dashboardProgressFraction(state, SystemClock.elapsedRealtime()) ?: return
    val fraction by produceState(initial, state) {
        do {
            value = dashboardProgressFraction(state, SystemClock.elapsedRealtime()) ?: return@produceState
            if (!state.playing || state.speed == 0f) break
            delay(1000)
        } while (true)
    }
    val color = LocalDeckPalette.current.text
    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(color.copy(alpha = 0.24f))
        .testTag("dashboard-progress")) {
        Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(color, CircleShape))
    }
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    description: String,
    size: Int,
    filled: Boolean = false,
    soft: Boolean = false,
    haptic: RideHaptic = RideHaptic.Tap,
    onClick: () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    Box(
        modifier = Modifier
            .pressClickable(haptic = haptic, onClick = onClick)
            .size(size.dp)
            .clip(CircleShape)
            .background(if (filled) LocalDeckPalette.current.strong else if (soft) LocalDeckPalette.current.track else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(icon, animationSpec = tween(if (reduce) 0 else 200), label = "icon") { shown ->
            Icon(shown, description, tint = if (filled) LocalDeckPalette.current.onStrong else LocalDeckPalette.current.text, modifier = Modifier.size((size * 0.62f).dp))
        }
    }
}

@Composable
private fun Prompt(text: String, hint: String?, button: String?, onClick: () -> Unit) {
    val palette = LocalDeckPalette.current
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The action keeps a fixed 72 dp target; only the informative text scrolls when a short
        // card (or a large font) leaves less room, so the explanation is never silently dropped.
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold,
                    color = palette.text, textAlign = TextAlign.Center,
                )
                if (!hint.isNullOrBlank()) {
                    Spacer(Modifier.size(4.dp))
                    Text(
                        hint, fontSize = 14.sp, lineHeight = 18.sp, color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (button != null) {
            Spacer(Modifier.size(8.dp))
            PillButton(
                button, DeckColors.Blue, onClick,
                horizontalPadding = 20.dp, minHeight = 72.dp,
                fontSize = cappedSp(20f, maxScale = 1.25f), singleLine = true,
            )
        }
    }
}

/** Full five-control row needs this much width inside the card padding. */
private val CARD_FULL_CONTROLS_WIDTH = 328.dp

/** Album-art tint for the media cards: a dark swatch at night, a light one by day. */
internal fun mediaTint(art: android.graphics.Bitmap?, palette: DeckPalette): Color {
    val fallback = palette.card
    val bmp = art ?: return fallback
    val swatch = Palette.from(bmp).generate()
    val rgb = if (palette.isDay) swatch.getLightMutedColor(fallback.toArgb()) else swatch.getDarkMutedColor(fallback.toArgb())
    return Color(rgb)
}

/** While guiding, the full map area wins over unconfigured or idle dashboard slots. */
internal fun dashboardCards(
    configured: List<DashCard>,
    moving: Boolean,
    guiding: Boolean,
    mediaAccess: Boolean,
    mediaSession: Boolean,
): List<DashCard> {
    val showPlayback = mediaAccess && mediaSession && DashCard.MEDIA in configured
    if (guiding) return if (showPlayback) listOf(DashCard.NAV, DashCard.MEDIA) else listOf(DashCard.NAV)
    return configured.filter {
        when (it) {
            DashCard.NONE -> false
            DashCard.APPS -> !moving
            DashCard.MEDIA -> !moving || showPlayback
            DashCard.NAV -> true
        }
    }
}

@Composable
internal fun MusicSetupCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalDeckPalette.current
    val shape = RoundedCornerShape(28.dp)
    BoxWithConstraints(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(palette.card, palette.mediaBase)))
            .border(1.dp, palette.border, shape),
    ) {
        val compact = maxHeight < 178.dp
        val showTitle = maxHeight >= 126.dp
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = if (compact) 6.dp else 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            if (showTitle) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = if (palette.isDay) dangerColor(palette) else Color(0xFFFF6175),
                    modifier = Modifier.size(26.dp))
                Text(stringResource(if (compact) R.string.dock_music else R.string.panel_music), fontSize = cappedSp(20f),
                    fontWeight = FontWeight.SemiBold, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!compact) Text(
                stringResource(R.string.panel_music_hint), color = palette.textSecondary, fontSize = cappedSp(15f),
                lineHeight = cappedSp(18f), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
            PillButton(stringResource(if (compact) R.string.panel_music else R.string.grant_access), DeckColors.Blue, onClick,
                minHeight = 64.dp, horizontalPadding = 22.dp, fontSize = cappedSp(18f), singleLine = true)
        }
    }
}

@Composable
internal fun PlaybackStrip(state: MediaState, media: MediaRepository, onOpen: () -> Unit, modifier: Modifier) {
    val palette = LocalDeckPalette.current
    BoxWithConstraints(modifier.card(22)) {
        val showTitle = maxWidth >= 286.dp
        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (showTitle) {
                Column(Modifier.weight(1f).height(64.dp).pressClickable(onClick = onOpen).padding(start = 10.dp),
                    verticalArrangement = Arrangement.Center) {
                    Text(state.title.ifBlank { stringResource(R.string.dock_music) }, fontSize = cappedSp(17f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, color = palette.text)
                    if (state.artist.isNotBlank()) Text(state.artist, fontSize = cappedSp(14f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.muted)
                }
            }
            ControlButton(Icons.Rounded.SkipPrevious, stringResource(R.string.media_previous), 64) { media.previous() }
            ControlButton(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (state.playing) R.string.media_pause else R.string.play), 64, filled = true,
                onClick = media::togglePlay)
            ControlButton(Icons.Rounded.SkipNext, stringResource(R.string.media_next), 64) { media.next() }
        }
    }
}
