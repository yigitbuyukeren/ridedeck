package com.ridedeck.app.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ridedeck.app.R
import com.ridedeck.app.data.MediaRepository
import com.ridedeck.app.data.MediaState
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.canJump
import com.ridedeck.app.data.positionAtMs
import com.ridedeck.app.util.MusicApp
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(
    state: MediaState,
    media: MediaRepository,
    onGrantAccess: () -> Unit,
    modifier: Modifier = Modifier,
    onResumeLast: () -> Unit = { media.resumeLast() },
    navUi: NavUi? = null,
    inputLocked: Boolean = false,
    onSelectSource: (MusicApp) -> Unit = media::chooseSource,
    onOpenSource: (MusicApp) -> Unit = { media.openSource(it) },
) {
    val palette = LocalDeckPalette.current
    val reduce = LocalReduceMotion.current || rememberSystemReduceMotion()
    CompositionLocalProvider(LocalReduceMotion provides reduce) {
        val colors = rememberMusicColors(state)
        val shape = RoundedCornerShape(28.dp)
        Box(modifier.clip(shape).background(colors.background).border(1.dp, palette.border, shape)) {
            if (!state.hasAccess) {
                Empty(
                    text = stringResource(R.string.media_grant_prompt),
                    hint = stringResource(R.string.media_access_settings_hint),
                    button = stringResource(R.string.grant_access),
                    onClick = onGrantAccess,
                )
            } else MusicSessionSurface(
                state, expanded = true, inputLocked = inputLocked, onPlay = onResumeLast,
                onOpenPlayer = {}, onSelect = onSelectSource, onOpenApp = onOpenSource,
            ) { current ->
                Player(current, media, colors, navUi?.musicTurn(), inputLocked)
            }
        }
    }
}

@Composable
private fun Player(
    state: MediaState,
    media: MediaRepository,
    colors: MusicColors,
    turn: MusicTurn?,
    inputLocked: Boolean,
) {
    // Intentionally not saveable. Neither another episode nor a new session inherits a manual choice.
    var selected by remember(state.itemGeneration) { mutableStateOf(false) }
    val podcast = state.canJump && (state.podcastGenre || selected)
    val toggle: (() -> Unit)? = if (!inputLocked && state.canJump && !state.podcastGenre) {
        { selected = !selected }
    } else null

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = if (maxWidth < 460.dp) 10.dp else (maxWidth * 0.046f).coerceAtMost(36.dp)
        val inset = (maxHeight * 0.055f).coerceIn(8.dp, 24.dp)
        val width = maxWidth - side * 2
        val height = maxHeight - inset * 2
        val gap = if (width < 430.dp) 8.dp else (width * 0.054f).coerceAtMost(40.dp)
        val stacked = width < 168.dp + gap + 194.dp || height < 188.dp
        val coverSize = if (stacked) minOf(width, 220.dp) else {
            minOf(width * 0.375f, height - 80.dp, width - gap - 194.dp).coerceAtLeast(168.dp)
        }
        val artwork: @Composable () -> Unit = {
            val square = if (stacked) coverSize else minOf(coverSize, height - 80.dp)
            Box(Modifier.size(square)) {
                Cover(state, direction = { media.skipDirection }, onNext = { media.next() }, onPrevious = { media.previous() })
            }
        }
        val info: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (height < 300.dp) 2.dp else 10.dp)) {
                TrackTitle(state, colors)
                Progress(state, colors.accent, media::seekTo)
            }
        }
        val controls: @Composable () -> Unit = {
            Transport(state, media, podcast, selected)
        }
        val content = Modifier.fillMaxSize().padding(horizontal = side, vertical = inset)
        if (stacked) {
            // Keep all five controls reachable in a narrow split window or portrait test host.
            Column(content, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MusicStatus(state.playing, turn, colors.accent, selected, toggle)
                    info()
                    artwork()
                    if (height < 188.dp) MusicVolume(media)
                }
                if (height >= 188.dp) Box(Modifier.width(coverSize)) { MusicVolume(media) }
                controls()
            }
        } else {
            Row(content, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(coverSize), horizontalAlignment = Alignment.CenterHorizontally) {
                    artwork()
                    Spacer(Modifier.height(12.dp))
                    MusicVolume(media)
                }
                Spacer(Modifier.width(gap))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    MusicStatus(state.playing, turn, colors.accent, selected, toggle)
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        Column(Modifier.verticalScroll(rememberScrollState())) { info() }
                    }
                    controls()
                }
            }
        }
    }
}

@Composable
private fun Transport(state: MediaState, media: MediaRepository, podcast: Boolean, selected: Boolean) {
    val palette = LocalDeckPalette.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val main = (maxWidth - 130.dp).coerceIn(64.dp, 84.dp)
        val outer = ((maxWidth - main - 2.dp) / 2).coerceIn(64.dp, 72.dp)
        val padding = ((maxWidth - main - outer * 2) / 5).coerceIn(0.dp, 32.dp)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = padding),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(
                if (podcast) Icons.Rounded.Replay else Icons.Rounded.SkipPrevious,
                stringResource(if (podcast) R.string.music_back_15 else R.string.media_previous),
                outer, palette.glassBottom, jump = podcast,
            ) {
                if (podcast) media.jumpPodcast(state.itemGeneration, false, selected) else media.previous()
            }
            RoundButton(
                if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (state.playing) R.string.media_pause else R.string.play),
                main, palette.strong, dark = true,
                haptic = if (state.playing) RideHaptic.ToggleOff else RideHaptic.ToggleOn, onClick = media::togglePlay,
            )
            RoundButton(
                if (podcast) Icons.Rounded.Replay else Icons.Rounded.SkipNext,
                stringResource(if (podcast) R.string.music_forward_15 else R.string.media_next),
                outer, palette.glassBottom, jump = podcast, mirror = podcast,
            ) {
                if (podcast) media.jumpPodcast(state.itemGeneration, true, selected) else media.next()
            }
        }
    }
}

@Composable
private fun MusicVolume(media: MediaRepository) {
    val palette = LocalDeckPalette.current
    var percent by remember(media) { mutableStateOf(media.musicVolumePercent()) }
    var adjustment by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf(false) }
    LifecycleResumeEffect(media) {
        percent = media.musicVolumePercent()
        val stop = media.observeMusicVolume { percent = media.musicVolumePercent() }
        onPauseOrDispose { stop() }
    }
    fun adjust(raise: Boolean) {
        media.adjustMusicVolume(raise)
        percent = media.musicVolumePercent()
        adjustment++
    }
    LaunchedEffect(adjustment) {
        if (adjustment == 0) return@LaunchedEffect
        feedback = true
        delay(150) // Bluetooth devices can acknowledge a change after adjustStreamVolume returns.
        percent = media.musicVolumePercent()
        delay(1100)
        feedback = false
    }
    val level = percent
    val label = level?.let { stringResource(R.string.music_volume_percent, it) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(palette.mediaBase.copy(alpha = 0.6f))
                .border(1.dp, palette.border, CircleShape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.AutoMirrored.Rounded.VolumeDown, stringResource(R.string.volume_down), 68.dp, Color.Transparent) { adjust(false) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (level != null && label != null) {
                    Canvas(Modifier.fillMaxWidth().height(20.dp).semantics { contentDescription = label }) {
                        val step = size.width / 10
                        repeat(10) { index ->
                            val filled = (level - index * 10).coerceIn(0, 10) / 10f
                            val x = step * (index + 0.5f)
                            val stroke = minOf(step * 0.65f, 6.dp.toPx())
                            val bottom = Offset(x, size.height - stroke / 2)
                            drawLine(palette.track, bottom, Offset(x, stroke / 2), stroke, StrokeCap.Round)
                            if (filled > 0f) {
                                drawLine(palette.text, bottom, Offset(x, bottom.y - (size.height - stroke) * filled), stroke, StrokeCap.Round)
                            }
                        }
                    }
                }
            }
            RoundButton(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.volume_up), 68.dp, Color.Transparent) { adjust(true) }
        }
        if (feedback && level != null) {
            Text(
                stringResource(R.string.music_percent, level),
                fontSize = cappedSp(16f), fontWeight = FontWeight.Bold, color = palette.text, maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 52.dp).clip(CircleShape)
                    .background(palette.mediaBase).padding(vertical = 8.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Album art: swipe it sideways for the next or previous track; it eases back and shrinks a little while paused. */
@Composable
private fun Cover(state: MediaState, direction: () -> Int, onNext: () -> Unit, onPrevious: () -> Unit) {
    val haptics = rememberRideHaptics()
    val reduce = LocalReduceMotion.current
    var drag by remember { mutableFloatStateOf(0f) }
    // Reduced motion: the cover follows the finger 1:1 but does not spring back or breathe.
    val offset by animateFloatAsState(if (reduce) 0f else drag, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "swipe")
    val scale by animateFloatAsState(if (state.playing || reduce) 1f else 0.93f, spring(stiffness = Spring.StiffnessLow), label = "cover")
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationX = if (reduce) drag else offset; scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(24.dp))
            .background(DeckColors.CardHigh)
            .pointerInput(state.hasSession) {
                if (!state.hasSession) return@pointerInput
                val threshold = minOf(80.dp.toPx(), size.width * 0.26f)
                var crossed = false
                detectHorizontalDragGestures(
                    onDragStart = { crossed = false },
                    onDragEnd = {
                        when {
                            drag <= -threshold -> onNext()
                            drag >= threshold -> onPrevious()
                        }
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                ) { _, delta ->
                    drag = (drag + delta).coerceIn(-threshold * 1.5f, threshold * 1.5f)
                    // One light tick when the swipe is far enough to change track; no buzzing while dragging.
                    if (!crossed && kotlin.math.abs(drag) >= threshold) {
                        crossed = true
                        haptics.perform(RideHaptic.Select)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        TrackCover(state.title, state.artist, state.art, state.artIsPlaceholder, direction, 72.dp)
    }
}

@Composable
private fun TrackTitle(state: MediaState, colors: MusicColors) {
    val palette = LocalDeckPalette.current
    val reduce = LocalReduceMotion.current
    Row(verticalAlignment = Alignment.Top) {
        AnimatedContent(
            targetState = state.title to state.artist,
            transitionSpec = {
                if (reduce) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 4 }) togetherWith fadeOut(tween(200))
                }
            },
            modifier = Modifier.weight(1f, fill = false),
            label = "title",
        ) { (title, artist) ->
            Column {
                Text(
                    title.ifBlank { stringResource(R.string.unknown_track) },
                    fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, color = colors.title,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (artist.isNotBlank()) {
                    Text(artist, fontSize = 19.sp, lineHeight = 23.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (state.playing) Equalizer(Modifier.padding(start = 12.dp, top = 6.dp), colors.accent)
    }
}

/** Three bars that bounce while music plays; with reduced motion they stay still. */
@Composable
internal fun Equalizer(modifier: Modifier = Modifier, color: Color = LocalDeckPalette.current.text) {
    val reduce = LocalReduceMotion.current
    val transition = if (reduce) null else rememberInfiniteTransition(label = "eq")
    Row(modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        listOf(420, 560, 700).forEachIndexed { i, ms ->
            val h = if (transition == null) {
                // A readable static profile instead of a repeating animation.
                0.45f + i * 0.18f
            } else {
                transition.animateFloat(
                    0.25f, 1f,
                    infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse, StartOffset(i * 120)),
                    label = "bar$i",
                ).value
            }
            // Scaled in the draw phase: animating the height asked for a new layout on every frame.
            Box(
                Modifier.width(5.dp).fillMaxHeight()
                    .graphicsLayer { scaleY = h; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }
                    .clip(RoundedCornerShape(3.dp)).background(color),
            )
        }
    }
}

/** A bar you can tap or drag to jump to a point in the track; it grows a handle while touched. */
@Composable
private fun Progress(state: MediaState, accent: Color, onSeek: (Long) -> Unit) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.playing) {
        while (state.playing) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
        now = SystemClock.elapsedRealtime()
    }
    val clamped = state.positionAtMs(now)
    val playedFraction = if (state.durationMs > 0) clamped.toFloat() / state.durationMs else 0f
    val palette = LocalDeckPalette.current
    var touched by remember(state.itemGeneration, state.canSeek, state.durationMs) { mutableStateOf<Float?>(null) }
    val fraction = touched ?: playedFraction
    val thickness = if (touched != null) 12.dp else 6.dp
    val seekable = state.canSeek && state.durationMs > 0
    val seekLabel = stringResource(R.string.music_seek)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .semantics {
                if (seekable) {
                    contentDescription = seekLabel
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress {
                        onSeek((it.coerceIn(0f, 1f) * state.durationMs).toLong())
                        true
                    }
                }
            }
            .pointerInput(seekable, state.durationMs, state.itemGeneration) {
                if (!seekable) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var dragging = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed) break
                            val delta = change.position - down.position
                            if (!dragging && delta.getDistance() > viewConfiguration.touchSlop) {
                                // Leave vertical movement to the scrollable information region.
                                if (kotlin.math.abs(delta.y) > kotlin.math.abs(delta.x)) break
                                dragging = true
                            }
                            val position = (change.position.x / size.width).coerceIn(0f, 1f)
                            if (!change.pressed) {
                                change.consume()
                                onSeek((position * state.durationMs).toLong())
                                break
                            }
                            if (dragging) {
                                touched = position
                                change.consume()
                            }
                        }
                    } finally {
                        touched = null
                    }
                }
            },
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().height(36.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(thickness).clip(CircleShape).background(palette.track)) {
                Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().background(accent))
            }
            if (seekable) {
                val knob = if (touched == null) 14.dp else 20.dp
                Box(
                    Modifier.offset(x = (maxWidth - knob) * fraction).size(knob)
                        .clip(CircleShape).background(palette.text),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val shown = touched?.let { (it * state.durationMs).toLong() } ?: clamped
            Text(clock(shown), fontSize = 15.sp, color = palette.textSecondary)
            if (state.durationMs > 0) Text(clock(state.durationMs), fontSize = 15.sp, color = palette.textSecondary)
        }
    }
}

private fun clock(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
private fun RoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    size: Dp,
    background: Color,
    dark: Boolean = false,
    jump: Boolean = false,
    mirror: Boolean = false,
    haptic: RideHaptic = RideHaptic.Tap,
    onClick: () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    Box(
        modifier = Modifier
            .pressClickable(haptic = haptic, onClick = onClick)
            .semantics { contentDescription = description }
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(icon, animationSpec = tween(if (reduce) 0 else 200), label = "icon") { shown ->
            Icon(
                shown, null,
                tint = if (dark) LocalDeckPalette.current.onStrong else LocalDeckPalette.current.text,
                modifier = Modifier.size(size * if (jump) 0.75f else 0.6f).graphicsLayer { scaleX = if (mirror) -1f else 1f },
            )
        }
        if (jump) {
            Text(
                stringResource(R.string.music_jump_seconds), color = LocalDeckPalette.current.text,
                fontSize = cappedSp(14f, 1f), fontWeight = FontWeight.Bold,
                modifier = Modifier.offset(y = 2.dp).clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun Empty(text: String, hint: String?, button: String, onClick: () -> Unit) {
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
        Spacer(Modifier.size(8.dp))
        PillButton(
            button, DeckColors.Blue, onClick,
            horizontalPadding = 20.dp, minHeight = 72.dp,
            fontSize = cappedSp(20f, maxScale = 1.25f), singleLine = true,
        )
    }
}
