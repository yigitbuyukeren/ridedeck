package com.ridedeck.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Icon
import androidx.compose.ui.res.stringResource
import com.ridedeck.app.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ridedeck.app.data.BatteryState

/** The selected tile carries an explicit selected state and a solid fill. */
enum class DockTab { NONE, NAV, MUSIC, PHONE, SETTINGS }

@Composable
fun Dock(
    battery: BatteryState,
    onNavigation: () -> Unit,
    onMusic: () -> Unit,
    onPhone: () -> Unit,
    /** Short press on the Settings tile opens Settings directly. */
    onSettings: () -> Unit = {},
    active: DockTab = DockTab.NONE,
    driving: Boolean = false,
) {
    // The column down the left side of the landscape dashboard.
    BoxWithConstraints(modifier = Modifier.fillMaxHeight().width(96.dp).padding(vertical = 8.dp).testTag("dock")) {
        // Tiles take whatever height the status block leaves, up to a driving-sized 76dp (never below the 64dp target).
        val gap = 6.dp
        val count = if (driving) 3 else 4
        val tile = ((maxHeight - STATUS_HEIGHT - gap * count) / count).coerceIn(64.dp, 80.dp)
        Column(modifier = Modifier.fillMaxHeight().padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(22.dp)).background(LocalDeckPalette.current.card),
            horizontalAlignment = Alignment.CenterHorizontally) {
            // Driving-sized 64 dp targets are never shrunk; when a short screen cannot hold all four,
            // the rail scrolls while the status block stays pinned and readable.
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DockTile(Icons.Rounded.Navigation, tile, onNavigation, active == DockTab.NAV, label = stringResource(R.string.nav_title))
                DockTile(Icons.Rounded.MusicNote, tile, onMusic, active == DockTab.MUSIC, label = stringResource(R.string.dock_music))
                DockTile(Icons.Rounded.Call, tile, onPhone, active == DockTab.PHONE, label = stringResource(R.string.perm_phone))
                if (!driving) DockTile(Icons.Rounded.Settings, tile, onSettings, active == DockTab.SETTINGS, label = stringResource(R.string.apps_settings))
            }
            DockStatus(battery)
        }
    }
}

/** Height of the clock, battery and temperature block under the tiles. */
private val STATUS_HEIGHT = 92.dp

@Composable
private fun DockTile(
    icon: ImageVector, tile: Dp, onClick: () -> Unit, active: Boolean = false,
    label: String,
) {
    val palette = LocalDeckPalette.current
    val fill by animateColorAsState(if (active) DeckColors.RouteBlue else palette.cardHigh,
        tween(if (LocalReduceMotion.current) 0 else 150), label = "dockFill")
    val tint = if (active) Color.White else palette.text
    Box(
        modifier = Modifier
            // Every tile is a selectable tab: role and selected state live on the same node as its click.
            .pressClickable(
                haptic = RideHaptic.Select,
                role = Role.Tab,
                selected = active,
                onClick = onClick,
            )
            .size(width = 80.dp, height = tile)
            .clip(RoundedCornerShape(18.dp))
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(tile * 0.44f))
            Text(label, fontWeight = FontWeight.SemiBold, color = tint, fontSize = cappedSp(11.5f, 1.05f),
                lineHeight = cappedSp(15f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
