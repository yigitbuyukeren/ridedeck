package com.ridedeck.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.ridedeck.app.R
import com.ridedeck.app.data.MediaState
import com.ridedeck.app.util.MusicApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only session changes crossfade. A pause keeps the real cover, seek position and controls. */
@Composable
internal fun MusicSessionSurface(
    state: MediaState,
    expanded: Boolean,
    inputLocked: Boolean,
    onPlay: () -> Unit,
    onOpenPlayer: () -> Unit,
    onSelect: (MusicApp) -> Unit,
    onOpenApp: (MusicApp) -> Unit = {},
    player: @Composable (MediaState) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedContent(
        targetState = state,
        contentKey = { it.hasSession },
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            fadeIn(tween(if (reduceMotion) 0 else 280)) togetherWith fadeOut(tween(if (reduceMotion) 0 else 180))
        },
        label = "musicSession",
    ) { current ->
        if (current.hasSession) {
            player(current)
        } else {
            val sources = current.sources
            IdleMusic(
                sources.installed, sources.selected, sources.lastUsed, expanded, inputLocked,
                onPlay = { if (!state.hasSession) onPlay() },
                onOpenPlayer = onOpenPlayer,
                onSelect = { if (!inputLocked && !state.hasSession) onSelect(it) },
                onOpenApp = { if (!inputLocked && !state.hasSession) onOpenApp(it) },
            )
        }
    }
}

@Composable
internal fun IdleMusic(
    sources: List<MusicApp>,
    selected: MusicApp?,
    lastUsed: Boolean,
    expanded: Boolean,
    inputLocked: Boolean,
    onPlay: () -> Unit,
    onOpenPlayer: () -> Unit,
    onSelect: (MusicApp) -> Unit,
    onOpenApp: (MusicApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val day = LocalDeckPalette.current.isDay
    val titleInk = if (day) Color(0xFF291B36) else Color.White
    BoxWithConstraints(
        modifier.fillMaxSize().vinylBackground(expanded, day),
    ) {
        val canOpen = selected != null && sources.isNotEmpty() && !expanded && !inputLocked
        val end = (maxWidth * 0.05f).coerceIn(10.dp, 40.dp)
        val sectionGap = (maxHeight * 0.05f).coerceIn(10.dp, 24.dp)
        val compact = maxHeight < 120.dp
        // Leave space for the play target and title even on split-screen dashboards.
        val artwork = minOf(
            maxWidth * if (expanded) 0.4f else 0.374f,
            maxHeight * if (expanded) 1.08f else 0.84f,
            maxWidth - end - if (expanded) 240.dp else 184.dp,
        ).coerceAtLeast(64.dp)
        val width = maxWidth - artwork - end
        val playSize = minOf(maxHeight * 0.4f, maxWidth * if (expanded) 0.105f else 0.19f)
            .coerceIn(68.dp, 84.dp)
        val openLabel = stringResource(R.string.idle_music_open)
        Row(
            Modifier.fillMaxSize().padding(end = end),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VinylArtwork(
                expanded,
                Modifier.width(artwork).fillMaxHeight().testTag("idle-vinyl").then(
                    if (canOpen) Modifier.semantics { contentDescription = openLabel }
                        .pressClickable(pressedScale = 0.98f, onClick = onOpenPlayer)
                    else Modifier,
                ),
            )
            if (selected == null || sources.isEmpty()) {
                Text(
                    stringResource(R.string.media_no_player),
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    color = titleInk, fontWeight = FontWeight.SemiBold,
                    fontSize = if (expanded) 26.sp else 18.sp, lineHeight = 1.2.em,
                )
                return@Row
            }
            val showSources = expanded && !inputLocked
            Column(
                Modifier.weight(1f).then(
                    if (showSources) Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)
                    else Modifier,
                ),
                verticalArrangement = Arrangement.spacedBy(sectionGap),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val titleWidth = width - playSize - 8.dp
                    val titleSize = (titleWidth.value * if (selected.label.length > 10) 0.155f else 0.19f)
                        .coerceIn(18f, if (expanded) 38f else 28f)
                    Column(
                        Modifier.weight(1f).heightIn(min = 64.dp)
                            .then(if (canOpen) Modifier.pressClickable(onClick = onOpenPlayer) else Modifier)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Text(
                            stringResource(if (lastUsed) R.string.idle_music_last_used else R.string.idle_music_selected),
                            fontWeight = FontWeight.Medium, color = if (day) Color(0xFF7D324E) else Color(0xFFFFCED9),
                            fontSize = cappedSp(if (expanded) 17f else 15f, maxScale = 1.3f),
                            lineHeight = 1.16.em, maxLines = if (compact) 1 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            selected.label, fontWeight = FontWeight.Bold, color = titleInk,
                            fontSize = cappedSp(titleSize, maxScale = 1.3f), lineHeight = 1.12.em,
                            letterSpacing = (-0.02).em, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        Modifier.size(playSize).testTag("idle-play")
                            .pressClickable(haptic = RideHaptic.ToggleOn, onClick = onPlay)
                            .background(if (day) titleInk else Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow, stringResource(R.string.play),
                            Modifier.size(playSize * 0.64f), tint = if (day) Color.White else Color(0xFF1A1A2A),
                        )
                    }
                }
                if (showSources) MusicSources(sources, selected, width, onSelect, onOpenApp)
            }
        }
    }
}

@Composable
private fun MusicSources(
    sources: List<MusicApp>,
    selected: MusicApp,
    width: Dp,
    onSelect: (MusicApp) -> Unit,
    onOpenApp: (MusicApp) -> Unit,
) {
    val day = LocalDeckPalette.current.isDay
    val ink = if (day) Color(0xFF291B36) else Color.White
    val gap = 8.dp
    val itemWidth = when (sources.size) {
        1 -> width
        2 -> (width - gap) / 2
        // Show a slice of the next button to make horizontal scrolling discoverable.
        else -> ((width - gap * 2) / 2.2f).coerceAtMost(220.dp)
    }.coerceAtLeast(152.dp).coerceAtMost(width.coerceAtLeast(64.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = .18f)))
        if (sources.size > 1) {
            Text(
                stringResource(R.string.idle_music_sources), color = if (day) Color(0xFF56445C) else Color(0xFFDBDBEE),
                fontSize = 16.sp, lineHeight = 1.2.em, fontWeight = FontWeight.Medium,
            )
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth().testTag("idle-sources"),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(sources, key = { it.packageName }) { source ->
                val single = sources.size == 1
                val active = !single && source.packageName == selected.packageName
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.width(itemWidth).heightIn(min = 68.dp)
                        .testTag("idle-source-${source.packageName}")
                        .pressClickable(selected = if (single) null else active, haptic = RideHaptic.Select) {
                            if (single) onOpenApp(source) else onSelect(source)
                        }
                        .background(ink.copy(alpha = if (active) 0.13f else 0.055f), shape)
                        .border(1.dp, ink.copy(alpha = if (active) 0.45f else 0.13f), shape)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MusicSourceIcon(source.packageName)
                    Text(
                        if (single) stringResource(R.string.idle_music_launch) else source.label,
                        color = ink, fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp, lineHeight = 1.16.em,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicSourceIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, context, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
            }.getOrNull()
        }
    }
    val image = icon
    if (image != null) {
        Image(image, contentDescription = null, modifier = Modifier.size(32.dp))
    } else {
        Icon(Icons.Rounded.MusicNote, null, Modifier.size(32.dp), tint = LocalDeckPalette.current.text)
    }
}
