package com.ridedeck.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import com.ridedeck.app.data.LiveTripStats
import com.ridedeck.app.util.Units
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import com.ridedeck.app.data.GaugeScale
import com.ridedeck.app.data.SpeedSmoother
import com.ridedeck.app.data.MapFallback
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import java.util.Locale
import com.ridedeck.app.data.SpeedLimitMath
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ridedeck.app.GpsUi
import com.ridedeck.app.R

/** Return false from [frame] to stop requesting frames once the readout is at rest. */
private suspend fun speedFrames(lowPower: Boolean, frame: (Double) -> Boolean) {
    val minFrameNs = if (lowPower) 66_000_000L else 0L
    var last = 0L
    var running = true
    while (running) {
        withFrameNanos { now ->
            if (last != 0L && now - last < minFrameNs) return@withFrameNanos
            val dt = if (last == 0L) 0.0 else (now - last) / 1_000_000_000.0
            last = now
            running = frame(dt)
        }
    }
}

/** For a chip fed by discrete filtered km/h readings. Only request frames during a transition. */
@Composable
internal fun rememberSpeedDigit(shown: Int?, lowPower: Boolean = false, fixIntervalMs: Int? = null): Int? {
    if (shown == null || shown < 0) return null
    val smoother = remember { SpeedSmoother() }
    var digit by remember { mutableIntStateOf(shown) }
    LaunchedEffect(shown, lowPower) {
        val target = shown.toDouble()
        smoother.step(target, 0.0, fixIntervalMs)
        digit = smoother.digit()
        if (smoother.value == target) return@LaunchedEffect
        speedFrames(lowPower) { dt ->
            smoother.step(target, dt, fixIntervalMs)
            digit = smoother.digit()
            smoother.value != target
        }
    }
    return digit
}

@Composable
fun SpeedCard(
    gps: GpsUi,
    limit: Int?,
    modifier: Modifier = Modifier,
    /** Without location permission the card says so instead of waiting for a fix that cannot come. */
    locationGranted: Boolean = true,
    onGrantLocation: () -> Unit = {},
    onSos: (() -> Unit)? = null,
    /** Full-scale of the gauge, km/h; depends on the vehicle. */
    maxKmh: Float = 240f,
    /** The smoothed speed to draw this frame, km/h; the raw fix is only used for the limit colour. */
    speedProvider: () -> Double? = { gps.speedKmh.toDouble() },
    /** Hot or low battery: the dial updates at about 15 frames a second instead of every frame. */
    lowPower: Boolean = false,
    tracking: Boolean = false,
    recording: Boolean = false,
    recordTrips: Boolean = true,
    permissionLabel: String? = null,
    mapFallback: MapFallback? = null,
    onClick: () -> Unit = {},
    liveTrip: LiveTripStats? = null,
) {
    // Poll the provider even at rest so a stale fix disappears as soon as its hold expires.
    val smoother = remember { SpeedSmoother() }
    var fraction by remember { mutableFloatStateOf(0f) }
    var digit by remember { mutableIntStateOf(0) }
    // No usable speed (no fix, or the fixes stopped): show "--" and a message, never a made-up 0.
    var unknown by remember { mutableStateOf(true) }
    var hadSpeed by remember { mutableStateOf(false) }
    val currentGps by rememberUpdatedState(gps)
    val currentProvider by rememberUpdatedState(speedProvider)
    LaunchedEffect(maxKmh, lowPower) {
        speedFrames(lowPower) { dt ->
            val shown = if (currentGps.hasFix) currentProvider() else null
            val displayed = smoother.update(shown, dt, currentGps.fixIntervalMs)
            fraction = if (displayed == null) 0f else (displayed / maxKmh).toFloat().coerceIn(0f, 1f)
            digit = smoother.digit()
            if (displayed != null) hadSpeed = true
            unknown = displayed == null
            true
        }
    }
    val palette = LocalDeckPalette.current
    val shape = RoundedCornerShape(28.dp)
    val surface = if (palette.isDay) listOf(palette.card, palette.cardHigh)
        else listOf(Color(0xFF202E48), Color(0xFF131C2B), Color(0xFF10151E))
    val track = if (palette.isDay) listOf(Color(0xFFB0C2D8), Color(0xFF91A5BE))
        else listOf(Color(0xFF647692), Color(0xFF34435B))
    val miles = Units.miles
    val labels = remember(maxKmh, miles) { GaugeScale.labels(maxKmh, miles) }
    val textMeasurer = rememberTextMeasurer()
    val labelSize = cappedSp(13f)
    val tickColor = if (palette.isDay) palette.muted else Color(0xFFCFDCEF)
    val labelLayouts = remember(labels, labelSize, tickColor, textMeasurer) {
        labels.map { textMeasurer.measure(it.text, TextStyle(fontSize = labelSize, color = tickColor, fontWeight = FontWeight.Medium)) }
    }
    var showDebug by remember { mutableStateOf(false) }
    // Over-limit is spoken as a state and shown as a small label beside the unit, never colour alone.
    val over = !unknown && SpeedLimitMath.isOver(gps.speedKmh, limit)
    val overLabel = stringResource(R.string.speed_over_label)
    val overState = stringResource(R.string.speed_over_state)
    val status = when {
        recording -> R.string.panel_recording
        tracking && !recordTrips -> R.string.panel_tracking_only
        tracking -> R.string.panel_tracking
        else -> null
    }
    val tripsAction = stringResource(R.string.speed_trips_action)
    BoxWithConstraints(
        modifier = modifier.clip(shape).background(Brush.verticalGradient(surface)).border(1.dp, palette.border, shape)
            .semantics { if (over) stateDescription = overState }
            .clickable(onClickLabel = tripsAction, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val needsPill = !gps.hasFix && !locationGranted && mapFallback == null
        val locationLabel = when {
            gps.hasFix -> R.string.location_ready
            mapFallback?.cached == true -> R.string.location_recent
            mapFallback != null -> R.string.location_ready
            needsPill -> R.string.speed_location_needed
            hadSpeed -> R.string.gps_lost
            else -> R.string.gps_waiting
        }
        val compact = maxHeight < 320.dp || maxWidth < 270.dp
        val askPermission = needsPill && !gps.inputLocked
        val stats = liveTrip?.takeIf { recording && recordTrips && !askPermission }
        val hasControls = onSos != null || limit != null && !needsPill
        // The safety controls keep their bottom positions even when the trip starts or ends.
        val stackStats = stats != null && hasControls && maxWidth < 440.dp && maxHeight >= 300.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (compact) 8.dp else 14.dp,
            vertical = if (compact) 5.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // Only the top 240 degrees are drawn. Fit that visible part, not the full circle.
                val diameter = minOf(maxWidth * 0.97f, maxHeight * 1.16f)
                val centreY = maxHeight / 2 + diameter * 0.10f
                val numbered = diameter >= 230.dp
                val fullDial = diameter >= 165.dp
                if (fullDial) Canvas(Modifier.fillMaxSize()) {
                    val d = diameter.toPx()
                    val centre = Offset(size.width / 2, centreY.toPx())
                    val stroke = d * 0.067f
                    val radius = (d - stroke) / 2
                    val arcSize = Size(radius * 2, radius * 2)
                    val topLeft = Offset(centre.x - radius, centre.y - radius)
                    val arcStroke = Stroke(stroke, cap = StrokeCap.Round)
                    drawArc(Brush.verticalGradient(track), 150f, 240f, false, topLeft, arcSize, style = arcStroke)
                    if (fraction > 0.004f) {
                        val blue = if (palette.isDay) DeckColors.RouteBlue else Color(0xFF569FFF)
                        val warm = warningColor(palette)
                        val progressColor = when {
                            fraction < 0.4f -> blue
                            fraction < 0.65f -> lerp(blue, warm, (fraction - 0.4f) / 0.25f)
                            else -> lerp(warm, dangerColor(palette), ((fraction - 0.65f) / 0.25f).coerceAtMost(1f))
                        }
                        drawArc(progressColor, 150f, 240f * fraction, false, topLeft, arcSize, style = arcStroke)
                    }
                    fun at(f: Float, r: Float): Offset {
                        val a = Math.toRadians(150.0 + 240.0 * f)
                        return Offset(centre.x + d * r * Math.cos(a).toFloat(), centre.y + d * r * Math.sin(a).toFloat())
                    }
                    labels.forEachIndexed { index, label ->
                        val f = label.fraction
                        drawLine(tickColor, at(f, 0.418f), at(f, 0.384f), d * 0.008f, StrokeCap.Round)
                        val next = labels.getOrNull(index + 1)
                        if (next != null) for (i in 1..3) {
                            val minor = f + (next.fraction - f) * i / 4
                            val middle = i == 2
                            drawLine(tickColor.copy(alpha = if (middle) 0.76f else 0.46f),
                                at(minor, 0.418f), at(minor, if (middle) 0.393f else 0.406f),
                                d * 0.005f, StrokeCap.Round)
                        }
                        if (numbered) {
                            val layout = labelLayouts[index]
                            val point = at(f, 0.332f)
                            drawText(layout, topLeft = Offset(point.x - layout.size.width / 2f, point.y - layout.size.height / 2f))
                        }
                    }
                }
                val speedText = if (unknown) "--" else Units.speed(digit).toString()
                val top = if (fullDial) centreY - diameter * (if (numbered) 0.27f else 0.32f) else 0.dp
                val height = minOf(diameter * 0.38f, maxHeight - top - if (showDebug) 76.dp else 54.dp)
                    .coerceAtLeast(30.dp)
                Column(Modifier.fillMaxWidth().padding(top = top), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(height).width(if (numbered) diameter * 0.52f else diameter * 0.62f),
                        contentAlignment = Alignment.Center) {
                        Text(
                            speedText, autoSize = TextAutoSize.StepBased(cappedSp(24f), cappedSp(126f)),
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                            color = when {
                                unknown -> palette.muted
                                over -> dangerColor(palette)
                                else -> palette.text
                            },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (miles) R.string.speed_unit_mph else R.string.speed_unit),
                            fontSize = cappedSp(if (diameter >= 260.dp) 20f else 16f),
                            color = tickColor, fontWeight = FontWeight.Medium, maxLines = 1)
                        if (over) Text(overLabel, fontSize = cappedSp(14f), fontWeight = FontWeight.Bold,
                            color = dangerColor(palette), maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                    }
                    if (unknown) {
                        Text(stringResource(locationLabel),
                            color = if (locationLabel == R.string.location_ready) palette.muted else warningColor(palette),
                            fontSize = cappedSp(14f), lineHeight = cappedSp(17f), maxLines = 2,
                            textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    } else {
                        GpsInfo(gps, showDebug, { if (!gps.inputLocked) showDebug = !showDebug },
                            Modifier.padding(top = if (diameter >= 260.dp && !showDebug) 6.dp else 0.dp))
                    }
                }
            }
            if (stackStats && stats != null) TripValues(stats, Modifier.fillMaxWidth().padding(bottom = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (onSos != null) SosButton(onSos)
                when {
                    askPermission -> PillButton(permissionLabel ?: stringResource(R.string.panel_allow), DeckColors.Blue,
                        onGrantLocation, Modifier.weight(1f), minHeight = 64.dp, fontSize = cappedSp(18f),
                        horizontalPadding = 12.dp)
                    stackStats -> Text(stringResource(R.string.panel_recording), color = successColor(palette),
                        fontSize = cappedSp(14f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f))
                    stats != null -> TripValues(stats, Modifier.weight(1f), showRecording = true)
                    else -> TripsRow(status, Modifier.weight(1f))
                }
                if (limit != null && !needsPill) SpeedLimitSign(limit, size = 64.dp)
            }
        }
    }
}

/** The entire card is already a single history action, including this visual affordance. */
@Composable
private fun TripsRow(status: Int?, modifier: Modifier) {
    val palette = LocalDeckPalette.current
    BoxWithConstraints(modifier.heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp))
        .background(palette.text.copy(alpha = 0.065f)), contentAlignment = Alignment.Center) {
        val showIcon = maxWidth >= 200.dp
        val showArrow = maxWidth >= 140.dp
        Row(Modifier.fillMaxWidth().padding(horizontal = if (showIcon) 16.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showIcon) Icon(Icons.Rounded.Route, null,
                tint = if (palette.isDay) DeckColors.RouteBlue else Color(0xFF8DC5FF), modifier = Modifier.size(30.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.panel_trips),
                    autoSize = TextAutoSize.StepBased(cappedSp(12f), cappedSp(19f)),
                    fontWeight = FontWeight.SemiBold, color = palette.text, maxLines = 1)
                if (status != null) Text(stringResource(status), fontSize = cappedSp(13f), lineHeight = cappedSp(16f),
                    color = successColor(palette), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (showArrow) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = palette.muted)
        }
    }
}

@Composable
private fun TripValues(stats: LiveTripStats, modifier: Modifier, showRecording: Boolean = false) {
    val palette = LocalDeckPalette.current
    val miles = Units.miles
    val distance = stats.distanceM / if (miles) 1609.344 else 1000.0
    val distanceUnit = stringResource(if (miles) R.string.unit_mi else R.string.unit_km)
    val speedUnit = stringResource(if (miles) R.string.speed_unit_mph else R.string.speed_unit)
    val seconds = stats.elapsedMs.coerceAtLeast(0L) / 1000L
    val minutes = seconds / 60
    val duration = when {
        minutes == 0L -> stringResource(R.string.panel_seconds, seconds.toInt())
        minutes < 60 -> "$minutes ${stringResource(R.string.unit_minute)}"
        else -> "%d:%02d".format(minutes / 60, minutes % 60)
    }
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(palette.text.copy(alpha = 0.065f))
        .testTag("panel-live-trip").padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (showRecording) Text(stringResource(R.string.panel_recording), fontSize = cappedSp(12f),
            lineHeight = cappedSp(14f), fontWeight = FontWeight.SemiBold, color = successColor(palette), maxLines = 1)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            TripMetric(R.string.stat_distance, "%.1f".format(distance) + " " + distanceUnit, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(36.dp).background(palette.border))
            TripMetric(R.string.panel_duration, duration, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(36.dp).background(palette.border))
            TripMetric(R.string.panel_avg_speed, "${Units.speed(stats.avgKmh)} $speedUnit", Modifier.weight(1f))
        }
    }
}

@Composable
private fun TripMetric(label: Int, value: String, modifier: Modifier) {
    val palette = LocalDeckPalette.current
    Column(modifier.padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(label), color = palette.muted, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(cappedSp(9f), cappedSp(14f)))
        Text(buildAnnotatedString {
            append(value.substringBefore(' '))
            if (' ' in value) withStyle(SpanStyle(fontSize = 0.7.em, fontWeight = FontWeight.Medium)) {
                append(" " + value.substringAfter(' '))
            }
        }, color = palette.text, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(cappedSp(10f), cappedSp(20f)))
    }
}

/** How good the GPS fix is: the accuracy radius turned into a word and a colour. */
@Composable
private fun GpsInfo(gps: GpsUi, showDebug: Boolean, onToggleDebug: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalDeckPalette.current
    val muted = palette.muted
    val (label, color) = when {
        gps.accuracyM == null -> R.string.gps_fair to warningColor(palette)
        gps.accuracyM <= GPS_GOOD_M -> R.string.gps_good to successColor(palette)
        gps.accuracyM <= GPS_FAIR_M -> R.string.gps_fair to warningColor(palette)
        else -> R.string.gps_poor to dangerColor(palette)
    }
    val toggle by rememberUpdatedState(onToggleDebug)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        // A long press on the dot shows the hidden GPS timing line (fix age, interval, the chip's speed error).
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { toggle() }) },
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Text(stringResource(label), fontSize = cappedSp(14f), fontWeight = FontWeight.Medium, color = muted, maxLines = 1)
        }
    }
    if (showDebug) {
        Text(
            stringResource(
                R.string.gps_debug_fmt,
                gps.fixAgeMs?.toString() ?: "?",
                gps.fixIntervalMs?.let { String.format(Locale.US, "%.2f", it / 1000.0) } ?: "?",
                gps.speedAccuracyMps?.let { String.format(Locale.US, "%.1f", it) } ?: "?",
            ),
            fontSize = cappedSp(13f), color = muted, maxLines = 1, modifier = Modifier.padding(top = 4.dp),
        )
    }
    }
}

private const val GPS_GOOD_M = 10
private const val GPS_FAIR_M = 30
