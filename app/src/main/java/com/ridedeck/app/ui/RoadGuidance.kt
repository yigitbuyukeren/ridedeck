package com.ridedeck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.ridedeck.app.R
import com.ridedeck.app.data.Lane
import com.ridedeck.app.data.Maneuver
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.RoadEvent
import com.ridedeck.app.data.RoadEventKind

/** Lanes further away than this say nothing the driver can act on yet. */
private const val LANES_WITHIN_M = 2_000

/** More names than this on one sign cannot be read at a glance. */
private const val SIGN_NAMES = 3

private val MotorwayGreen = Color(0xFF0B6B3A)
private val RoadBlue = Color(0xFF0B3C8C)
private val SignRed = Color(0xFFE30613)

/** "D400", "O-4", "E 90": a road number rather than a name. */
private val ROAD_NUMBER = Regex("""\p{Lu}{1,2}[- ]?\d{1,4}""")

private val ARRIVALS = 4..6
private const val ARRIVED_WITHIN_M = 100

/** The stop or destination the next arrival is about, until the driver is practically there. */
internal fun NavUi.arrivingAt(): String? =
    // On a fuel detour the stops belong to the leg after it; the next arrival is the station itself.
    (if (finalDestination != null) destination else stops.getOrNull(stopsPassed) ?: destination)?.name?.takeIf { distToNextM > ARRIVED_WITHIN_M }

/** What the turn card says besides the arrow: road numbers as plates, and the name to look for. */
internal data class TurnLabel(val plates: List<String>, val text: String?, val motorway: Boolean)

/**
 * The arrow already says which way to go, so the card names the road the driver is looking for: the sign at the
 * junction when it is mapped, else the road itself. The full sentence stays where the arrow is not enough
 * (setting off, roundabouts, merging left or right, ferries, arriving) or the road has no name. [arrivingAt] is the place an arrival
 * leads to while it is still ahead: "You have arrived" with a kilometre to go is simply wrong.
 */
internal fun turnLabel(m: Maneuver, arrivingAt: String? = null): TurnLabel {
    if (m.type in ARRIVALS && !arrivingAt.isNullOrBlank()) return TurnLabel(emptyList(), arrivingAt, false)
    m.sign?.let { sign -> return TurnLabel(sign.plates, sign.toward.take(SIGN_NAMES).joinToString(", ").ifEmpty { null }, motorway = sign.plates.none { it.startsWith("D") }) }
    val sentence = m.instruction.trimEnd('.')
    if (m.type !in 7..25 && m.type != 27) return TurnLabel(emptyList(), sentence, false)
    val (numbers, names) = m.streetNames.partition { ROAD_NUMBER.matches(it) }
    if (numbers.isEmpty() && names.isEmpty()) return TurnLabel(emptyList(), sentence, false)
    val number = numbers.firstOrNull()
    return TurnLabel(listOfNotNull(number), names.firstOrNull(), motorway = number != null && number[0] in "OE")
}

/** Distance, road number and road name of the next turn; the map and the dashboard show the same block. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TurnHeadline(
    maneuver: Maneuver,
    distanceM: Int,
    distanceSize: TextUnit,
    textSize: TextUnit,
    modifier: Modifier = Modifier,
    arrivingAt: String? = null,
) {
    val label = turnLabel(maneuver, arrivingAt)
    val instruction = if (maneuver.type in ARRIVALS && arrivingAt != null) arrivingAt else maneuver.instruction.trimEnd('.')
    // A screen reader gets the whole sentence, whichever short form is on screen.
    val spoken = Modifier.clearAndSetSemantics { contentDescription = instruction }
    Column(modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            val distance = formatDistance(distanceM)
            val unitAt = distance.lastIndexOf(' ')
            Text(
                buildAnnotatedString {
                    if (unitAt < 0) append(distance) else {
                        append(distance.substring(0, unitAt))
                        withStyle(SpanStyle(fontSize = distanceSize * 0.65f, fontWeight = FontWeight.SemiBold)) {
                            append(distance.substring(unitAt))
                        }
                    }
                },
                fontSize = distanceSize, lineHeight = distanceSize * 1.1f,
                fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
            )
            if (label.plates.isNotEmpty()) Row(
                if (label.text == null) spoken else Modifier.clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) { label.plates.forEach { RoadPlate(it, if (label.motorway) MotorwayGreen else RoadBlue, cappedSp(textSize.value, 1.3f)) } }
        }
        if (label.text != null) Text(
            label.text, fontSize = textSize, lineHeight = textSize * 1.2f, fontWeight = FontWeight.SemiBold, color = Color.White,
            // A sentence is read in full (the card scrolls); a road name is only matched against a sign.
            maxLines = if (label.text == instruction) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            modifier = if (label.text == instruction) Modifier else spoken,
        )
    }
}

@Composable
private fun RoadPlate(text: String, color: Color, fontSize: TextUnit) {
    Text(
        text, fontSize = fontSize, lineHeight = fontSize * 1.2f, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(color)
            .border(1.5.dp, Color.White, RoundedCornerShape(5.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

private fun laneIcon(direction: Int): ImageVector = when (direction) {
    Lane.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    Lane.LEFT -> Icons.Rounded.TurnLeft
    Lane.SLIGHT_LEFT, Lane.MERGE_LEFT -> Icons.Rounded.TurnSlightLeft
    Lane.SLIGHT_RIGHT, Lane.MERGE_RIGHT -> Icons.Rounded.TurnSlightRight
    Lane.RIGHT -> Icons.Rounded.TurnRight
    Lane.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    Lane.REVERSE -> Icons.Rounded.UTurnLeft
    else -> Icons.Rounded.Straight
}

/** The lanes before the junction: bright ones lead to the route, faint ones do not. */
@Composable
internal fun LaneRow(lanes: List<Lane>, distanceM: Int, modifier: Modifier = Modifier) {
    if (lanes.isEmpty() || distanceM > LANES_WITHIN_M) return
    // Nine or ten lanes only fit the card when each is a little smaller.
    val iconSize = if (lanes.size > 8) 22.dp else 26.dp
    val usable = lanes.mapIndexedNotNull { i, lane -> (i + 1).takeIf { lane.usable } }
    val description = stringResource(R.string.lanes_a11y, lanes.size, usable.joinToString(", "))
    Row(
        modifier.testTag("lane-row").clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        lanes.forEach { lane ->
            Icon(
                laneIcon(lane.arrow), null, tint = if (lane.usable) Color.White else Color(0x66FFFFFF),
                modifier = Modifier.clip(RoundedCornerShape(7.dp))
                    .background(if (lane.usable) Color(0x40FFFFFF) else Color.Transparent).padding(2.dp).size(iconSize),
            )
        }
    }
}

/** What comes next on the road: its sign, its name and how far it is. It only informs, so it is not a touch target. */
@Composable
internal fun RoadAheadChip(event: RoadEvent, modifier: Modifier = Modifier) {
    val label = stringResource(when (event.kind) {
        RoadEventKind.CURVE -> if (event.bendsRight) R.string.road_curve_right else R.string.road_curve_left
        RoadEventKind.TUNNEL -> R.string.road_tunnel
        RoadEventKind.TOLL -> R.string.road_toll
        RoadEventKind.LIMIT -> R.string.road_limit
    })
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(MapPanelColor).heightIn(min = 60.dp)
            .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp).testTag("road-ahead").semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (event.kind) {
            RoadEventKind.CURVE -> BendSign(event.bendsRight)
            RoadEventKind.TOLL -> Icon(Icons.Rounded.Toll, null, tint = Color.White, modifier = Modifier.size(34.dp))
            RoadEventKind.TUNNEL -> TunnelIcon()
            RoadEventKind.LIMIT -> event.limitKmh?.let { SpeedLimitSign(it, size = 42.dp) }
        }
        Column {
            Text(label, fontSize = cappedSp(14f), lineHeight = cappedSp(17f), color = MapPanelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatDistance(event.distanceM), fontSize = cappedSp(21f), lineHeight = cappedSp(25f), fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        }
    }
}

/** The roadside warning sign for a bend: red-edged triangle, black arrow bending the way the road does. */
@Composable
private fun BendSign(right: Boolean) {
    Canvas(Modifier.size(44.dp)) {
        val w = size.width
        fun triangle(inset: Float) = Path().apply {
            moveTo(w * 0.5f, w * (0.10f + inset * 1.15f))
            lineTo(w * (0.95f - inset), w * (0.88f - inset * 0.55f))
            lineTo(w * (0.05f + inset), w * (0.88f - inset * 0.55f))
            close()
        }
        val outer = triangle(0f)
        drawPath(outer, SignRed)
        drawPath(outer, SignRed, style = Stroke(w * 0.10f, join = StrokeJoin.Round))
        drawPath(triangle(0.10f), Color.White)
        scale(if (right) 1f else -1f, 1f) {
            val arrow = Path().apply {
                moveTo(w * 0.43f, w * 0.79f)
                lineTo(w * 0.43f, w * 0.62f)
                quadraticTo(w * 0.43f, w * 0.52f, w * 0.52f, w * 0.52f)
            }
            drawPath(arrow, Color.Black, style = Stroke(w * 0.09f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
            drawPath(Path().apply {
                moveTo(w * 0.67f, w * 0.52f); lineTo(w * 0.51f, w * 0.41f); lineTo(w * 0.51f, w * 0.63f); close()
            }, Color.Black)
        }
    }
}

/** The Material set has no tunnel: an arch over a dashed road. */
@Composable
private fun TunnelIcon() {
    Canvas(Modifier.size(34.dp)) {
        val w = size.width
        val stroke = Stroke(w * 0.10f, cap = StrokeCap.Round)
        drawArc(Color.White, 180f, 180f, false, Offset(w * 0.12f, w * 0.14f), Size(w * 0.76f, w * 0.76f), style = stroke)
        listOf(0.12f, 0.88f).forEach { x -> drawLine(Color.White, Offset(w * x, w * 0.52f), Offset(w * x, w * 0.88f), stroke.width, StrokeCap.Round) }
        listOf(0.50f to 0.60f, 0.74f to 0.88f).forEach { (a, b) -> drawLine(Color.White, Offset(w / 2, w * a), Offset(w / 2, w * b), stroke.width, StrokeCap.Round) }
    }
}
