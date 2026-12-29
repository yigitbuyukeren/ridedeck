package com.ridedeck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ridedeck.app.R
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.hasFreshFix
import java.util.Locale

internal enum class MapPointAction { IGNORE, CONFIRM, ADD_STOP, PREVIEW }

internal fun mapPointAction(ui: NavUi, locked: Boolean, addingStop: Boolean): MapPointAction = when {
    locked || ui.arrived || ui.rerouting || ui.approximateGuidance -> MapPointAction.IGNORE
    ui.navigating -> MapPointAction.CONFIRM
    addingStop && ui.route != null -> MapPointAction.ADD_STOP
    else -> MapPointAction.PREVIEW
}

internal enum class MapLocationIssue { PERMISSION, GPS_OFF, WAITING }

internal fun LocationState.mapLocationIssue(nowMs: Long, elapsedMs: Long): MapLocationIssue? = when {
    locationPermissionGranted == false -> MapLocationIssue.PERMISSION
    gpsProviderEnabled == false -> MapLocationIssue.GPS_OFF
    !hasFreshFix(nowMs, elapsedMs) -> MapLocationIssue.WAITING
    else -> null
}

@Composable
internal fun MapPointDialog(
    point: GeoPoint,
    onReplace: () -> Unit,
    onAddStop: () -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().background(DeckColors.PanelHigh, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState()).padding(16.dp).testTag("map-point-dialog"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.map_confirm_point), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("%.5f, %.5f".format(Locale.ROOT, point.lat, point.lon), color = DeckColors.Gray)
            PillButton(stringResource(R.string.map_replace_destination), DeckColors.Blue, onReplace, Modifier.fillMaxWidth(), minHeight = 64.dp)
            PillButton(stringResource(R.string.add_stop), DeckColors.Green, onAddStop, Modifier.fillMaxWidth(), minHeight = 64.dp)
            PillButton(stringResource(R.string.stop_confirm_cancel), Color.Black, onCancel, Modifier.fillMaxWidth(), minHeight = 64.dp)
        }
    }
}

@Composable
internal fun MapLocationNotice(
    issue: MapLocationIssue,
    locked: Boolean,
    onGrantLocation: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(Color(0xF0101114), RoundedCornerShape(16.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val message = when (issue) {
            MapLocationIssue.PERMISSION -> R.string.map_location_permission
            MapLocationIssue.GPS_OFF -> R.string.map_location_disabled
            MapLocationIssue.WAITING -> R.string.map_location_waiting
        }
        Text(
            stringResource(message), color = DeckColors.Orange, fontSize = 15.sp,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (!locked && issue != MapLocationIssue.WAITING) {
            val permission = issue == MapLocationIssue.PERMISSION
            PillButton(
                stringResource(if (permission) R.string.action_allow else R.string.map_location_settings),
                DeckColors.Blue, if (permission) onGrantLocation else onOpenSettings,
                Modifier.fillMaxWidth(), minHeight = 64.dp, horizontalPadding = 10.dp, fontSize = 16.sp,
            )
        }
    }
}
