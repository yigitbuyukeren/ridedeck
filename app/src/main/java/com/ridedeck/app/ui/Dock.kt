package com.ridedeck.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.ui.res.stringResource
import com.ridedeck.app.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ridedeck.app.data.BatteryState

/** Which dock tile belongs to the screen that is open; it gets a light ring. */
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
    extra: @Composable () -> Unit = {},
) {
    // The column down the left side of the landscape dashboard.
    BoxWithConstraints(modifier = Modifier.fillMaxHeight().width(96.dp).padding(vertical = 8.dp).testTag("dock")) {
        // Tiles take whatever height the status block leaves, up to a driving-sized 76dp (never below the 64dp target).
        val gap = 8.dp
        val count = if (driving) 3 else 4
        val tile = ((maxHeight - STATUS_HEIGHT - gap * count) / count).coerceIn(64.dp, 76.dp)
        Column(modifier = Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Driving-sized 64 dp targets are never shrunk; when a short screen cannot hold all four,
            // the rail scrolls while the status block stays pinned and readable.
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(gap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DockTile(Icons.Rounded.Navigation, DeckColors.Blue, tile, onNavigation, active == DockTab.NAV, label = stringResource(R.string.nav_title))
                if (!driving) extra()
                DockTile(Icons.Rounded.MusicNote, DeckColors.Red, tile, onMusic, active == DockTab.MUSIC, label = stringResource(R.string.dock_music))
                DockTile(Icons.Rounded.Call, Color(0xFF34C759), tile, onPhone, active == DockTab.PHONE, label = stringResource(R.string.perm_phone))
                if (!driving) DockTile(Icons.Rounded.Settings, DeckColors.Gray, tile, onSettings, active == DockTab.SETTINGS, label = stringResource(R.string.apps_settings))
            }
            DockStatus(battery)
        }
    }
}

/** Height of the clock, battery and temperature block under the tiles. */
private val STATUS_HEIGHT = 92.dp

@Composable
private fun DockTile(
    icon: ImageVector, color: Color, tile: Dp, onClick: () -> Unit, active: Boolean = false,
    label: String,
) {
    val palette = LocalDeckPalette.current
    val ring by animateColorAsState(
        if (active) palette.text else Color.Transparent,
        tween(if (LocalReduceMotion.current) 0 else 150), label = "dockRing",
    )
    Box(
        modifier = Modifier
            // Every tile is a selectable tab: role and selected state live on the same node as its click.
            .pressClickable(
                haptic = RideHaptic.Select,
                role = Role.Tab,
                selected = active,
                onClick = onClick,
            )
            .size(tile)
            .clip(RoundedCornerShape(18.dp))
            .border(3.dp, ring, RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.28f), color))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription = label, tint = Color.White,
            modifier = Modifier.size(tile * 0.55f),
        )
    }
}
