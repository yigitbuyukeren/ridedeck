package com.ridedeck.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date
import com.ridedeck.app.R
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.PlaceKind
import com.ridedeck.app.data.RoadEvent
import com.ridedeck.app.data.SavedPlace
import com.ridedeck.app.data.WeatherMath
import com.ridedeck.app.data.WeatherSnapshot
import com.ridedeck.app.data.MapFallback

private const val NAV_CARD_PRESS_SCALE = 0.98f

@Composable
fun NavCard(
    nav: NavUi,
    places: List<SavedPlace>,
    weather: WeatherSnapshot?,
    me: LocationState,
    isDay: Boolean,
    lowPower: Boolean,
    onOpenMap: () -> Unit,
    onGoTo: (Place) -> Unit,
    modifier: Modifier = Modifier,
    driving: Boolean = false,
    onEndRoute: (() -> Unit)? = null,
    roadEvent: RoadEvent? = null,
    mapFallback: MapFallback? = null,
) {
    val shape = RoundedCornerShape(28.dp)
    // The card's static map tile follows the dashboard palette; the live mini map gets isDay below.
    val palette = LocalDeckPalette.current
    val context = LocalContext.current
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
    val maneuver = nav.route?.maneuvers?.getOrNull(nav.maneuverIndex)
    // Keep the nullable maneuver itself as the smart-cast source; deriving a Boolean separate
    // from the value made the later null check look redundant to the compiler.
    val activeManeuver = if (nav.turnByTurn) maneuver else null
    val guiding = activeManeuver != null || nav.approximateGuidance
    // Share the mini-map overlay press so the whole clipped card moves together.
    val press = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            // The squeeze is outside the clip/background so the whole card scales as one piece;
            // applied inside, only the map and texts shrank and the map spilled past the rounded edge.
            .pressClickable(pressedScale = NAV_CARD_PRESS_SCALE, interactionSource = press, onClick = onOpenMap)
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.border, shape),
    ) {
        if (guiding) {
            // Live map while guiding: the same route the full map shows, at a glance.
            MiniMap(nav.route, nav.progressIndex, nav.progressFraction, nav.destination, me, isDay, lowPower, mapFallback = mapFallback)
            // The map view swallows touches; this clear layer on top passes a tap on to the card.
            Box(
                Modifier.fillMaxSize()
                    // Pointer-only layer: clearing its semantics keeps the outer card as the single accessible action.
                    .clearAndSetSemantics { }
                    .pressClickable(pressedScale = NAV_CARD_PRESS_SCALE, interactionSource = press, onClick = onOpenMap)
            )
        } else {
            MapBackdrop(palette.isDay)
            val shade = if (palette.isDay) Color.White else Color.Black
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0f to shade.copy(alpha = 0.66f), 0.46f to shade.copy(alpha = 0.42f),
                0.7f to Color.Transparent, 1f to shade.copy(alpha = 0.15f),
            )))
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cardHeight = maxHeight - 28.dp
            val cardWidth = maxWidth - 28.dp
            val spacious = cardHeight >= 196.dp && cardWidth >= 310.dp
            if (guiding) {
                // Only the small card writes straight on the map; the large one has solid panels and needs no shade.
                if (!spacious || onEndRoute == null) Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent, Color.Transparent, Color(0x80000000)))
                    )
                )
                // The live tiles are OpenFreeMap/OSM data: keep the attribution in the corner, above the
                // pointer layer so its own tap opens the credit links instead of the map.
                MapCredit(Modifier.align(Alignment.BottomEnd).padding(6.dp).testTag("nav-map-credit"))
            }
            Box(Modifier.fillMaxSize().padding(14.dp)) {
            if (weather != null && cardWidth >= 300.dp && !guiding) WeatherChip(weather, Modifier.align(Alignment.TopEnd))
            if (nav.approximateGuidance) {
                RouteDestination(nav)
            } else if (activeManeuver != null) {
                val now by rememberNowMs()
                val arrival = remember(nav.remainingS, now, timeFormat) {
                    timeFormat.format(Date(now + nav.remainingS * 1000L))
                }
                if (spacious && onEndRoute != null) {
                    var confirm by remember(nav.destination) { mutableStateOf(false) }
                    StopConfirmDialog(visible = confirm, onConfirm = { confirm = false; onEndRoute() },
                        onCancel = { confirm = false })
                    Column(Modifier.fillMaxSize().padding(bottom = 17.dp)) {
                        Column(Modifier.weight(1f).fillMaxWidth()) {
                            Column(Modifier.heightIn(max = cardHeight * 0.46f).verticalScroll(rememberScrollState())
                                .testTag("nav-maneuver-scroll")) {
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                    .background(DeckColors.RouteBlue).padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TurnArrow(activeManeuver, 56.dp)
                                    Column(Modifier.weight(1f)) {
                                        TurnHeadline(activeManeuver, nav.distToNextM, cappedSp(31f, 1.35f), textSize = 17.sp, arrivingAt = nav.arrivingAt())
                                        LaneRow(activeManeuver.lanes, nav.distToNextM, Modifier.padding(top = 4.dp))
                                    }
                                }
                            }
                            if (roadEvent != null && cardHeight >= 300.dp) RoadAheadChip(roadEvent, Modifier.padding(top = 8.dp))
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp))
                            .background(MapPanelColor).padding(start = 22.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            GuidanceStat(R.string.panel_arrival, arrival, Modifier.weight(1f),
                                if (nav.etaDrift) DeckColors.Orange else Color.White)
                            GuidanceStat(R.string.panel_left, formatDistance(nav.remainingM), Modifier.weight(1f))
                            if (cardWidth >= 470.dp) GuidanceStat(R.string.panel_duration,
                                formatDuration(context, nav.remainingS), Modifier.weight(1f))
                            PillButton(stringResource(R.string.panel_stop), DeckColors.EndRed, { confirm = true },
                                minHeight = 64.dp, horizontalPadding = 14.dp, fontSize = cappedSp(16f))
                        }
                    }
                } else {
                    NavGuidedContent(
                        icon = maneuverIcon(activeManeuver.type),
                        distance = formatDistance(nav.distToNextM),
                        instruction = activeManeuver.instruction.trimEnd('.'),
                        isDay = palette.isDay,
                        remainingDistance = formatDistance(nav.remainingM),
                        arrival = arrival,
                        modifier = Modifier.fillMaxSize().padding(bottom = 14.dp),
                    )
                }
            } else {
                val preview = nav.destination?.takeIf { nav.route != null }
                val actionColor = if (palette.isDay) palette.cardHigh else Color(0x38FFFFFF)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.nav_title) + "  ›", fontSize = cappedSp(18f),
                        lineHeight = cappedSp(22f), fontWeight = FontWeight.Bold, color = palette.text, maxLines = 1)
                    // One tap from the dashboard to a route home or to work. The row is bounded rather
                    // than horizontally scrollable: at font 2 a scroll row measured the second button
                    // past the card's right edge (401.9 dp on a 380 dp card). At most two equal columns
                    // stay inside it, and the label scales down with cappedSp instead of leaving the card.
                    val quickActions = remember(places) {
                        places.filter { it.kind != PlaceKind.FAVORITE }.take(2)
                    }
                    if (quickActions.isEmpty() || driving || preview != null) {
                        if (cardHeight >= 150.dp) {
                            Text(
                                preview?.name ?: stringResource(if (driving) R.string.panel_no_route else R.string.nav_empty_hint),
                                fontSize = cappedSp(15f), lineHeight = cappedSp(18f), color = palette.textSecondary,
                                modifier = Modifier.fillMaxWidth(0.61f),
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        PillButton(
                            text = stringResource(if (preview != null) R.string.panel_preview else R.string.dock_map),
                            color = actionColor, onClick = onOpenMap, textColor = palette.text,
                            modifier = Modifier.testTag("nav-pick-on-map"),
                            minHeight = 64.dp, horizontalPadding = if (cardWidth < 300.dp) 12.dp else 18.dp,
                            fontSize = cappedSp(19f), singleLine = true,
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            quickActions.forEach { sp ->
                                val label = stringResource(
                                    if (sp.kind == PlaceKind.HOME) R.string.go_home else R.string.go_work
                                )
                                val destination = sp.place.name.trim()
                                val description = if (destination.isEmpty()) {
                                    label
                                } else {
                                    stringResource(R.string.nav_quick_action_desc, label, destination)
                                }
                                PillButton(
                                    text = label,
                                    color = actionColor,
                                    onClick = { onGoTo(sp.place) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(if (sp.kind == PlaceKind.HOME) "nav-quick-home" else "nav-quick-work")
                                        .semantics { contentDescription = description },
                                    textColor = palette.text,
                                    horizontalPadding = 8.dp,
                                    minHeight = 64.dp,
                                    fontSize = cappedSp(20f, maxScale = 1.2f),
                                    singleLine = true,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun GuidanceStat(label: Int, value: String, modifier: Modifier, valueColor: Color = Color.White) {
    Column(modifier) {
        Text(stringResource(label), fontSize = cappedSp(14f), color = MapPanelText,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, fontSize = cappedSp(20f), fontWeight = FontWeight.Bold, color = valueColor,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Remaining distance and arrival time on the guided card. Split out so the line can be measured
 * at the real font scale without pulling in the live map view.
 */
@Composable
internal fun NavProgressRow(distance: String, arrival: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x99000000)).padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(distance, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text("·", fontSize = 18.sp, color = Color(0x99FFFFFF))
        Text(arrival, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DeckColors.Green, maxLines = 1)
    }
}

/**
 * Guided card body: the full manoeuvre text stays scrollable above the pinned remaining/arrival row,
 * so a chosen large font is never silently shrunk. Split out for measurement without the live map.
 */
@Composable
internal fun NavGuidedContent(
    icon: ImageVector,
    distance: String,
    instruction: String,
    isDay: Boolean,
    remainingDistance: String,
    arrival: String,
    modifier: Modifier = Modifier,
    maneuverModifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        // SmoothFollow keeps the map's position marker around 61% of the card height. Capping the
        // visible scroll viewport to 55% of the content keeps a long day scrim above that marker;
        // the text still scrolls, so the full instruction remains reachable.
        val maneuverViewportMax = maxHeight * 0.55f
        Column(Modifier.fillMaxSize()) {
            // The weighted cell keeps the progress row pinned to the bottom.
            Column(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth()
                        .heightIn(max = maneuverViewportMax)
                        .verticalScroll(rememberScrollState())
                        .testTag("nav-maneuver-scroll")
                ) {
                    ManeuverRow(
                        icon = icon,
                        distance = distance,
                        instruction = instruction,
                        isDay = isDay,
                        modifier = maneuverModifier,
                        // The scrollable guided body must expose the whole instruction, never an ellipsis.
                        instructionMaxLines = Int.MAX_VALUE,
                    )
                }
            }
            NavProgressRow(remainingDistance, arrival)
        }
    }
}

/**
 * The distance, arrow and instruction above the live map. The day map is light, so its white text
 * gets a dark rounded scrim; night keeps the existing unbacked row.
 */
@Composable
internal fun ManeuverRow(
    icon: ImageVector,
    distance: String,
    instruction: String,
    isDay: Boolean,
    modifier: Modifier = Modifier,
    /** Default keeps the shared first-wave glance row at two lines; scrollable containers pass [Int.MAX_VALUE]. */
    instructionMaxLines: Int = 2,
) {
    val backdrop = if (isDay) {
        Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xCC000000)).padding(horizontal = 10.dp, vertical = 6.dp)
    } else {
        Modifier
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.then(backdrop)) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(44.dp))
        Column(modifier = Modifier.padding(start = 10.dp)) {
            Text(distance, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
            Text(
                instruction, fontSize = 12.5.sp, lineHeight = 15.sp, color = Color(0xE6FFFFFF),
                maxLines = instructionMaxLines,
                overflow = if (instructionMaxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WeatherChip(weather: WeatherSnapshot, modifier: Modifier = Modifier) {
    val palette = LocalDeckPalette.current
    // Cyan is reserved for the night chip; on the light day cardHigh it is too low-contrast.
    val tint = if (weather.iceRisk && !palette.isDay) DeckColors.Cyan else palette.text
    Row(
        modifier = modifier.clip(RoundedCornerShape(16.dp))
            .background(if (palette.isDay) palette.cardHigh else Color(0xCC0B1118))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(WeatherMath.emoji(weather.code), fontSize = 18.sp)
        Text("${weather.tempC}°", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tint, modifier = Modifier.padding(start = 6.dp))
        if (weather.iceRisk) Text("❄", fontSize = 16.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Stylised street grid with a route and a position marker — evokes the CarPlay map tile. */
@Composable
private fun MapBackdrop(day: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // The static tile is not a MapLibre view; match the dashboard's day/night palette here.
        val minor = if (day) Color(0xFFDCE4EE) else Color(0xFF1E2C3A)
        val major = if (day) Color(0xFFC0CEDF) else Color(0xFF2B3E52)
        drawRect(if (day) Color(0xFFF7F9FC) else Color(0xFF101820))
        val thin = 5.dp.toPx()
        val thick = 12.dp.toPx()
        listOf(0.18f, 0.5f, 0.82f).forEach { drawLine(minor, Offset(0f, h * it), Offset(w, h * it), thin) }
        // Leave room for the map button even on a narrow card with large text.
        val startX = if (w < 328.dp.toPx()) w * 0.70f else w * 0.61f
        val endX = startX + w * 0.18f
        listOf(w * 0.15f, startX, endX, w * 0.96f).forEach { drawLine(minor, Offset(it, 0f), Offset(it, h), thin) }
        drawLine(major, Offset(0f, h * 0.7f), Offset(w, h * 0.3f), thick, StrokeCap.Round)
        drawLine(major, Offset(w * 0.3f, h), Offset(w * 0.62f, 0f), thick, StrokeCap.Round)

        val route = Path().apply {
            moveTo(startX, h * 0.74f)
            lineTo(startX, h * 0.5f)
            lineTo(endX, h * 0.5f)
            lineTo(endX, h * 0.35f)
        }
        drawPath(route, DeckColors.Blue, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Color.White, 13.dp.toPx(), Offset(startX, h * 0.74f))
        drawCircle(DeckColors.Blue, 9.dp.toPx(), Offset(startX, h * 0.74f))
        drawCircle(DeckColors.Red, 8.dp.toPx(), Offset(endX, h * 0.35f))
    }
}
