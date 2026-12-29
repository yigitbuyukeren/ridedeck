package com.ridedeck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridedeck.app.R
import com.ridedeck.app.data.LiveTripStats
import com.ridedeck.app.data.RidePhase
import com.ridedeck.app.data.RideSessionState
import com.ridedeck.app.util.Units

internal val DeckPalette.tripSurface: Color get() = if (isDay) card else Color(0xFF18263B)
internal val DeckPalette.tripAccent: Color get() = if (isDay) Color(0xFF11599B) else Color(0xFFA0D4FF)

@Composable
internal fun TripToolbar(
    ride: RideSessionState,
    history: TripHistoryState,
    inputLocked: Boolean,
    storageError: Boolean,
    onSos: (() -> Unit)?,
    onClose: () -> Unit,
    onToggle: () -> Unit,
    onDeleteAll: (() -> Unit)?,
) {
    val palette = LocalDeckPalette.current
    val action: @Composable (Modifier) -> Unit = { modifier ->
        if (ride.running || !inputLocked) {
            val label = when {
                !history.recordingAllowed && ride.running -> R.string.trips_gps_stop
                !history.recordingAllowed -> R.string.trips_gps_start
                ride.running -> R.string.ride_stop
                else -> R.string.ride_start
            }
            PillButton(stringResource(label), if (ride.running) DeckColors.Red else DeckColors.Green,
                onToggle, modifier, horizontalPadding = 12.dp, minHeight = 64.dp, fontSize = cappedSp(18f))
        }
    }
    val status: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.Center) {
            if (ride.phase != RidePhase.IDLE) {
                val phase = when (ride.phase) {
                    RidePhase.STARTING -> R.string.ride_starting
                    RidePhase.STOPPING -> R.string.trips_gps_stopping
                    else -> R.string.trips_gps_active
                }
                Text(stringResource(phase), color = palette.textSecondary, fontSize = cappedSp(14f))
            }
            if (!storageError) {
                val label = when {
                    history.recording -> R.string.trip_recording
                    history.recordingAllowed -> R.string.trips_history_on
                    else -> R.string.trips_history_off
                }
                Text(stringResource(label), color = if (history.recording) successColor(palette) else palette.text,
                    fontWeight = FontWeight.Medium, fontSize = cappedSp(15f))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 692.dp
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.travel_title), Modifier.weight(1f),
                    fontSize = cappedSp(if (compact) 22f else 28f), color = palette.text,
                    fontWeight = FontWeight.Bold, overflow = TextOverflow.Ellipsis, maxLines = 1)
                if (!compact) {
                    status(Modifier.weight(1f))
                    action(Modifier.widthIn(max = 210.dp))
                }
                if (inputLocked && onSos != null) SosButton(onSos)
                if (onDeleteAll != null) {
                    Box(Modifier.size(64.dp).clip(CircleShape).hapticClickable(onClick = onDeleteAll),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.data_trips_delete_all),
                            Modifier.size(27.dp), tint = palette.textSecondary)
                    }
                }
                Box(Modifier.size(64.dp).clip(CircleShape).background(palette.cardHigh)
                    .hapticClickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.message_dismiss),
                        Modifier.size(30.dp), tint = palette.text)
                }
            }
            if (compact) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    action(Modifier.weight(1.15f))
                    status(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun FirstTripCard(onRules: () -> Unit) {
    val palette = LocalDeckPalette.current
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(palette.tripSurface).padding(22.dp)) {
        val wide = maxWidth >= 550.dp
        if (wide) {
            // An illustration only, never populated with a driver's location.
            Canvas(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.40f).height(200.dp)) {
                val start = Offset(size.width * .15f, size.height * .78f)
                val end = Offset(size.width * .83f, size.height * .2f)
                for (i in 1..6) drawCircle(palette.tripAccent.copy(alpha = .09f), size.minDimension * i / 10,
                    style = Stroke(1.dp.toPx()))
                val trail = Path().apply {
                    moveTo(start.x, start.y)
                    cubicTo(start.x, 0f, end.x, size.height, end.x, end.y)
                }
                drawPath(trail, palette.tripAccent, style = Stroke(4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))))
                drawCircle(successColor(palette), 9.dp.toPx(), start)
                drawCircle(palette.tripAccent, 12.dp.toPx(), end)
                drawCircle(palette.tripSurface, 5.dp.toPx(), end)
            }
        }
        Column(Modifier.fillMaxWidth(if (wide) .56f else 1f),
            verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Text(stringResource(R.string.trips_empty_title), fontSize = cappedSp(27f),
                fontWeight = FontWeight.Bold, color = palette.text)
            Text(stringResource(R.string.travel_empty), fontSize = cappedSp(18f),
                lineHeight = cappedSp(24f), color = palette.textSecondary)
            PillButton(stringResource(R.string.travel_rules), palette.cardHigh, onRules,
                textColor = palette.tripAccent, minHeight = 64.dp, fontSize = cappedSp(17f))
        }
    }
}

@Composable
internal fun DrivingTripSummary(live: LiveTripStats?) {
    val palette = LocalDeckPalette.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
            if (live != null) {
                TripMetrics(live.distanceM, live.elapsedMs, live.avgKmh, Modifier.fillMaxWidth()
                    .testTag("trip-live-summary").clip(RoundedCornerShape(24.dp)).background(palette.tripSurface)
                    .padding(horizontal = 14.dp, vertical = 30.dp))
            }
            Text(stringResource(R.string.trips_history_locked), color = palette.textSecondary, fontSize = cappedSp(17f))
        }
    }
}

@Composable
internal fun TripMetrics(distance: Double, duration: Long, average: Int, modifier: Modifier = Modifier) {
    val palette = LocalDeckPalette.current
    val context = LocalContext.current
    val unit = stringResource(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit)
    val seconds = (duration / 1000).coerceIn(0L, 2_000_000_000L).toInt()
    val metrics = listOf(
        R.string.stat_distance to formatDistance(distance.toInt()),
        R.string.travel_elapsed to if (seconds < 60) stringResource(R.string.panel_seconds, seconds) else formatDuration(context, seconds),
        R.string.travel_average to "${Units.speed(average)} $unit",
    )
    BoxWithConstraints(modifier) {
        val wide = maxWidth >= 514.dp
        val stack = maxWidth < 324.dp
        val content: @Composable (Modifier) -> Unit = { item ->
            metrics.forEach { (label, value) ->
                Column(item, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(label), color = palette.textSecondary, fontSize = cappedSp(if (wide) 17f else 13f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Text(value, color = palette.text, fontSize = cappedSp(if (wide) 38f else 19f), fontWeight = FontWeight.Bold)
                }
            }
        }
        if (stack) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content(Modifier.fillMaxWidth()) }
        else Row { content(Modifier.weight(1f)) }
    }
}
