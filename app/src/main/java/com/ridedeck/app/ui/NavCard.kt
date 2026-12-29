package com.ridedeck.app.ui

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.Dp
import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.LocationFixPolicy
import com.ridedeck.app.data.hasFreshFix
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    onSearch: () -> Unit = onOpenMap,
) {
    val shape = RoundedCornerShape(28.dp)
    val palette = LocalDeckPalette.current
    val context = LocalContext.current
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
    val maneuver = nav.route?.maneuvers?.getOrNull(nav.maneuverIndex)
    // Keep the nullable maneuver itself as the smart-cast source; deriving a Boolean separate
    // from the value made the later null check look redundant to the compiler.
    val activeManeuver = if (nav.turnByTurn) maneuver else null
    val guiding = activeManeuver != null || nav.approximateGuidance
    // Expire a last fix even when the provider stops emitting. Do not ask for another fix here.
    val fresh = !guiding && rememberFreshPanelFix(me)
    val idleMap = !guiding && !lowPower && (fresh || mapFallback != null)
    val shade = if (palette.isDay) Color(0xFFF7F9FC) else Color(0xFF101E33)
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
            MiniMap(nav.route, nav.progressIndex, nav.progressFraction, nav.destination, me, isDay, lowPower, mapFallback = mapFallback)
        } else {
            if (idleMap) {
                MiniMap(
                    null, 0, 0.0, null, me, isDay, lowPower,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.62f),
                    mapFallback = mapFallback, idle = true,
                )
            } else {
                // No invented road, route or position in the absence of a usable fix.
                Box(Modifier.fillMaxSize().background(if (palette.isDay) palette.cardHigh else Color(0xFF172941)))
                Icon(Icons.Rounded.Map, null, tint = palette.muted.copy(alpha = 0.17f),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.36f).aspectRatio(1f).padding(12.dp))
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0f to shade, 0.38f to shade, 0.48f to shade.copy(alpha = 0.90f), 0.7f to Color.Transparent,
            )))
        }
        if (guiding || idleMap) {
            // The map view swallows touches; this clear layer on top passes a tap on to the card.
            Box(
                Modifier.fillMaxSize()
                    // Pointer-only layer: clearing its semantics keeps the outer card as the single accessible action.
                    .clearAndSetSemantics { }
                    .pressClickable(pressedScale = NAV_CARD_PRESS_SCALE, interactionSource = press, onClick = onOpenMap)
            )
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
            }
            if (guiding || idleMap) {
                // The live tiles are OpenFreeMap/OSM data: keep the attribution in the corner, above the
                // pointer layer so its own tap opens the credit links instead of the map.
                MapCredit(Modifier.align(Alignment.BottomEnd).padding(6.dp).testTag("nav-map-credit"))
            }
            Box(Modifier.fillMaxSize().padding(14.dp)) {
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
                IdleNavigation(
                    places = places, weather = weather,
                    location = if (fresh && mapFallback == null) me else null,
                    preview = nav.destination?.takeIf { nav.route != null },
                    locked = driving || nav.navigating, showCredit = idleMap,
                    onOpenMap = onOpenMap, onSearch = onSearch, onGoTo = onGoTo,
                )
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
private fun rememberFreshPanelFix(me: LocationState): Boolean {
    var fresh by remember(me) { mutableStateOf(me.hasFreshFix(System.currentTimeMillis(), SystemClock.elapsedRealtime())) }
    LaunchedEffect(me) {
        if (!fresh) return@LaunchedEffect
        val age = if (me.elapsedRealtimeMs > 0L) SystemClock.elapsedRealtime() - me.elapsedRealtimeMs
            else System.currentTimeMillis() - me.fixAtMs
        delay((LocationFixPolicy.MAX_AGE_MS - age).coerceIn(0L, LocationFixPolicy.MAX_AGE_MS))
        fresh = false
    }
    return fresh
}

/** A nearby saved address is usable without submitting the driver's coordinates to a geocoder. */
internal fun panelAddress(location: LocationState?, places: List<SavedPlace>): String? {
    if (location?.accuracyM == null || location.accuracyM !in 1..40) return null
    val here = GeoPoint(location.lat, location.lon)
    val nearest = places.minByOrNull { Geo.distance(here, it.place.point) }?.place ?: return null
    if (Geo.distance(here, nearest.point) > 40.0) return null
    return nearest.detail.substringBefore(',').trim().ifBlank { nearest.name.trim() }.takeIf { it.isNotEmpty() }
}

@Composable
private fun IdleNavigation(
    places: List<SavedPlace>, weather: WeatherSnapshot?, location: LocationState?, preview: Place?,
    locked: Boolean, showCredit: Boolean, onOpenMap: () -> Unit, onSearch: () -> Unit, onGoTo: (Place) -> Unit,
) {
    val palette = LocalDeckPalette.current
    val quickActions = remember(places, locked, preview) {
        if (locked || preview != null) emptyList() else places.filter { it.kind != PlaceKind.FAVORITE }.take(2)
    }
    val address = remember(location, places) { panelAddress(location, places) }
    val title = preview?.name ?: address ?: stringResource(R.string.nav_title)
    val search = !locked && preview == null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val footer = if (showCredit) 14.dp else 0.dp
        val available = maxHeight - footer - 64.dp
        val columnWidth = (maxWidth * 0.43f).coerceIn(136.dp, 204.dp).coerceAtMost(maxWidth)
        val showAction = quickActions.isEmpty() || maxWidth >= 64.dp + 72.dp * quickActions.size
        val iconOnly = quickActions.isNotEmpty() && maxWidth < columnWidth + 120.dp * quickActions.size
        Column(Modifier.fillMaxSize().padding(bottom = footer)) {
            Column(Modifier.weight(1f).width(columnWidth), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (weather != null && available >= 60.dp) {
                    WeatherChip(weather)
                }
                Text(
                    title, fontSize = cappedSp(if (available >= 80.dp) 25f else 19f),
                    lineHeight = cappedSp(if (available >= 80.dp) 30f else 24f),
                    fontWeight = FontWeight.Bold, color = palette.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showAction) {
                    PanelMapAction(
                        if (iconOnly) 64.dp else columnWidth, search, iconOnly, preview != null,
                        if (search) onSearch else onOpenMap,
                    )
                }
                for (sp in quickActions) {
                    val home = sp.kind == PlaceKind.HOME
                    val label = stringResource(if (home) R.string.go_home else R.string.go_work)
                    val destination = sp.place.name.trim()
                    val description = if (destination.isEmpty()) label
                        else stringResource(R.string.nav_quick_action_desc, label, destination)
                    PillButton(
                        text = label, color = if (palette.isDay) palette.cardHigh else Color(0xFF2A3D53),
                        onClick = { onGoTo(sp.place) },
                        modifier = Modifier.weight(1f).testTag(if (home) "nav-quick-home" else "nav-quick-work")
                            .semantics { contentDescription = description },
                        textColor = palette.text, horizontalPadding = 6.dp, minHeight = 64.dp,
                        fontSize = cappedSp(17f, maxScale = 1.2f), singleLine = true,
                    )
                }
            }
        }
        if (weather != null && available < 60.dp) WeatherChip(weather, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun PanelMapAction(width: Dp, search: Boolean, iconOnly: Boolean, preview: Boolean, onClick: () -> Unit) {
    val palette = LocalDeckPalette.current
    val label = stringResource(when {
        preview -> R.string.panel_preview
        search -> R.string.panel_search_place
        else -> R.string.dock_map
    })
    val shape = RoundedCornerShape(32.dp)
    Row(
        Modifier.width(width).height(64.dp).testTag("nav-pick-on-map")
            .clip(shape).background(if (palette.isDay) palette.cardHigh else Color(0xFF2A3D53))
            .border(1.dp, palette.muted.copy(alpha = 0.32f), shape)
            .pressClickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            if (search) Icons.Rounded.Search else Icons.Rounded.Map, if (iconOnly) label else null,
            tint = if (palette.isDay) DeckColors.RouteBlue else Color(0xFFA4D2FF), modifier = Modifier.size(26.dp),
        )
        if (!iconOnly) Text(
            label, fontWeight = FontWeight.SemiBold, color = palette.text, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = cappedSp(11f), maxFontSize = cappedSp(21f)),
        )
    }
}

@Composable
private fun WeatherChip(weather: WeatherSnapshot, modifier: Modifier = Modifier) {
    val palette = LocalDeckPalette.current
    val tint = if (weather.iceRisk && !palette.isDay) DeckColors.Cyan else palette.text
    Row(modifier.clip(RoundedCornerShape(12.dp))
        .background(if (palette.isDay) Color(0xFFF7F9FC) else Color(0xFF101E33)),
        verticalAlignment = Alignment.CenterVertically) {
        Text(WeatherMath.emoji(weather.code), fontSize = cappedSp(21f), maxLines = 1)
        Text("${weather.tempC}°", fontSize = cappedSp(22f), fontWeight = FontWeight.Bold,
            color = tint, modifier = Modifier.padding(start = 6.dp), maxLines = 1)
        if (weather.iceRisk) Text("❄", fontSize = cappedSp(16f), modifier = Modifier.padding(start = 4.dp))
    }
}
