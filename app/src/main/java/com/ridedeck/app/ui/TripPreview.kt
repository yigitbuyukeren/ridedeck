package com.ridedeck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ridedeck.app.R
import com.ridedeck.app.data.Trip
import com.ridedeck.app.data.TripTrace
import kotlin.math.cos
import kotlin.math.min

@Composable
internal fun TracePanel(
    trip: Trip,
    preview: (suspend (Long) -> TripTrace?)?,
    openMap: () -> Unit,
    modifier: Modifier,
) {
    val label = stringResource(R.string.trip_map_open)
    val palette = LocalDeckPalette.current
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(palette.tripSurface)
        .testTag("trip-preview").semantics { contentDescription = label }.hapticClickable(onClick = openMap)) {
        TraceThumbnail(trip.id, preview, Modifier.fillMaxSize(), large = true)
        Text(label, color = palette.tripAccent, fontSize = cappedSp(15f),
            modifier = Modifier.align(Alignment.TopEnd).padding(7.dp)
                .background(palette.tripSurface.copy(alpha = .9f), RoundedCornerShape(12.dp))
                .padding(horizontal = 9.dp, vertical = 5.dp))
    }
}

/** No network tile requests on scroll. Each keyed thumbnail is discarded when it leaves the list. */
@Composable
internal fun TraceThumbnail(
    id: Long,
    load: (suspend (Long) -> TripTrace?)?,
    modifier: Modifier,
    large: Boolean = false,
) = key(id) {
    val palette = LocalDeckPalette.current
    var loading by remember { mutableStateOf(load != null) }
    val trace by produceState<TripTrace?>(null, id) {
        value = load?.invoke(id)
        loading = false
    }
    val record = trace
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(palette.text.copy(alpha = .045f)),
        contentAlignment = Alignment.Center) {
        if (record?.start == null) {
            if (large) {
                Text(stringResource(if (loading) R.string.trip_map_loading else R.string.trip_map_empty),
                    color = palette.textSecondary, fontSize = cappedSp(15f))
            } else {
                Icon(Icons.Rounded.Route, null, tint = palette.muted, modifier = Modifier.size(25.dp))
            }
        } else {
            val geometry = remember(record) {
                val origin = record.start
                val scale = cos(Math.toRadians(origin.lat)).coerceAtLeast(.001)
                // Local tangent plane. Wrap longitude relative to the first point at the dateline.
                record.segments.map { segment ->
                    segment.map { point ->
                        Offset(((((point.lon - origin.lon + 540) % 360) - 180) * scale).toFloat(),
                            (origin.lat - point.lat).toFloat())
                    }
                }
            }
            val points = remember(geometry) { geometry.flatten() }
            if (points.isNotEmpty()) {
                val line = if (palette.isDay) Color(0xFF1260AE) else Color(0xFF75BDFF)
                val insets = if (large) PaddingValues(
                    start = 16.dp, top = 47.dp, end = 16.dp,
                    bottom = if (record.wasSimplified || record.gaps.isNotEmpty()) 34.dp else 15.dp,
                ) else PaddingValues(6.dp)
                Canvas(Modifier.fillMaxSize().padding(insets)) {
                    val x = points.minOf { it.x }
                    val y = points.minOf { it.y }
                    val w = points.maxOf { it.x } - x
                    val h = points.maxOf { it.y } - y
                    val scale = min(size.width / w.coerceAtLeast(.000001f), size.height / h.coerceAtLeast(.000001f))
                    fun project(p: Offset) = center + (p - Offset(x + w / 2, y + h / 2)) * scale
                    val stroke = if (large) 4.dp.toPx() else 2.dp.toPx()
                    val route = Path()
                    for (segment in geometry) {
                        segment.forEachIndexed { index, point ->
                            val at = project(point)
                            when {
                                segment.size == 1 -> drawCircle(line, stroke / 2, at)
                                index == 0 -> route.moveTo(at.x, at.y)
                                else -> route.lineTo(at.x, at.y)
                            }
                        }
                    }
                    drawPath(route, line, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawCircle(successColor(palette), stroke * 1.7f, project(points.first()))
                    drawCircle(palette.text, stroke * 1.85f, project(points.last()))
                    drawCircle(line, stroke, project(points.last()))
                }
            }
            if (large && (record.wasSimplified || record.gaps.isNotEmpty())) {
                val note = if (record.gaps.isNotEmpty()) stringResource(R.string.trip_map_gaps, record.gaps.size)
                    else stringResource(R.string.travel_preview_hint)
                Text(note, color = palette.textSecondary, fontSize = cappedSp(12f),
                    modifier = Modifier.align(Alignment.BottomStart).background(palette.tripSurface).padding(4.dp))
            }
        }
    }
}
