package com.ridedeck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridedeck.app.R
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.NavigationTermination

internal data class MusicTurn(val type: Int, val distanceM: Int, val instruction: String)

internal fun NavUi.musicTurn(): MusicTurn? {
    // Match the map's final 500 m approach. Do not repeat stale guidance or straight/arrival markers.
    if (!turnByTurn || arrived || rerouting || guidanceDegraded || termination != NavigationTermination.NONE ||
        distToNextM !in 1..500
    ) return null
    val current = route ?: return null
    val active = current.maneuvers.getOrNull(maneuverIndex) ?: return null
    if (active.isStop || active.beginIndex !in current.shape.indices) return null
    when (active.type) {
        in 9..16, in 18..21, in 23..27, 37, 38 -> Unit
        else -> return null
    }
    val short = active.alert.ifBlank { active.instruction }.ifBlank { active.verbal }.trim().trimEnd('.')
    return if (short.isBlank()) null else MusicTurn(active.type, distToNextM, short)
}

@Composable
internal fun MusicStatus(
    playing: Boolean,
    turn: MusicTurn?,
    accent: Color,
    selected: Boolean,
    onTogglePodcast: (() -> Unit)?,
) {
    val palette = LocalDeckPalette.current
    val blue = if (palette.isDay) Color(0xFF064797) else Color(0xFFA1D6FF)
    Box(Modifier.fillMaxWidth().height(64.dp)) {
        Row(
            Modifier.fillMaxWidth().align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (turn != null) {
                Icon(maneuverIcon(turn.type), null, Modifier.size(32.dp), tint = blue)
                Text(
                    formatDistance(turn.distanceM), color = blue, fontSize = cappedSp(21f),
                    maxLines = 1, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.size(4.dp).clip(CircleShape).background(palette.muted))
                Text(
                    turn.instruction, color = palette.text, fontSize = cappedSp(18f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                )
            } else {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(23.dp), tint = accent)
                Text(
                    stringResource(if (playing) R.string.music_now_playing else R.string.music_paused),
                    modifier = Modifier.weight(1f), color = palette.textSecondary, fontSize = cappedSp(17f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                )
                if (onTogglePodcast != null) {
                    val ink = if (selected) palette.onStrong else palette.text
                    Column(
                        Modifier.pressClickable(selected = selected, role = Role.Switch, onClick = onTogglePodcast)
                            .size(80.dp, 64.dp).clip(CircleShape)
                            .background(if (selected) accent else Color.Transparent),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Podcasts, stringResource(R.string.music_podcast_mode),
                            Modifier.size(24.dp), tint = ink,
                        )
                        Text(
                            stringResource(R.string.music_podcast), color = ink, fontSize = cappedSp(12f),
                            maxLines = 1, modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
        val line = if (turn == null) palette.text else blue
        Spacer(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp)
                .background(Brush.horizontalGradient(listOf(line.copy(alpha = 0.3f), line.copy(alpha = 0.09f)))),
        )
    }
}
