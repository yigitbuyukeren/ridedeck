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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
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
import com.ridedeck.app.data.SavedPlace
import com.ridedeck.app.data.WeatherMath
import com.ridedeck.app.data.WeatherSnapshot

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
) {
    val shape = RoundedCornerShape(24.dp)
    // The card's static map tile follows the dashboard palette; the live mini map gets isDay below.
    val palette = LocalDeckPalette.current
    val context = LocalContext.current
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
    val maneuver = nav.route?.maneuvers?.getOrNull(nav.maneuverIndex)
    // Keep the nullable maneuver itself as the smart-cast source; deriving a Boolean separate
    // from the value made the later null check look redundant to the compiler.
    val activeManeuver = if (nav.navigating) maneuver else null
    val guiding = activeManeuver != null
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
            MiniMap(nav.route, nav.progressIndex, nav.progressFraction, nav.destination, me, isDay, lowPower)
            // The map view swallows touches; this clear layer on top passes a tap on to the card.
            Box(
                Modifier.fillMaxSize()
                    // Pointer-only layer: clearing its semantics keeps the outer card as the single accessible action.
                    .clearAndSetSemantics { }
                    .pressClickable(pressedScale = NAV_CARD_PRESS_SCALE, interactionSource = press, onClick = onOpenMap)
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent, Color.Transparent, Color(0x80000000)))
                )
            )
            // The live tiles are OpenFreeMap/OSM data: keep the attribution in the corner, above the
            // pointer layer so its own tap opens the credit links instead of the map.
            MapCredit(Modifier.align(Alignment.BottomEnd).padding(6.dp).testTag("nav-map-credit"))
        } else {
            MapBackdrop(palette.isDay)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0f to palette.card, 0.45f to palette.card.copy(alpha = 0.96f),
                0.72f to palette.card.copy(alpha = 0.30f), 1f to Color.Transparent)))
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
            val cardHeight = maxHeight
            val cardWidth = maxWidth
            val spacious = cardHeight >= 196.dp && cardWidth >= 310.dp
            if (weather != null && spacious && !guiding) WeatherChip(weather, Modifier.align(Alignment.TopEnd))
            if (activeManeuver != null) {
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
                                Row(Modifier.widthIn(max = 375.dp).clip(RoundedCornerShape(18.dp))
                                    .background(DeckColors.RouteBlue).padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Icon(maneuverIcon(activeManeuver.type), null, tint = Color.White,
                                        modifier = Modifier.size(46.dp))
                                    Column {
                                        Text(formatDistance(nav.distToNextM), fontSize = cappedSp(29f, 1.35f),
                                            fontWeight = FontWeight.Bold, color = Color.White)
                                        Text(activeManeuver.instruction.trimEnd('.'), fontSize = 16.sp,
                                            lineHeight = 20.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                            .background(Color(0xF20B1B2E)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            GuidanceStat(R.string.panel_arrival, arrival, Modifier.weight(1f))
                            GuidanceStat(R.string.panel_left, formatDistance(nav.remainingM), Modifier.weight(1f))
                            if (cardWidth >= 418.dp) GuidanceStat(R.string.panel_duration,
                                formatDuration(context, nav.remainingS), Modifier.weight(1f))
                            PillButton(stringResource(R.string.panel_stop), Color(0xFF813241), { confirm = true },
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
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.nav_title), fontSize = cappedSp(if (spacious) 19f else 16f),
                        fontWeight = FontWeight.SemiBold, color = palette.text)
                    if (spacious) Spacer(Modifier.weight(1f))
                    val preview = nav.destination?.takeIf { nav.route != null }
                    if (spacious) {
                        Text(preview?.name ?: stringResource(if (driving) R.string.panel_no_route else R.string.panel_title),
                            fontSize = cappedSp(if (cardWidth > 400.dp) 29f else 23f),
                            color = palette.text, fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.71f))
                    }
                    // One tap from the dashboard to a route home or to work. The row is bounded rather
                    // than horizontally scrollable: at font 2 a scroll row measured the second button
                    // past the card's right edge (401.9 dp on a 380 dp card). At most two equal columns
                    // stay inside it, and the label scales down with cappedSp instead of leaving the card.
                    val quickActions = remember(places) {
                        places.filter { it.kind != PlaceKind.FAVORITE }.take(2)
                    }
                    if (quickActions.isEmpty() || driving || preview != null) {
                        if (spacious && cardHeight >= 222.dp && !driving && preview == null) {
                            Text(stringResource(R.string.nav_empty_hint), fontSize = cappedSp(15f),
                                lineHeight = cappedSp(19f), color = palette.textSecondary,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.62f))
                        }
                        Row(Modifier.height(64.dp).clip(RoundedCornerShape(19.dp))
                            .background(DeckColors.RouteBlue).testTag("nav-pick-on-map")
                            .pressClickable(onClick = onOpenMap).padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!driving && preview == null) Icon(Icons.Rounded.Search, null, tint = Color.White,
                                modifier = Modifier.size(28.dp))
                            Text(stringResource(when {
                                preview != null -> R.string.panel_preview
                                driving -> R.string.nav_pick_on_map
                                else -> R.string.panel_search
                            }), fontSize = cappedSp(18f), fontWeight = FontWeight.Bold, color = Color.White,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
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
                                    color = palette.cardHigh,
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

@Composable
private fun GuidanceStat(label: Int, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(stringResource(label), fontSize = cappedSp(13f), color = Color(0xFFB9CEE2),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, fontSize = cappedSp(18f), fontWeight = FontWeight.Bold, color = Color.White,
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
        val minor = if (day) Color(0xFFDDE8F6) else Color(0xFF1D354D)
        val major = if (day) Color(0xFFC5D8EF) else Color(0xFF284764)
        for (i in -1..5) {
            val x = i * 0.21f
            drawLine(minor, Offset(w * x, h), Offset(w * (x + 0.26f), 0f), 5.dp.toPx())
            val y = i * 0.24f
            drawLine(minor, Offset(0f, h * y), Offset(w, h * (y - 0.36f)), 5.dp.toPx())
        }
        drawLine(major, Offset(0f, h * 0.22f), Offset(w, h * 0.82f), 10.dp.toPx())
        drawLine(major, Offset(w * 0.45f, h), Offset(w * 0.93f, 0f), 10.dp.toPx())
        val route = Path().apply {
            moveTo(w * 0.64f, h * 0.77f)
            lineTo(w * 0.73f, h * 0.58f)
            lineTo(w * 0.85f, h * 0.54f)
            lineTo(w * 0.91f, h * 0.31f)
        }
        drawPath(route, if (day) DeckColors.RouteBlue else Color(0xFF40B4FF),
            style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val start = Offset(w * 0.64f, h * 0.77f)
        drawCircle(DeckColors.Blue.copy(alpha = 0.18f), 24.dp.toPx(), start)
        drawCircle(Color.White, 12.dp.toPx(), start)
        drawCircle(DeckColors.RouteBlue, 8.dp.toPx(), start)
        val end = Offset(w * 0.91f, h * 0.31f)
        drawCircle(Color.White, 10.dp.toPx(), end)
        drawCircle(Color(0xFFEC4052), 7.dp.toPx(), end)
    }
}
