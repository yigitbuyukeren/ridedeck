package com.ridedeck.app.ui

import com.ridedeck.app.util.NavApp
import com.ridedeck.app.util.installedNavApps
import com.ridedeck.app.util.startExternalNav
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import com.ridedeck.app.util.Units
import kotlin.math.roundToInt
import com.ridedeck.app.data.RoadEvent
import com.ridedeck.app.data.SpeedLimitMath
import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.CameraPlan
import com.ridedeck.app.data.MapFallback
import com.ridedeck.app.data.DebugSim
import com.ridedeck.app.data.DetourContext
import com.ridedeck.app.data.DetourQuoteUi
import com.ridedeck.app.data.DetourStatus
import com.ridedeck.app.data.DetourUnavailableReason
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import com.ridedeck.app.data.PlaceKind
import com.ridedeck.app.data.hasFreshFix
import com.ridedeck.app.data.SavedPlace
import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Paint
import android.graphics.Path as BitmapPath
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import com.ridedeck.app.data.Maneuver
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloBlur
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import com.ridedeck.app.R
import com.ridedeck.app.data.FuelStation
import com.ridedeck.app.data.FuelUi
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.CachedRouteMapCoverage
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.NavigationController
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.Route
import com.ridedeck.app.data.RouteDrawing
import com.ridedeck.app.data.TripRecorder
import com.ridedeck.app.data.IstanbulTraffic
import androidx.compose.runtime.key
import com.ridedeck.app.data.RouteOptions
import android.text.format.DateFormat
import java.util.Date
import java.util.Locale
import java.util.WeakHashMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOutlineColor
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

internal fun styleUrl(isDay: Boolean) =
    "https://tiles.openfreemap.org/styles/" + if (isDay) "bright" else "dark"
internal const val OVERVIEW_MS = 8_000L
internal const val SRC_ROUTE = "route"
private const val SRC_ROUTE_NEAR = "route-near"
internal const val SRC_ROUTE_DONE = "route-done"
internal const val SRC_ROUTE_ALT = "route-alt"
internal const val SRC_TURN = "route-turn"
private const val SRC_TURN_HEAD = "route-turn-head"
internal const val SRC_DEST = "dest"
internal const val SRC_ME = "me"
internal const val SRC_FUEL = "fuel"

internal const val SAVED_SPOT_M = 30.0
private const val FULL_FPS = 60
private const val LOW_POWER_FPS = 20

/** Widest the map panel gets; on narrower screens it gives way instead of covering the map controls. */
internal val MAP_PANEL_MAX_WIDTH = 380.dp
/** Narrowest panel that still holds the query row and primary actions legibly. */
internal val MAP_PANEL_MIN_WIDTH = 200.dp
/** Horizontal speed/limit cluster + gaps; only used when the actual map parent is wide enough. */
internal val MAP_HORIZONTAL_CONTROLS_RESERVE = 190.dp
/** Stacked speed/limit cluster + gaps for narrow map parents. */
internal val MAP_STACKED_CONTROLS_RESERVE = 104.dp
internal val MAP_STACKED_CONTROLS_BELOW = 570.dp

/** Panels and the speed cluster stop sharing a row on narrower map parents. */
internal fun mapUsesStackedSpeedControls(available: Dp): Boolean = available < MAP_STACKED_CONTROLS_BELOW

/**
 * Panel width from the **actual map parent width** (already inside the dashboard's dock/safe area),
 * never from the device configuration. Always `0.dp..available`: when the parent is narrower than the
 * readable minimum plus the control reserve, the panel shrinks (and the stacked controls overlay it)
 * instead of being clipped at a width the parent does not have.
 */
internal fun mapPanelWidth(available: Dp): Dp {
    val bounded = available.coerceAtLeast(0.dp)
    val reserve = if (mapUsesStackedSpeedControls(bounded)) MAP_STACKED_CONTROLS_RESERVE else MAP_HORIZONTAL_CONTROLS_RESERVE
    val fit = bounded - reserve
    val width = if (fit > 0.dp) fit else bounded
    return minOf(MAP_PANEL_MAX_WIDTH, bounded, width)
}

/** Width the round buttons on the right take from the map, gaps included. */
private val MAP_BUTTONS_WIDTH = 92.dp

/**
 * What the panels cover on the left and right of a map this wide, so the vehicle and the route are framed in the
 * part that is actually visible. On a narrow map the panel lies over the full width and there is nothing to centre in.
 */
internal fun mapSideInsets(available: Dp): Pair<Dp, Dp> =
    if (mapUsesStackedSpeedControls(available)) 0.dp to 0.dp else mapPanelWidth(available) to MAP_BUTTONS_WIDTH

internal enum class RoadEventSpot { BESIDE_SPEED, TOP_OF_MAP, UNDER_CARD }

/**
 * Where the road-ahead chip covers neither the End button nor the lanes: in the speed row when that has room, on a
 * small phone at the top between the turn card and the round buttons, and under the card when even that is too narrow.
 */
internal fun roadEventSpot(available: Dp): RoadEventSpot {
    val free = available - mapPanelWidth(available)
    return when {
        free >= 360.dp -> RoadEventSpot.BESIDE_SPEED
        free >= 260.dp -> RoadEventSpot.TOP_OF_MAP
        else -> RoadEventSpot.UNDER_CARD
    }
}

/** The dark panels over the map; almost opaque, so street names do not shine through the text. */
internal val MapPanelColor = Color(0xFA111923)
internal val MapAccent = Color(0xFF83C8FF)
internal val MapSurface = Color(0xFF263344)
internal val MapDivider = Color(0x21FFFFFF)
private val MapMint = Color(0xFF66EDB8)
private val PanelShape = RoundedCornerShape(24.dp)
private val PanelInk = Brush.verticalGradient(listOf(Color(0xFC18212E), Color(0xFC10151E)))
private val GuidanceBlue = Brush.linearGradient(listOf(Color(0xFF1063D5), Color(0xFF0843A3)))

private fun Modifier.panelSurface() = shadow(7.dp, PanelShape)
    .background(PanelInk).border(1.dp, MapDivider, PanelShape)

/** Second-level text on them: readable at a glance, still quieter than white. */
internal val MapPanelText = Color(0xFFC7C9D1)

@Composable
fun MapScreen(
    nav: NavigationController,
    locationState: StateFlow<LocationState>,
    speedKmh: Int,
    /** No typing while driving; decided by the motion state (hysteresis, unknown keeps the last answer), not a raw speed. */
    inputLocked: Boolean,
    modifier: Modifier = Modifier,
    speedShown: Int? = null,
    speedLimit: Int?,
    roadEvent: RoadEvent? = null,
    isDay: Boolean,
    lowPower: Boolean,
    places: List<SavedPlace>,
    onSavePlace: (PlaceKind, Place) -> Unit,
    onRemovePlace: (SavedPlace) -> Unit,
    onClose: () -> Unit,
    onStartNavigation: () -> Unit,
    onContinueNavigation: () -> Unit,
    recents: List<Place> = emptyList(),
    onClearRecents: () -> Unit = {},
    /** Explicit user retry for a saved trip with missing geometry; null means text only, never a fake target. */
    onRetryCachedNetwork: (() -> Unit)? = null,
    detourUi: DetourQuoteUi? = null,
    onCalculateDetour: ((Place) -> Unit)? = null,
    onCloseDetour: () -> Unit = {},
    onUndoClearRecents: (List<Place>) -> Unit = {},
    onGrantLocation: () -> Unit = {},
    mapFallback: MapFallback? = null,
    history: TripRecorder? = null,
) {
    val ui by nav.ui.collectAsStateWithLifecycle()
    val fuel by nav.fuel.collectAsStateWithLifecycle()
    val options by nav.options.collectAsStateWithLifecycle()
    val me by locationState.collectAsStateWithLifecycle()
    val sosActive = LocalSosActive.current
    val locked by rememberUpdatedState(inputLocked || sosActive)
    var selectedDetourStation by remember { mutableStateOf<Place?>(null) }
    val selectedDetourUi = detourQuoteForSelection(selectedDetourStation, detourUi)
    LaunchedEffect(fuel.visible, locked, ui.navigating) {
        if (!fuel.visible || locked || !ui.navigating) {
            selectedDetourStation = null
            onCloseDetour()
        }
    }
    val livePoint = me.takeIf { it.hasFreshFix(System.currentTimeMillis(), SystemClock.elapsedRealtime()) }
        ?.let { GeoPoint(it.lat, it.lon) }
    val fallback = mapFallback.takeIf { livePoint == null }
    val herePoint = livePoint ?: fallback?.point
    val followingRoute = ui.turnByTurn
    val context = LocalContext.current
    // The full map follows the phone's own refresh rate; only the hot-phone mode slows it down.
    val display = LocalView.current.display
    val fullFps = remember(display) {
        display?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt()?.coerceAtLeast(FULL_FPS) ?: FULL_FPS
    }

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context)
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var centeredOnce by remember { mutableStateOf(false) }
    var centeredOnFallback by remember { mutableStateOf(false) }
    var saving by remember(locked) { mutableStateOf<Place?>(null) }
    var typing by remember(locked) { mutableStateOf(false) }
    var addingStop by remember(locked, ui.navigating, ui.destination?.point) { mutableStateOf(false) }
    val clearRecents = { if (!locked) onClearRecents() }
    var pendingPoint by remember(locked, ui.navigating, ui.destination?.point, ui.rerouting, ui.arrived) {
        mutableStateOf<GeoPoint?>(null)
    }
    val selectedPointName = stringResource(R.string.selected_place)
    // MapLibre installs this listener only once. Resolve the current lock and guidance at dispatch.
    val onMapLongPress by rememberUpdatedState<(GeoPoint) -> Unit> { point ->
        when (mapPointAction(nav.ui.value, locked, addingStop)) {
            MapPointAction.IGNORE -> Unit
            MapPointAction.CONFIRM -> pendingPoint = point
            MapPointAction.ADD_STOP -> {
                addingStop = false
                typing = false
                nav.addStop(Place(selectedPointName, "", point))
            }
            MapPointAction.PREVIEW -> {
                saving = null
                typing = false
                nav.selectPoint(point)
            }
        }
    }

    var showLocationHelp by remember(sosActive) { mutableStateOf(false) }
    fun LocationState.currentIssue() = mapLocationIssue(System.currentTimeMillis(), SystemClock.elapsedRealtime())
    val locationIssue = if (showLocationHelp && (fallback == null || ui.navigating)) me.currentIssue() else null
    LaunchedEffect(locationIssue, showLocationHelp) {
        if (locationIssue == null) showLocationHelp = false
    }
    fun withCurrentFix(action: (LocationState) -> Unit) {
        val latest = locationState.value
        showLocationHelp = latest.currentIssue() != null
        if (!showLocationHelp) action(latest)
    }
    val findFuel: () -> Unit = {
        if (fallback != null && (!ui.navigating || ui.approximateGuidance)) nav.findFuel() else withCurrentFix { nav.findFuel() }
        if (showLocationHelp && fuel.visible) nav.closeFuel()
    }
    // Ending an active ride is destructive and must not be one stray tap at speed.
    var confirmStop by remember(sosActive, ui.arrived) { mutableStateOf(false) }
    val requestStop: () -> Unit = { confirmStop = true }

    // A hot phone gets a calmer map: fewer frames per second; otherwise use the display's rate.
    LaunchedEffect(lowPower, fullFps) { mapView.setMaximumFps(if (lowPower) LOW_POWER_FPS else fullFps) }

    MapLifecycleEffect(mapView)
    MarkerRefresh(map, styleReady)


    // (Re)load the style when the map is ready or the day/night theme flips; layers are re-added on each load.
    LaunchedEffect(map, isDay) {
        val m = map ?: return@LaunchedEffect
        styleReady = false
        m.setStyle(Style.Builder().fromUri(styleUrl(isDay))) { style ->
            addMapLayers(style, isDay)
            styleReady = true
        }
    }

    // My position marker and the navigation chase camera are drawn per frame (see SmoothFollow).
    var overview by remember { mutableStateOf(false) }
    var mapWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val (padLeftPx, padRightPx) = with(density) { mapSideInsets(mapWidthPx.toDp()).let { (l, r) -> l.toPx().toDouble() to r.toPx().toDouble() } }
    val pose = CameraPlan.pose(speedKmh, if (ui.navigating) ui.distToNextM else 0)
    var camZoom by remember { mutableStateOf(pose.zoom) }
    var camTilt by remember { mutableStateOf(pose.tilt) }
    LaunchedEffect(pose) {
        while (kotlin.math.abs(camZoom - pose.zoom) > 0.01 || kotlin.math.abs(camTilt - pose.tilt) > 0.1) {
            camZoom = CameraPlan.ease(camZoom, pose.zoom)
            camTilt = CameraPlan.ease(camTilt, pose.tilt)
            kotlinx.coroutines.delay(100)
        }
    }
    SmoothFollow(
        map, mapView, styleReady, me,
        mapFallback = fallback,
        follow = followingRoute && !overview,
        zoom = camZoom,
        tilt = camTilt,
        padTopFraction = 0.28,
        maxFps = if (lowPower) LOW_POWER_FPS else fullFps,
        padLeftPx = padLeftPx,
        padRightPx = padRightPx,
        route = ui.route.takeIf { followingRoute },
        progressIndex = ui.progressIndex,
        progressFraction = ui.progressFraction,
    )

    // A preview owns its framing. Once the user pans, new positions move the dot without taking back the camera.
    LaunchedEffect(styleReady, me.fixAtMs, fallback, ui.navigating, ui.route, overview, padLeftPx, padRightPx) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady || overview || (ui.route != null && !ui.navigating)) return@LaunchedEffect
        if (fallback != null && (!centeredOnce || centeredOnFallback || ui.navigating)) {
            val camera = fallback.camera(padLeftPx, padRightPx)
            if (centeredOnce) m.easeCamera(camera, 500) else m.moveCamera(camera)
            centeredOnce = true
            centeredOnFallback = true
        } else if (livePoint != null && !ui.navigating && (!centeredOnce || centeredOnFallback)) {
            val camera = CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(LatLng(livePoint.lat, livePoint.lon)).zoom(15.0).tilt(0.0).bearing(0.0)
                    .padding(padLeftPx, 0.0, padRightPx, 0.0).build()
            )
            if (centeredOnce) m.easeCamera(camera, 500) else m.moveCamera(camera)
            centeredOnce = true
            centeredOnFallback = false
        }
    }

    // Refresh the matched position even on a long straight segment. Only the nearby blue line moves.
    val turnZoom = (camZoom * 4).roundToInt() / 4.0
    LaunchedEffect(styleReady, ui.route, ui.progressIndex, ui.progressFraction, followingRoute, ui.maneuverIndex, overview, turnZoom) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        val follow = followingRoute && !overview
        showRoute(style, ui.route, ui.progressIndex, ui.progressFraction, ui.maneuverIndex.takeIf { follow }, turnZoom, follow)
    }

    LaunchedEffect(styleReady, ui.choices, ui.route) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        showAlternatives(style, if (ui.navigating) emptyList() else ui.choices, ui.route)
    }

    // Overview during guidance: the whole remaining route for a few seconds, then back to the chase camera.
    LaunchedEffect(overview, ui.navigating) {
        if (!overview) return@LaunchedEffect
        val m = map
        val route = ui.route
        if (!ui.navigating || m == null || route == null) { overview = false; return@LaunchedEffect }
        val bounds = LatLngBounds.Builder().apply {
            herePoint?.let { include(LatLng(it.lat, it.lon)) }
            route.shape.drop(ui.progressIndex).forEach { include(LatLng(it.lat, it.lon)) }
        }.build()
        m.animateCamera(routeFraming(bounds, with(density) { mapWidthPx.toDp() }, density), 700)
        kotlinx.coroutines.delay(OVERVIEW_MS)
        overview = false
    }
    LaunchedEffect(ui.navigating) { if (!ui.navigating) overview = false }

    // Destination pin (the preview camera is framed inside the layout, where the panel width is known).
    LaunchedEffect(styleReady, ui.route, ui.destination, ui.stops, ui.stopsPassed) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val style = m.style ?: return@LaunchedEffect
        val dest = ui.destination
        val destSource = style.getSourceAs<GeoJsonSource>(SRC_DEST)
        if (dest != null) destSource?.setGeoJson(FeatureCollection.fromFeatures(
            (ui.stops.drop(ui.stopsPassed).map { it.point } + dest.point).map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }
        ))
        else destSource?.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
    }

    // Fuel station markers while the list is open.
    LaunchedEffect(styleReady, fuel.stations, fuel.visible) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val features = if (fuel.visible) fuel.stations.map { Feature.fromGeometry(Point.fromLngLat(it.place.point.lon, it.place.point.lat)) } else emptyList()
        m.style?.getSourceAs<GeoJsonSource>(SRC_FUEL)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    // Leaving navigation: flatten the camera back to a north-up overview.
    LaunchedEffect(ui.navigating) {
        val m = map ?: return@LaunchedEffect
        if (!ui.navigating && livePoint != null && centeredOnce) {
            val camera = CameraPosition.Builder()
                .target(LatLng(me.lat, me.lon)).zoom(15.0).tilt(0.0).bearing(0.0)
                .padding(padLeftPx, 0.0, padRightPx, 0.0).build()
            m.animateCamera(CameraUpdateFactory.newCameraPosition(camera), 700)
        }
    }

    BoxWithConstraints(modifier = modifier.onSizeChanged { mapWidthPx = it.width }.clip(RoundedCornerShape(28.dp)).border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(28.dp))) {
        val panelWidth = mapPanelWidth(maxWidth)
        val available = maxWidth
        LaunchedEffect(styleReady, ui.route, ui.navigating, panelWidth, density) {
            if (!styleReady || ui.navigating) return@LaunchedEffect
            val m = map ?: return@LaunchedEffect
            val route = ui.route?.takeIf { it.shape.size >= 2 } ?: return@LaunchedEffect
            val bounds = LatLngBounds.Builder().apply {
                route.shape.forEach { include(LatLng(it.lat, it.lon)) }
            }.build()
            m.animateCamera(routeFraming(bounds, available, density), 800)
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                mapView.also { mv ->
                    mv.getMapAsync { m ->
                        map = m
                        m.uiSettings.isRotateGesturesEnabled = true
                        m.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                centeredOnFallback = false
                                centeredOnce = true
                            }
                        }
                        // RideDeck's own close button occupies this corner; MapLibre's compass
                        // otherwise peeks out from behind it while the camera is tilted.
                        m.uiSettings.isCompassEnabled = false
                        m.uiSettings.isLogoEnabled = false
                        m.uiSettings.isAttributionEnabled = false
                        m.addOnMapLongClickListener { latLng ->
                            onMapLongPress(GeoPoint(latLng.latitude, latLng.longitude))
                            true
                        }
                    }
                }
            },
        )

        val chosen = saving
        val online = rememberOnline(context)
        val offlineAreas by com.ridedeck.app.data.OfflineMaps.areas.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { com.ridedeck.app.data.OfflineMaps.load(context) }
        val searchPanelShowing = chosen == null && !fuel.visible && !ui.navigating && !ui.arrived &&
            !ui.cachedRouteNeedsNetwork && (ui.route == null || addingStop)
        MapPanelColumn(
            modifier = Modifier.fillMaxHeight().width(panelWidth).padding(12.dp),
            ui = ui,
            onStop = requestStop,
            status = {
                if (locationIssue != null) {
                    MapLocationNotice(
                        issue = locationIssue, locked = locked,
                        onGrantLocation = { if (!locked) onGrantLocation() },
                        onOpenSettings = {
                            if (!locked && !openReadinessAction(context, ReadinessAction.LOCATION_SOURCE)) {
                                Toast.makeText(context, R.string.readiness_settings_unavailable, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                val uncovered = !online && herePoint != null &&
                    !com.ridedeck.app.data.OfflinePlan.covered(offlineAreas, herePoint)
                MapStatusChips(
                    rerouting = ui.rerouting,
                    degraded = ui.guidanceDegraded,
                    error = ui.error,
                    navigating = ui.navigating,
                    idleError = !searchPanelShowing,
                    slowdownS = if (ui.turnByTurn && ui.slowdownS >= 60 && ui.slowdownFixMs == me.fixAtMs &&
                        ui.slowdownFixMs > 0 && roadEvent == null && !uncovered && locationIssue == null &&
                        me.hasFreshFix(rememberNowMs(1000).value, SystemClock.elapsedRealtime())) ui.slowdownS else 0,
                    historyDelayS = if (ui.turnByTurn && ui.historyDelayS >= 60 && roadEvent == null &&
                        !uncovered && locationIssue == null) ui.historyDelayS else 0,
                )
                if (uncovered) {
                    Chip(stringResource(R.string.offline_uncovered), DeckColors.Orange)
                }
            },
        ) {
            when {
                chosen != null -> SaveChooser(
                    place = chosen,
                    onPick = { kind -> if (!locked) onSavePlace(kind, chosen); saving = null },
                    onCancel = { saving = null },
                )
                fuel.visible -> FuelPanel(
                    fuel = fuel,
                    guiding = followingRoute,
                    viewOnly = ui.approximateGuidance,
                    locked = locked,
                    onGo = { if (!locked && !nav.ui.value.navigating) nav.selectPlace(it) },
                    onAddStop = { place -> if (!locked && nav.ui.value.navigating) withCurrentFix { nav.detourVia(place) } },
                    onRetry = findFuel,
                    onClose = {
                        selectedDetourStation = null
                        onCloseDetour()
                        nav.closeFuel()
                    },
                    detourStation = selectedDetourStation,
                    detourQuote = selectedDetourUi,
                    onSelectDetourStation = onCalculateDetour?.let { _ ->
                        { place ->
                            selectedDetourStation = if (selectedDetourStation == place) null else place
                            onCloseDetour()
                        }
                    },
                    onCalculateDetour = onCalculateDetour?.let { calculate ->
                        { place ->
                            if (!locked && nav.ui.value.navigating) {
                                selectedDetourStation = place
                                onCloseDetour()
                                calculate(place)
                            }
                        }
                    },
                    onCloseDetour = {
                        selectedDetourStation = null
                        onCloseDetour()
                    },
                )
                ui.approximateGuidance -> RouteDestination(ui)
                ui.navigating -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f, fill = false)) { ManeuverBanner(ui) }
                    if (roadEvent != null && roadEventSpot(available) == RoadEventSpot.UNDER_CARD) RoadAheadChip(roadEvent)
                }
                ui.arrived -> ArrivedCard(
                    next = ui.finalDestination, destination = ui.destination,
                    onContinue = { if (!locked) onContinueNavigation() },
                    locked = locked,
                    onDone = if (ui.finalDestination == null) nav::dismissArrival else requestStop,
                )
                ui.cachedRouteNeedsNetwork && ui.route == null -> CachedRouteNeedsNetworkNotice(onRetry = onRetryCachedNetwork.takeUnless { locked })
                addingStop && ui.route != null && !ui.navigating -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(stringResource(R.string.cancel), DeckColors.PanelHigh, { addingStop = false; typing = false }, Modifier.fillMaxWidth())
                    SearchPanel(
                        ui = ui, locked = locked, typing = typing,
                        onFocus = { typing = true },
                        onSearch = { typing = false; nav.search() },
                        places = places,
                        onSelect = { if (!locked) nav.addStop(it); addingStop = false; typing = false },
                        onSave = { saving = it },
                        onRemovePlace = onRemovePlace, recents = recents, onClearRecents = clearRecents,
                        onUndoClearRecents = onUndoClearRecents,
                        onSuggestion = { typing = false; nav.onQueryChange(it); nav.search() },
                        here = herePoint,
                    )
                }
                ui.route != null -> RouteCard(
                    ui, options, onOptions = { if (!locked) nav.setOptions(it) },
                    comparison = {
                        val route = ui.route
                        if (route != null && !locked && !ui.loading && !ui.cachedPreview) {
                            if (remember(route) { IstanbulTraffic.relevant(route) }) {
                                key(route) { IstanbulTrafficPanel() }
                            }
                            if (history != null && !ui.approximatePreview && route.distanceM >= 500) {
                                val version by history.version.collectAsStateWithLifecycle()
                                key(route, version) { HistoryComparison { history.compareHistory(route) } }
                            }
                        }
                    },
                    canOpenExternal = !locked,
                    locked = locked,
                    onStart = { if (!locked) onStartNavigation() },
                    onCancel = { if (!locked && !nav.ui.value.navigating) nav.stopNavigation() },
                    onChoose = { if (!locked) nav.chooseRoute(it) },
                    onRefreshCached = { if (!locked) nav.refreshCachedPreview() },
                    onRefreshPreview = {
                        if (!locked) {
                            if (fallback != null) nav.refreshPreview() else withCurrentFix { nav.refreshPreview() }
                        }
                    },
                    onAddStop = { if (!locked) { addingStop = true; nav.onQueryChange("") } },
                    onRemoveStop = { if (!locked) nav.removeStop(it) },
                    saved = ui.destination?.let { d -> places.any { Geo.distance(it.place.point, d.point) < SAVED_SPOT_M } } == true,
                    onSave = { ui.destination?.let { saving = it } },
                )
                else -> SearchPanel(
                    here = herePoint,
                    ui = ui,
                    locked = locked,
                    typing = typing,
                    onFocus = { typing = true },
                    onSearch = { typing = false; nav.search() },
                    places = places,
                    onSelect = { if (!locked && !nav.ui.value.navigating) nav.selectPlace(it) },
                    onSave = { saving = it },
                    onRemovePlace = onRemovePlace,
                    recents = recents,
                    onClearRecents = clearRecents,
                    onUndoClearRecents = onUndoClearRecents,
                    onSuggestion = { typing = false; nav.onQueryChange(it); nav.search() },
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            RoundIconButton(Icons.Rounded.Close, stringResource(R.string.message_dismiss), onClick = onClose)
            if (!ui.arrived) {
                RoundIconButton(Icons.Rounded.LocalGasStation, stringResource(R.string.fuel_title), onClick = { if (fuel.visible) nav.closeFuel() else findFuel() })
            }
            if (ui.navigating) {
                RoundIconButton(Icons.Rounded.ZoomOutMap, stringResource(R.string.map_overview), onClick = { overview = !overview })
            }
            if (!ui.navigating) {
                RoundIconButton(Icons.Rounded.MyLocation, stringResource(R.string.map_recenter), onClick = {
                    if (fallback != null) {
                        centeredOnFallback = true
                        map?.animateCamera(fallback.camera(padLeftPx, padRightPx), 600)
                    } else withCurrentFix { fix ->
                        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fix.lat, fix.lon), 16.0), 600)
                    }
                })
            }
        }
        if (roadEvent != null && ui.navigating && roadEventSpot(available) == RoadEventSpot.TOP_OF_MAP) {
            RoadAheadChip(roadEvent, Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 88.dp))
        }
        // Speed readout sits at the bottom, clear of the map credit, with the limit sign beside it;
        // on a narrow map parent the two stack so they cannot cover the route panel.
        if (mapUsesStackedSpeedControls(maxWidth)) {
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (speedLimit != null) SpeedLimitSign(speedLimit, size = 64.dp)
                SpeedChip(speedShown, SpeedLimitMath.isOver(speedKmh, speedLimit), lowPower, me.fixIntervalMs)
            }
        } else {
            Row(
                modifier = Modifier.align(Alignment.BottomEnd).padding(start = 12.dp, end = 12.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (roadEvent != null && ui.navigating && roadEventSpot(available) == RoadEventSpot.BESIDE_SPEED) RoadAheadChip(roadEvent)
                if (speedLimit != null) SpeedLimitSign(speedLimit, size = 64.dp)
                SpeedChip(speedShown, SpeedLimitMath.isOver(speedKmh, speedLimit), lowPower, me.fixIntervalMs)
            }
        }

        pendingPoint?.let { point ->
            val place = Place(selectedPointName, "", point)
            fun confirm(action: (Place) -> Unit) {
                val current = nav.ui.value
                if (pendingPoint != point || current.destination?.point != ui.destination?.point ||
                    mapPointAction(current, locked, addingStop) != MapPointAction.CONFIRM) return
                pendingPoint = null
                withCurrentFix { action(place) }
            }
            MapPointDialog(
                point = point,
                onReplace = { confirm(nav::replaceDestination) },
                onAddStop = { confirm(nav::detourVia) },
                onCancel = { pendingPoint = null },
            )
        }

        StopConfirmDialog(
            visible = confirmStop,
            onConfirm = { confirmStop = false; nav.stopNavigation() },
            onCancel = { confirmStop = false },
        )

        // The app's own keyboard: it covers the lower part of the map, never resizes anything.
        if (typing && !locked) {
            SearchKeyboard(
                query = ui.query,
                onQuery = nav::onQueryChange,
                onSearch = { typing = false; nav.search() },
                onClose = { typing = false },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * The whole route, north up and flat, inside the visible part of a map [available] wide. The paddings are the real
 * panel and button widths: fixed pixels used to put the start behind the panel or the vehicle under a button.
 */
private fun routeFraming(bounds: LatLngBounds, available: Dp, density: Density): CameraUpdate = with(density) {
    val right = if (mapUsesStackedSpeedControls(available)) 48.dp else MAP_BUTTONS_WIDTH + 12.dp
    val edge = 44.dp.roundToPx()
    CameraUpdateFactory.newLatLngBounds(bounds, 0.0, 0.0, (mapPanelWidth(available) + 16.dp).roundToPx(), edge, right.roundToPx(), edge)
}

// Main thread only. The mini map and full map own independent drawings, discarded with their styles.
private val routeDrawings = WeakHashMap<Style, RouteDrawing>()

internal fun showRoute(
    style: Style, route: Route?, progressIndex: Int, progressFraction: Double,
    maneuverIndex: Int? = null, zoom: Double = 15.5, follow: Boolean = true,
) {
    if (route == null || route.shape.size < 2) {
        routeDrawings.remove(style)
        listOf(SRC_ROUTE, SRC_ROUTE_NEAR, SRC_ROUTE_DONE, SRC_TURN, SRC_TURN_HEAD).forEach { style.clearRouteSource(it) }
        return
    }
    val drawing = routeDrawings[style]?.takeIf { it.route === route } ?: RouteDrawing(route).also {
        routeDrawings[style] = it
        style.routeLine(SRC_ROUTE_DONE, route.shape)
        style.clearRouteSource(SRC_TURN)
        style.clearRouteSource(SRC_TURN_HEAD)
    }
    style.applyDrawing(drawing.match(progressIndex, progressFraction, maneuverIndex, zoom, SystemClock.elapsedRealtime(), follow))
}

internal fun updateDrawnProgress(style: Style, route: Route, alongM: Double) {
    val drawing = routeDrawings[style]?.takeIf { it.route === route } ?: return
    style.applyDrawing(drawing.marker(alongM, SystemClock.elapsedRealtime()))
}

internal fun Style.clearRouteSource(id: String) {
    getSourceAs<GeoJsonSource>(id)?.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
}

private fun Style.routeLine(id: String, points: List<GeoPoint>) {
    if (points.size < 2) return clearRouteSource(id)
    getSourceAs<GeoJsonSource>(id)?.setGeoJson(LineString.fromLngLats(points.map { Point.fromLngLat(it.lon, it.lat) }))
}

private fun Style.applyDrawing(changes: RouteDrawing.Changes) {
    changes.far?.let { routeLine(SRC_ROUTE, it) }
    changes.near?.let { routeLine(SRC_ROUTE_NEAR, it) }
    if (!changes.turnChanged) return
    val turn = changes.turn
    if (turn == null) {
        clearRouteSource(SRC_TURN)
        clearRouteSource(SRC_TURN_HEAD)
        return
    }
    routeLine(SRC_TURN, turn.stripe)
    if (!changes.headChanged) return
    val head = turn.stripe.last()
    getSourceAs<GeoJsonSource>(SRC_TURN_HEAD)?.setGeoJson(
        Feature.fromGeometry(Point.fromLngLat(head.lon, head.lat)).also { it.addNumberProperty("bearing", turn.bearing) }
    )
}

/** Draw at 4x so MapLibre gets an antialiased 10-by-13 icon inside the blue 13-pixel route. */
private fun turnHeadBitmap(): Bitmap {
    val bitmap = createBitmap(48, 56).apply { density = 640 }
    val path = BitmapPath().apply {
        moveTo(24f, 2f)
        lineTo(44f, 54f)
        lineTo(24f, 44f)
        lineTo(4f, 54f)
        close()
    }
    BitmapCanvas(bitmap).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    return bitmap
}

/** Draws the previewed alternatives (all but the chosen one) as thin grey lines under the route. */
internal fun showAlternatives(style: Style, choices: List<Route>, chosen: Route?) {
    val features = choices.filter { it !== chosen && it.shape.size >= 2 }.map { r ->
        Feature.fromGeometry(LineString.fromLngLats(r.shape.map { Point.fromLngLat(it.lon, it.lat) }))
    }
    style.getSourceAs<GeoJsonSource>(SRC_ROUTE_ALT)?.setGeoJson(FeatureCollection.fromFeatures(features))
}

internal fun addMapLayers(style: Style, isDay: Boolean = true) {
    if (!isDay) {
        // OpenFreeMap's default dark style paints roads nearly #121212 on a #0C0C0C ground,
        // which turns the night cockpit into a near-black void. Lift land, water, buildings
        // and road tiers to clear night-navigation contrast before adding route overlays.
        style.getLayerAs<BackgroundLayer>("background")?.setProperties(backgroundColor("#171C24"))
        style.getLayerAs<FillLayer>("water")?.setProperties(fillColor("#0F1826"))
        style.getLayerAs<FillLayer>("landuse_park")?.setProperties(fillColor("#182924"))
        style.getLayerAs<FillLayer>("building")?.setProperties(fillColor("#202733"), fillOutlineColor("#2C3647"))
        style.getLayerAs<LineLayer>("highway_path")?.setProperties(lineColor("#2B3444"))
        style.getLayerAs<LineLayer>("highway_minor")?.setProperties(lineColor("#3A4659"))
        style.getLayerAs<LineLayer>("highway_major_casing")?.setProperties(lineColor("#263040"))
        style.getLayerAs<LineLayer>("highway_major_inner")?.setProperties(lineColor("#52627C"))
        style.getLayerAs<LineLayer>("highway_major_subtle")?.setProperties(lineColor("#404E66"))
        style.getLayerAs<LineLayer>("highway_motorway_casing")?.setProperties(lineColor("#2A3548"))
        style.getLayerAs<LineLayer>("highway_motorway_inner")?.setProperties(lineColor("#657896"))
        // The style's own labels are dark grey with a black outline: unreadable from a phone holder.
        NIGHT_LABELS.forEach { id ->
            style.getLayerAs<SymbolLayer>(id)?.setProperties(
                textColor(if (id.startsWith("highway")) "#B9C4D6" else "#98A4B8"),
                textHaloColor("#171C24"), textHaloWidth(1.6f), textHaloBlur(0f),
            )
        }
    }
    style.addAccuracyArea()
    style.addSource(GeoJsonSource(SRC_ROUTE_ALT))
    style.addLayer(
        LineLayer("route-alt-line", SRC_ROUTE_ALT).withProperties(
            lineColor("#8E8E93"), lineWidth(6f), lineOpacity(0.85f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    style.addSource(GeoJsonSource(SRC_ROUTE_DONE))
    style.addLayer(
        LineLayer("route-done-casing", SRC_ROUTE_DONE).withProperties(
            lineColor("#2A2E37"), lineWidth(12f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    style.addLayer(
        LineLayer("route-done-line", SRC_ROUTE_DONE).withProperties(
            lineColor("#6E7480"), lineWidth(8f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    style.addSource(GeoJsonSource(SRC_ROUTE))
    style.addSource(GeoJsonSource(SRC_ROUTE_NEAR))
    // Both casings go underneath both fills to avoid a dark seam at the shared vertex.
    for (source in listOf(SRC_ROUTE, SRC_ROUTE_NEAR)) {
        style.addLayer(
            LineLayer("$source-casing", source).withProperties(
                lineColor("#06306B"), lineWidth(17f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    for (source in listOf(SRC_ROUTE, SRC_ROUTE_NEAR)) {
        style.addLayer(
            LineLayer("$source-line", source).withProperties(
                lineColor("#0A84FF"), lineWidth(13f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    style.addSource(GeoJsonSource(SRC_TURN))
    style.addLayer(
        LineLayer("route-turn-line", SRC_TURN).withProperties(
            lineColor("#FFFFFF"), lineWidth(3.5f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    style.addSource(GeoJsonSource(SRC_TURN_HEAD))
    style.addImage(SRC_TURN_HEAD, turnHeadBitmap())
    style.addLayer(
        SymbolLayer("route-turn-arrow", SRC_TURN_HEAD).withProperties(
            iconImage(SRC_TURN_HEAD),
            iconRotate(get("bearing")),
            iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            iconAllowOverlap(true),
            iconIgnorePlacement(true),
        )
    )
    style.addSource(GeoJsonSource(SRC_DEST))
    style.addLayer(
        CircleLayer("dest-pin", SRC_DEST).withProperties(
            circleColor("#FF453A"), circleRadius(9f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)
        )
    )
    style.addSource(GeoJsonSource(SRC_FUEL))
    style.addLayer(
        CircleLayer("fuel-pin", SRC_FUEL).withProperties(
            circleColor("#FF9F0A"), circleRadius(10f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)
        )
    )
    style.addFallbackDot()
    style.addSource(GeoJsonSource(SRC_ME))
    style.addImage(ME_ARROW_IMAGE, markerBitmap(MarkerStyle.look.value))
    style.addLayer(
        SymbolLayer("me-arrow", SRC_ME).withProperties(
            iconImage(ME_ARROW_IMAGE),
            iconSize(1f),
            iconRotate(org.maplibre.android.style.expressions.Expression.coalesce(
                org.maplibre.android.style.expressions.Expression.toNumber(get("bearing")),
                org.maplibre.android.style.expressions.Expression.literal(0f),
            )),
            iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
            iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
            iconAllowOverlap(true),
            iconIgnorePlacement(true),
        )
    )
}

internal const val ME_ARROW_IMAGE = "me-arrow"

private val NIGHT_LABELS = listOf(
    "highway_name_other", "highway_name_motorway", "place_other", "place_suburb", "place_village", "place_town", "place_city", "place_city_large",
)

// ---- panel pieces -------------------------------------------------------------------------

/** Measure the trip bar and credit first, then share the remaining height between content and alerts. */
@Composable
internal fun MapPanelColumn(
    ui: NavUi,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    status: @Composable () -> Unit,
    panel: @Composable () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val alertLimit = (maxHeight * 0.45f).coerceAtLeast(64.dp)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth()) { panel() }
                Column(
                    Modifier.heightIn(max = alertLimit).verticalScroll(rememberScrollState()).testTag("map-alerts"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) { status() }
            }
        }
        if (ui.navigating) TripBar(ui, onStop)
        MapCredit(Modifier.testTag("map-panel-credit"))
    }
}

@Composable
internal fun GlassPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.panelSurface().padding(14.dp)
    ) { content() }
}

@Composable
internal fun SaveChooser(place: Place, onPick: (PlaceKind) -> Unit, onCancel: () -> Unit) {
    val choices = listOf(
        Triple(PlaceKind.HOME, Icons.Rounded.Home, R.string.saved_home),
        Triple(PlaceKind.WORK, Icons.Rounded.Work, R.string.saved_work),
        Triple(PlaceKind.FAVORITE, Icons.Rounded.Star, R.string.saved_favorite),
    )
    GlassPanel(Modifier.fillMaxWidth().testTag("map-save-chooser")) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(place.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            choices.forEach { (kind, icon, labelRes) ->
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
                        .background(MapSurface).pressClickable(onClick = { onPick(kind) })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val tint = when (kind) {
                        PlaceKind.HOME -> MapAccent
                        PlaceKind.WORK -> DeckColors.Cyan
                        PlaceKind.FAVORITE -> DeckColors.Orange
                    }
                    Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
                    Text(stringResource(labelRes), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
            PillButton(stringResource(R.string.cancel), DeckColors.PanelHigh, onCancel, Modifier.fillMaxWidth(), textColor = Color.White, minHeight = 64.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteCard(
    ui: NavUi,
    options: RouteOptions,
    onOptions: (RouteOptions) -> Unit,
    canOpenExternal: Boolean,
    saved: Boolean,
    onSave: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onChoose: (Int) -> Unit,
    onAddStop: () -> Unit,
    onRemoveStop: (Int) -> Unit,
    /** Explicit cached-route refresh only; default keeps non-cached callers source-compatible. */
    onRefreshCached: () -> Unit = {},
    /** Test seam; production callers use the apps actually installed on this device. */
    externalNavApps: List<NavApp>? = null,
    locked: Boolean = false,
    onRefreshPreview: () -> Unit = {},
    comparison: @Composable () -> Unit = {},
) {
    val route = ui.route ?: return
    val context = LocalContext.current
    // PackageManager is a binder query; running it during composition delayed the first preview frame.
    // The test seam stays synchronous, and production starts with an empty list for one frame.
    val externalApps = if (locked || !canOpenExternal) {
        emptyList()
    } else if (externalNavApps != null) {
        externalNavApps
    } else {
        val installed by produceState(initialValue = emptyList<NavApp>(), context) {
            // A destroyed test/window context must not turn a failed package query into a process
            // crash inside the composition coroutine: the fallback is an empty list and a Save-only card.
            value = withContext(Dispatchers.IO) {
                runCatching { context.installedNavApps() }.getOrDefault(emptyList())
            }
        }
        installed
    }
    val debuggable = remember { (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 }
    var menuOpen by remember(locked) { mutableStateOf(false) }
    val now by rememberNowMs()
    val previewDurationS = route.durationS.toInt() + ui.historyDelayS
    val eta = DateFormat.getTimeFormat(context).format(Date(now + previewDurationS.toLong() * 1000))
    GlassPanel(Modifier.fillMaxWidth().testTag("map-route-card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          // Everything but Start / Cancel scrolls, so the primary actions stay reachable on a short screen.
          Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Place, null, tint = MapAccent, modifier = Modifier.size(26.dp))
                    Text(ui.destination?.name.orEmpty(), fontSize = 23.sp, lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (ui.loading) {
                    Text(stringResource(R.string.route_updating), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.Bottom) {
                        Text(formatDuration(context, previewDurationS), fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = MapMint)
                        Text(
                            "${formatDistance(route.distanceM.toInt())} · ${stringResource(R.string.arrival_fmt, eta)}",
                            fontSize = 17.sp, lineHeight = 26.sp, color = MapPanelText,
                        )
                    }
                    if (ui.historyDelayS >= 60) {
                        Text(
                            stringResource(R.string.route_history_eta_included, formatDuration(context, ui.historyDelayS)),
                            Modifier.testTag("map-history-eta-badge"),
                            fontSize = 15.sp,
                            color = DeckColors.Orange,
                        )
                    }
                }
                if (route.hasToll && !ui.loading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Toll, null, tint = MapPanelText, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.route_has_toll), fontSize = 15.sp, color = MapPanelText)
                }
            }
            if (ui.choices.size > 1 && !ui.cachedPreview && !locked) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // On compact windows allow the last option to scroll into view with a full touch area.
                    val scrollChoices = maxWidth < (ui.choices.size * 96 - 8).dp || LocalDensity.current.fontScale > 1.35f
                    val row = if (scrollChoices) Modifier.horizontalScroll(rememberScrollState()) else Modifier
                    Row(row, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ui.choices.forEachIndexed { i, r ->
                            RouteChoiceChip(
                                duration = formatDuration(context, r.durationS.toInt()),
                                distance = formatDistance(r.distanceM.toInt()),
                                selected = r === route,
                                onClick = { onChoose(i) },
                                modifier = (if (scrollChoices) Modifier.widthIn(min = 120.dp) else Modifier.weight(1f))
                                    .testTag("map-choice-$i"),
                            )
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val showExternal = externalApps.isNotEmpty() && canOpenExternal
                // Side by side only where the longer label still fits beside its icon.
                val sideBySide = maxWidth >= 300.dp && LocalDensity.current.fontScale <= 1.3f
                if (locked) {
                    Text(stringResource(R.string.map_edit_parked), fontSize = 15.sp, color = DeckColors.Orange)
                } else if (!showExternal) {
                    SavePlaceAction(saved, onSave, Modifier.fillMaxWidth())
                } else {
                    val external: @Composable (Modifier) -> Unit = { target ->
                        ExternalNavAction(
                            apps = externalApps,
                            destination = ui.destination,
                            menuOpen = menuOpen,
                            onOpenMenu = { menuOpen = true },
                            onDismissMenu = { menuOpen = false },
                            modifier = target,
                        )
                    }
                    if (sideBySide) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        external(Modifier.weight(1.45f))
                        SavePlaceAction(saved, onSave, Modifier.weight(1f))
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        external(Modifier.fillMaxWidth())
                        SavePlaceAction(saved, onSave, Modifier.fillMaxWidth())
                    }
                }
            }
            if (ui.cachedPreview) {
                Text(stringResource(R.string.cached_route_notice), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                val coverageNotice = when (ui.cachedPreviewMapCoverage) {
                    CachedRouteMapCoverage.UNKNOWN -> R.string.cached_route_coverage_unknown
                    CachedRouteMapCoverage.BOUNDS_ONLY -> R.string.cached_route_bounds_only
                    CachedRouteMapCoverage.OUTSIDE_SAVED_BOUNDS -> R.string.cached_route_outside_saved_bounds
                }
                // Advisory only: saved-region metadata never proves tiles are stored, so this stays
                // neutral gray rather than a ready/green state.
                Text(stringResource(coverageNotice), fontSize = 14.sp, color = DeckColors.Gray)
                if (ui.cachedPreviewRefreshFailed && !ui.loading) {
                    Text(stringResource(R.string.cached_route_refresh_failed), fontSize = 14.sp, color = DeckColors.Orange)
                }
                if (ui.cachedPreviewStartBlocked && !ui.loading) {
                    Text(stringResource(R.string.cached_route_needs_refresh), fontSize = 14.sp, color = DeckColors.Orange)
                }
                // No duplicate refresh requests while one is in flight; the route stays visible on failure.
                if (!ui.loading && !locked) {
                    PillButton(
                        stringResource(R.string.cached_route_refresh), DeckColors.RouteBlue, onRefreshCached,
                        Modifier.fillMaxWidth().testTag("cached-route-refresh"),
                        minHeight = 64.dp,
                    )
                }
            }
            val ahead = ui.stops.drop(ui.stopsPassed)
            if (ahead.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ahead.forEachIndexed { i, stop ->
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(14.dp))
                                .background(DeckColors.PanelHigh)
                                .padding(start = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${i + 1}. ${stop.name}", fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            // Deleting a stop belongs to the 64 dp X alone, never to the whole row;
                            // cached previews stay read-only until they are refreshed.
                            if (!ui.cachedPreview && !locked) {
                                Box(
                                    modifier = Modifier.size(64.dp).hapticClickable(haptic = RideHaptic.Reject) { onRemoveStop(i) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.remove_stop_desc), tint = DeckColors.Gray, modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (!ui.cachedPreview && !locked) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionChip(stringResource(R.string.opt_no_highway), options.avoidHighways, { onOptions(options.copy(avoidHighways = !options.avoidHighways)) }, Modifier.weight(1f))
                    OptionChip(stringResource(R.string.opt_no_toll), options.avoidTolls, { onOptions(options.copy(avoidTolls = !options.avoidTolls)) }, Modifier.weight(1f))
                }
            }
            if (debuggable && !ui.cachedPreview && !locked) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionChip(stringResource(R.string.debug_sim_1x), false, { DebugSim.start(route, 1); onStart() }, Modifier.weight(1f))
                    OptionChip(stringResource(R.string.debug_sim_4x), false, { DebugSim.start(route, 4); onStart() }, Modifier.weight(1f))
                }
            }
            comparison()
            if (ahead.size < 3 && canOpenExternal && !ui.cachedPreview && !locked) OptionChip(stringResource(R.string.add_stop), false, onAddStop, Modifier.fillMaxWidth())
          }
            if (!locked) BoxWithConstraints(Modifier.fillMaxWidth()) {
                val refresh = ui.canRefreshPreview && !ui.cachedPreview
                val startDisabled = ui.cachedPreviewStartBlocked || ui.cachedRouteNeedsNetwork || ((ui.cachedPreview || refresh) && ui.loading)
                val primary: @Composable (Modifier) -> Unit = { target ->
                    when {
                        startDisabled -> CachedStartDisabled(target.testTag("cached-start-disabled"))
                        refresh -> PillButton(
                            stringResource(R.string.cached_route_refresh), DeckColors.RouteBlue, onRefreshPreview,
                            target.testTag("map-refresh-preview"), horizontalPadding = 8.dp, fontSize = 16.sp,
                        )
                        else -> Row(
                            target.heightIn(min = 72.dp).clip(RoundedCornerShape(20.dp)).background(MapMint)
                                .pressClickable(onClick = onStart).padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Navigation, null, tint = Color(0xFF05291E), modifier = Modifier.size(24.dp))
                            Text(stringResource(R.string.start), fontSize = cappedSp(20f, 1.4f), color = Color(0xFF05291E),
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (maxWidth >= 200.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        primary(Modifier.weight(2f))
                        CancelRouteButton(onCancel, Modifier.weight(1f))
                    }
                } else {
                    // Very narrow multi-window widths: keep both primary targets >=64 dp and scroll to them
                    // instead of squeezing the weighted row under the large touch size.
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        primary(Modifier.widthIn(min = 112.dp))
                        CancelRouteButton(onCancel, Modifier.widthIn(min = 88.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CancelRouteButton(onCancel: () -> Unit, modifier: Modifier) {
    Box(
        modifier.heightIn(min = 72.dp).clip(RoundedCornerShape(20.dp)).background(MapSurface)
            .pressClickable(onClick = onCancel).padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.cancel), color = Color.White, fontSize = cappedSp(18f, 1.35f),
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/**
 * One secondary route action. Its label wraps instead of ellipsizing so a narrow panel or a large
 * font cannot turn "Başka uygulamada" into an ambiguous prefix; the whole cell stays >=64 dp.
 */
@Composable
private fun RouteAction(
    label: String,
    tint: Color,
    labelTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MapSurface)
            .hapticClickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        Text(label, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = tint, modifier = Modifier.weight(1f, fill = false).testTag(labelTag))
    }
}

@Composable
private fun ExternalNavAction(
    apps: List<NavApp>,
    destination: Place?,
    menuOpen: Boolean,
    onOpenMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Box(modifier) {
        RouteAction(
            label = stringResource(R.string.open_external_label),
            tint = Color.White,
            labelTag = "map-external-app-label",
            modifier = Modifier.fillMaxWidth().testTag("map-external-app-action"),
            onClick = {
                if (destination != null) {
                    if (apps.size == 1) context.startExternalNav(apps[0], destination.point.lat, destination.point.lon)
                    else onOpenMenu()
                }
            },
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                stringResource(R.string.open_external_nav),
                tint = MapPanelText,
                modifier = Modifier.size(22.dp),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
            apps.forEach { app ->
                DropdownMenuItem(
                    text = { Text(app.label, fontSize = 20.sp) },
                    modifier = Modifier.heightIn(min = 64.dp),
                    onClick = {
                        onDismissMenu()
                        destination?.let { context.startExternalNav(app, it.point.lat, it.point.lon) }
                    },
                )
            }
        }
    }
}

@Composable
private fun SavePlaceAction(saved: Boolean, onSave: () -> Unit, modifier: Modifier = Modifier) {
    RouteAction(
        label = stringResource(if (saved) R.string.save_place_saved else R.string.save_place_label),
        tint = Color.White,
        labelTag = "map-save-action-label",
        modifier = modifier.testTag("map-save-action"),
        onClick = onSave,
    ) {
        Icon(
            if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            null,
            tint = if (saved) DeckColors.Orange else MapPanelText,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Real 72 dp disabled Start target: no click action, disabled semantics, no shared PillButton change. */
@Composable
private fun CachedStartDisabled(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.defaultMinSize(minHeight = 72.dp).clip(RoundedCornerShape(36.dp))
            .background(DeckColors.Green.copy(alpha = 0.40f))
            // One disabled semantics node: no extra Text child activation target and no click/keyboard action.
            .semantics(mergeDescendants = true) { disabled() },
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.start), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.Black.copy(alpha = 0.65f))
    }
}

/** Missing/no-route cached trip: an honest notice, no empty false "ready" state and no Start action. */
@Composable
internal fun CachedRouteNeedsNetworkNotice(onRetry: (() -> Unit)? = null) {
    GlassPanel(Modifier.fillMaxWidth().testTag("cached-route-needs-network")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.cached_route_needs_refresh), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = DeckColors.Orange)
            // No fake target when the route-owner retry API is not wired.
            if (onRetry != null) {
                PillButton(
                    stringResource(R.string.cached_route_refresh), DeckColors.RouteBlue, onRetry,
                    Modifier.fillMaxWidth().testTag("cached-route-retry"),
                    minHeight = 64.dp,
                )
            }
        }
    }
}

/**
 * An alternative-route choice. Duration and distance get their own lines instead of one
 * ellipsised sentence: three weighted chips on a narrow landscape panel clipped labels such as
 * "19 dk · 6,1 km (+2)" to an ambiguous "19 dk ...". The chip grows with the font scale, keeps a
 * 68 dp minimum target and exposes the selected state like the shared OptionChip.
 */
@Composable
private fun RouteChoiceChip(
    duration: String,
    distance: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = stringResource(if (selected) R.string.map_state_on else R.string.map_state_off)
    Column(
        modifier = modifier.heightIn(min = 70.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color(0xFF123C6A) else Color(0xFF202B39))
            .border(if (selected) 2.dp else 1.dp, if (selected) MapAccent else MapDivider, RoundedCornerShape(16.dp))
            .semantics { role = Role.Switch; stateDescription = state }
            .hapticClickable(haptic = RideHaptic.Select, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MapAccent, modifier = Modifier.size(17.dp))
            }
            Text(
                duration,
                fontSize = cappedSp(17f, 1.35f),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            distance,
            fontSize = cappedSp(14f, 1.4f),
            lineHeight = cappedSp(18f, 1.4f),
            color = if (selected) Color.White else MapPanelText,
            textAlign = TextAlign.Center,
        )
    }
}

/** A toggle that reads like a button: filled blue with a check when on. At least 56dp tall. */
@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val state = stringResource(if (selected) R.string.map_state_on else R.string.map_state_off)
    Row(
        modifier = modifier.height(64.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color(0xFF123C6A) else MapSurface)
            .border(1.dp, if (selected) MapAccent else Color.Transparent, RoundedCornerShape(16.dp))
            .semantics { role = Role.Switch; stateDescription = state }
            .hapticClickable(haptic = RideHaptic.Select, onClick = onClick).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Confirmation before ending an active ride or guidance. Both the guiding trip bar and the arrival
 * card route their stop action through this dialog, including while the input is motion-locked.
 */
@Composable
internal fun StopConfirmDialog(visible: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    if (!visible || LocalSosActive.current) return
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.testTag("stop-confirm-dialog"),
        containerColor = LocalDeckPalette.current.card,
        titleContentColor = LocalDeckPalette.current.text,
        textContentColor = LocalDeckPalette.current.textSecondary,
        title = {
            Text(stringResource(R.string.stop_confirm_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Text(stringResource(R.string.stop_confirm_message))
        },
        confirmButton = {
            PillButton(
                text = stringResource(R.string.stop_confirm_action),
                color = DeckColors.EndRed,
                onClick = onConfirm,
                modifier = Modifier.testTag("stop-confirm"),
                horizontalPadding = 20.dp,
                minHeight = 64.dp,
                singleLine = true,
            )
        },
        dismissButton = {
            PillButton(
                text = stringResource(R.string.stop_confirm_cancel),
                color = LocalDeckPalette.current.cardHigh,
                onClick = onCancel,
                modifier = Modifier.testTag("stop-cancel"),
                textColor = LocalDeckPalette.current.text,
                horizontalPadding = 20.dp,
                minHeight = 64.dp,
                singleLine = true,
            )
        },
    )
}

@Composable
internal fun ArrivedCard(
    next: Place?, onContinue: () -> Unit, onDone: () -> Unit, locked: Boolean = false,
    destination: Place? = null,
) {
    GlassPanel(Modifier.fillMaxWidth().testTag("map-arrived-card")) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, null, tint = MapMint, modifier = Modifier.size(44.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(if (next != null) R.string.stop_arrived else R.string.arrived),
                        fontSize = cappedSp(22f, 1.4f), lineHeight = cappedSp(26f, 1.4f),
                        fontWeight = FontWeight.Bold, color = Color.White)
                    destination?.name?.takeIf { it.isNotBlank() }?.let { name ->
                        Text(name, fontSize = 17.sp, color = MapPanelText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (next != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Flag, null, tint = MapAccent, modifier = Modifier.size(22.dp))
                    Text(next.name, fontSize = 17.sp, color = MapPanelText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (locked) Text(stringResource(R.string.map_edit_parked), fontSize = 15.sp, color = DeckColors.Orange)
                else PillButton(
                    stringResource(R.string.continue_trip), DeckColors.RouteBlue, onContinue, Modifier.fillMaxWidth(),
                    textColor = Color.White, minHeight = 64.dp,
                )
                PillButton(
                    stringResource(R.string.finish), DeckColors.PanelHigh, onDone, Modifier.fillMaxWidth(),
                    textColor = Color.White, minHeight = 64.dp,
                )
            } else {
                PillButton(
                    stringResource(R.string.ok), DeckColors.RouteBlue, onDone, Modifier.fillMaxWidth(),
                    textColor = Color.White, minHeight = 64.dp,
                )
            }
        }
    }
}

/** Fuel stations around the driver, or along the road ahead while guiding. */
@Composable
internal fun FuelPanel(
    fuel: FuelUi,
    guiding: Boolean,
    onGo: (Place) -> Unit,
    onAddStop: (Place) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    detourStation: Place? = null,
    detourQuote: DetourQuoteUi? = null,
    onSelectDetourStation: ((Place) -> Unit)? = null,
    onCalculateDetour: ((Place) -> Unit)? = null,
    onCloseDetour: () -> Unit = {},
    locked: Boolean = false,
    viewOnly: Boolean = false,
) {
    GlassPanel(Modifier.fillMaxWidth().testTag("map-fuel-panel")) {
        val header: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.LocalGasStation, null, tint = MapAccent, modifier = Modifier.size(32.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.fuel_title),
                        fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    )
                    Text(
                        stringResource(if (fuel.alongRoute) R.string.fuel_ahead else R.string.fuel_nearby),
                        fontSize = 14.sp, color = MapPanelText,
                    )
                }
                Box(Modifier.size(64.dp).hapticClickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.message_dismiss), tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // On short guidance screens the trip bar leaves too little room for a fixed header.
            val scrollHeader = maxHeight < 180.dp
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!scrollHeader) header()
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).testTag("map-fuel-list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (scrollHeader) item { header() }
                    if (fuel.loading) {
                        item { Text(stringResource(R.string.fuel_searching), fontSize = 15.sp, color = MapPanelText) }
                        return@LazyColumn
                    }
                    if (fuel.error != null) {
                        item { Text(fuel.error, fontSize = 15.sp, color = DeckColors.Orange) }
                        item {
                            PillButton(
                                stringResource(R.string.retry), DeckColors.RouteBlue, onRetry, Modifier.fillMaxWidth(),
                                textColor = Color.White, minHeight = 64.dp,
                            )
                        }
                        return@LazyColumn
                    }
                    if (!locked && guiding && detourStation != null && detourQuote != null) {
                        item { FuelDetourQuote(detourStation, detourQuote, onCloseDetour) }
                        return@LazyColumn
                    }
                    if (locked) {
                        item { Text(stringResource(R.string.map_edit_parked), fontSize = 14.sp, color = DeckColors.Orange) }
                    } else if (guiding && detourStation == null && onSelectDetourStation != null && onCalculateDetour != null) {
                        item { Text(stringResource(R.string.map_detour_hint), fontSize = 14.sp, color = MapPanelText) }
                    }
                    items(fuel.stations) { station ->
                        val namedPlace = station.place.copy(
                            name = station.place.name.ifBlank { stringResource(R.string.fuel_unnamed) },
                        )
                        FuelRow(
                            station = station,
                            guiding = guiding,
                            locked = locked || viewOnly,
                            selected = !locked && guiding && detourStationKey(detourStation) == detourStationKey(namedPlace),
                            onSelect = onSelectDetourStation.takeIf { guiding && !locked },
                            onGo = onGo,
                            onAddStop = onAddStop,
                            onCalculateDetour = onCalculateDetour,
                        )
                    }
                }
            }
        }
    }
}

/** Stable UI identity: exact point plus normalized display name. */
internal fun detourStationKey(place: Place?): String? = place?.let {
    "%.6f,%.6f".format(Locale.ROOT, it.point.lat, it.point.lon) + "|" + it.name.trim().lowercase(Locale.ROOT)
}

/** Only the quote belonging to the explicitly selected station may be shown. */
internal fun detourQuoteForSelection(station: Place?, ui: DetourQuoteUi?): DetourQuoteUi? =
    ui?.takeIf { detourStationKey(station) != null && detourStationKey(it.station) == detourStationKey(station) }

@Composable
private fun FuelRow(
    station: FuelStation,
    guiding: Boolean,
    locked: Boolean,
    selected: Boolean,
    onSelect: ((Place) -> Unit)?,
    onGo: (Place) -> Unit,
    onAddStop: (Place) -> Unit,
    onCalculateDetour: ((Place) -> Unit)?,
) {
    val name = station.place.name.ifBlank { stringResource(R.string.fuel_unnamed) }
    val place = station.place.copy(name = name)
    val surface = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(if (selected) Color(0xFF163965) else Color(0xFF202B39))
        .then(if (selected) Modifier.border(1.5.dp, MapAccent, RoundedCornerShape(16.dp)) else Modifier)
    val summary: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier.heightIn(min = 64.dp)
                .then(if (onSelect != null) Modifier.semantics { this.selected = selected }
                    .clickable { onSelect(place) } else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatDistance(station.distanceM)} · ${stringResource(R.string.map_station_distance)}",
                fontSize = 14.sp, lineHeight = 18.sp, color = MapPanelText)
            if (place.detail.isNotBlank()) {
                Text(place.detail, fontSize = 13.sp, color = MapPanelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (locked) {
        summary(surface)
    } else if (guiding) {
        Column(surface) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                summary(Modifier.weight(1f))
                PillButton(
                    stringResource(R.string.fuel_add_stop), DeckColors.RouteBlue, { onAddStop(place) },
                    Modifier.padding(6.dp).widthIn(min = 64.dp),
                    textColor = Color.White, horizontalPadding = 12.dp, minHeight = 64.dp, fontSize = cappedSp(16f, maxScale = 1.35f),
                )
            }
            if (selected && onCalculateDetour != null) {
                PillButton(
                    stringResource(R.string.detour_calculate), DeckColors.PanelHigh, { onCalculateDetour(place) },
                    Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                    textColor = Color.White, horizontalPadding = 12.dp, minHeight = 64.dp, fontSize = cappedSp(16f, maxScale = 1.35f),
                )
            }
        }
    } else {
        Row(surface, verticalAlignment = Alignment.CenterVertically) {
            summary(Modifier.weight(1f))
            PillButton(
                stringResource(R.string.fuel_go), DeckColors.RouteBlue, { onGo(place) },
                Modifier.padding(6.dp).widthIn(min = 64.dp),
                textColor = Color.White, horizontalPadding = 14.dp, minHeight = 64.dp, fontSize = cappedSp(16f, maxScale = 1.35f),
            )
        }
    }
}

@Composable
internal fun FuelDetourQuote(station: Place, ui: DetourQuoteUi, onClose: () -> Unit) {
    val quote = ui.quote
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("map-detour-quote"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(station.name.ifBlank { stringResource(R.string.fuel_unnamed) }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        when {
            ui.loading -> {
                Text(stringResource(R.string.searching), fontSize = 14.sp, color = MapPanelText)
                PillButton(stringResource(R.string.cancel), DeckColors.PanelHigh, onClose, Modifier.fillMaxWidth(), textColor = Color.White, minHeight = 64.dp)
            }
            quote?.status == DetourStatus.AVAILABLE -> {
                Text(
                    stringResource(
                        R.string.detour_available_fmt,
                        detourDistanceLabel(quote.extraDistanceM),
                        detourDurationLabel(LocalContext.current, quote.extraTimeS),
                    ),
                    fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DeckColors.Green,
                )
                Text(
                    stringResource(R.string.detour_snapshot_tolerance, DetourContext.ORIGIN_TOLERANCE_M.toInt()),
                    fontSize = 13.sp, color = MapPanelText,
                )
                PillButton(stringResource(R.string.cancel), DeckColors.PanelHigh, onClose, Modifier.fillMaxWidth(), textColor = Color.White, minHeight = 64.dp)
            }
            quote != null -> {
                Text(
                    stringResource(
                        if (quote.reason == DetourUnavailableReason.MOTION_LOCKED) R.string.detour_stationary_only else R.string.detour_unavailable
                    ),
                    fontSize = 14.sp, color = DeckColors.Orange,
                )
                PillButton(stringResource(R.string.cancel), DeckColors.PanelHigh, onClose, Modifier.fillMaxWidth(), textColor = Color.White, minHeight = 64.dp)
            }
        }
    }
}

/** Detour deltas must show real zero, unlike the dashboard's minimum 10 m/1 min display. */
private fun detourDistanceLabel(meters: Double): String =
    if (meters <= 0.0) "0 m" else formatDistance(meters.roundToInt())

private fun detourDurationLabel(context: Context, seconds: Double): String =
    if (seconds <= 0.0) "0 ${context.getString(R.string.unit_minute)}" else formatDuration(context, seconds.roundToInt())

/** Shows how close the turn is over its last stretch; further away an empty bar would say nothing. */
private const val APPROACH_BAR_M = 500f

@Composable
internal fun ManeuverBanner(ui: NavUi) {
    val route = ui.route ?: return
    val maneuver = route.maneuvers.getOrNull(ui.maneuverIndex) ?: return
    val following = route.maneuvers.getOrNull(ui.maneuverIndex + 1)?.takeIf { it.type !in 4..7 && maneuver.lengthM < 400 }
    val approach = (1f - ui.distToNextM / APPROACH_BAR_M).coerceIn(0f, 1f)
    val scroll = rememberScrollState()
    LaunchedEffect(route, ui.maneuverIndex) { if (scroll.value != 0) scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxWidth().shadow(8.dp, PanelShape)
            .background(GuidanceBlue).border(1.dp, Color(0x34FFFFFF), PanelShape)
            .verticalScroll(scroll).testTag("map-maneuver-banner"),
    ) {
        Column(
            Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                if (approach > 0f) {
                    // Keep the distance cue with the current manoeuvre, above the following turn.
                    val inset = 19.dp.toPx()
                    val y = size.height - 10.dp.toPx()
                    val end = inset + (size.width - 2 * inset) * approach
                    drawLine(Color(0x46FFFFFF), Offset(inset, y), Offset(size.width - inset, y), 4.dp.toPx(), StrokeCap.Round)
                    drawLine(Color(0xFF92E8FF), Offset(inset, y), Offset(end, y), 4.dp.toPx(), StrokeCap.Round)
                    drawCircle(Color.White, 3.dp.toPx(), Offset(end, y))
                }
            }.padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TurnArrow(maneuver, 76.dp)
                TurnHeadline(maneuver, ui.distToNextM, distanceSize = cappedSp(42f, 1.4f), textSize = 19.sp,
                    modifier = Modifier.weight(1f), arrivingAt = ui.arrivingAt())
            }
            LaneRow(maneuver.lanes, ui.distToNextM, Modifier.align(Alignment.CenterHorizontally))
        }
        if (following != null) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF0B3268))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.then_label), fontSize = cappedSp(15f, 1.4f), fontWeight = FontWeight.Medium, color = Color(0xFFB9DCFF))
                Icon(maneuverIcon(following.type), null, tint = Color.White, modifier = Modifier.size(28.dp))
                val next = turnLabel(following)
                Text(
                    modifier = Modifier.weight(1f).clearAndSetSemantics {
                        contentDescription = following.instruction.trimEnd('.')
                    },
                    text = next.text ?: next.plates.joinToString(" "), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The arrow of a turn; at a roundabout the exit to take is written inside it. */
@Composable
internal fun TurnArrow(maneuver: Maneuver, size: Dp) {
    Box(contentAlignment = Alignment.Center) {
        if (maneuver.type == 10 || maneuver.type == 15) {
            // A wide, radiused bend and a solid arrowhead remain visible at dashboard distance.
            Canvas(Modifier.size(size)) {
                val unit = this.size.minDimension / 76f
                scale(if (maneuver.type == 15) -unit else unit, unit, pivot = Offset.Zero) {
                    val x = if (maneuver.type == 15) -76f else 0f
                    val shaft = Path().apply {
                        moveTo(x + 16, 65f)
                        lineTo(x + 16, 39f)
                        quadraticTo(x + 16, 23f, x + 32, 23f)
                        lineTo(x + 51, 23f)
                    }
                    drawPath(shaft, Color.White, style = Stroke(10f, cap = StrokeCap.Round))
                    val head = Path().apply {
                        moveTo(x + 49, 7f)
                        lineTo(x + 68, 23f)
                        lineTo(x + 49, 39f)
                        close()
                    }
                    drawPath(head, Color.White)
                    drawPath(head, Color.White, style = Stroke(3f, join = StrokeJoin.Round))
                }
            }
        } else {
            Icon(maneuverIcon(maneuver.type), null, tint = Color.White, modifier = Modifier.size(size))
        }
        if (maneuver.roundaboutExit > 0) {
            Text("${maneuver.roundaboutExit}", fontSize = cappedSp(size.value * 0.3f), fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
private fun TripBar(ui: NavUi, onStop: () -> Unit) {
    val context = LocalContext.current
    val now by rememberNowMs()
    val eta = DateFormat.getTimeFormat(context).format(Date(now + ui.remainingS * 1000L))
    val duration = formatDuration(context, ui.remainingS)
    val distance = formatDistance(ui.remainingM)
    val timeColor = if (ui.etaDrift) DeckColors.Orange else MapMint
    BoxWithConstraints(Modifier.fillMaxWidth().panelSurface().padding(8.dp).testTag("map-trip-bar")) {
        val columns = maxWidth >= 320.dp && LocalDensity.current.fontScale <= 1.25f &&
            duration.length <= 6 && distance.length <= 6 && eta.length <= 5
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (columns) {
                TripMetric(eta, R.string.panel_arrival, Modifier.weight(1f), timeColor)
                TripDivider()
                TripMetric(duration, R.string.panel_duration, Modifier.weight(1f))
                TripDivider()
                TripMetric(distance, R.string.panel_left, Modifier.weight(1.12f))
            } else {
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text(stringResource(R.string.arrival_fmt, eta), fontSize = cappedSp(20f), fontWeight = FontWeight.Bold,
                        color = timeColor, maxLines = 2, lineHeight = cappedSp(23f))
                    Text("$duration · $distance", fontSize = cappedSp(15f), lineHeight = cappedSp(18f),
                        color = MapPanelText, maxLines = 2)
                }
            }
            Column(
                Modifier.widthIn(min = 68.dp).heightIn(min = 64.dp).clip(RoundedCornerShape(17.dp))
                    .background(Color(0xFF52202A)).border(1.dp, Color(0x66FF7777), RoundedCornerShape(17.dp))
                    .testTag("map-trip-finish").pressClickable(onClick = onStop).padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Rounded.Stop, null, tint = Color(0xFFFF8587), modifier = Modifier.size(28.dp))
                Text(stringResource(R.string.finish), color = Color.White, fontSize = cappedSp(15f),
                    fontWeight = FontWeight.SemiBold, lineHeight = cappedSp(18f))
            }
        }
    }
}

@Composable
private fun TripMetric(value: String, label: Int, modifier: Modifier, tint: Color = Color.White) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        val size = cappedSp(if (value.length > 5) 18f else 21f, maxScale = 1.08f)
        Text(value, fontSize = size, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = tint, maxLines = 1)
        Text(stringResource(label), color = MapPanelText, fontSize = cappedSp(13f), fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TripDivider() {
    Box(Modifier.width(1.dp).height(32.dp).background(MapDivider))
}

@Composable
internal fun RouteDestination(ui: NavUi) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(GuidanceBlue)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.MyLocation, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Text(ui.destination?.name ?: stringResource(R.string.nav_title), color = Color.White,
            fontSize = cappedSp(19f), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Chip(text: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(16.dp)).background(MapPanelColor)
            // Long provider/voice text stays complete (and in semantics); the bounded chip scrolls instead of
            // eliding it, and it stays a passive status label with no new action.
            .heightIn(max = 140.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("map-status-chip"),
    ) {
        // A changing reroute/error line: announce it once when it appears, never on every frame.
        // Keep the live region on the text, not merged into the chip: merging would make the
        // semantics node report the full unclipped text height instead of the 140 dp viewport.
        Text(
            text, fontSize = 15.sp, color = color, fontWeight = FontWeight.Medium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/**
 * One status line under the map panel: a re-route in flight wins, then the degraded-guidance note,
 * then any other error. During guidance the error always shows; while idle it shows whenever the
 * panel on screen has no error line of its own (search prints it inside the panel).
 */
@Composable
internal fun MapStatusChips(
    rerouting: Boolean,
    degraded: Boolean,
    error: String?,
    navigating: Boolean,
    /** True when the idle panels without their own error line (preview, chooser, fuel) are showing. */
    idleError: Boolean = false,
    slowdownS: Int = 0,
    historyDelayS: Int = 0,
) {
    when {
        rerouting -> Chip(stringResource(R.string.rerouting_chip), DeckColors.Orange)
        degraded -> Chip(stringResource(R.string.reroute_unavailable_chip), DeckColors.Red)
        error != null && (navigating || idleError) -> Chip(error, DeckColors.Orange)
        navigating && slowdownS >= 60 -> Chip(
            stringResource(R.string.route_current_slowdown, formatDuration(LocalContext.current, slowdownS)),
            DeckColors.Orange,
        )
        navigating && historyDelayS >= 60 -> Chip(
            stringResource(R.string.route_history_eta_chip, formatDuration(LocalContext.current, historyDelayS)),
            DeckColors.Orange,
        )
    }
}

@Composable
private fun RoundIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(68.dp).clip(CircleShape).background(MapPanelColor)
            .border(1.dp, Color(0x26FFFFFF), CircleShape).hapticClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = Color.White, modifier = Modifier.size(28.dp)) }
}

@Composable
internal fun SpeedChip(shown: Int?, over: Boolean, lowPower: Boolean = false, fixIntervalMs: Int? = null) {
    val digit = rememberSpeedDigit(shown, lowPower, fixIntervalMs)
    val value = if (digit != null) Units.speed(digit).toString() else "--"
    val unit = stringResource(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit)
    val description = stringResource(R.string.speed_readout_desc, value, unit)
    val overState = stringResource(R.string.speed_over_state)
    Column(
        modifier = Modifier.size(72.dp).clip(CircleShape).background(MapPanelColor).border(1.dp, Color(0x26FFFFFF), CircleShape)
            // The number and unit are one readout for TalkBack, not two separate labels.
            .clearAndSetSemantics {
                contentDescription = description
                if (over) stateDescription = overState
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The 72 dp circle has a fixed budget: both lines follow the font scale only up to 115%,
        // so a 200% font cannot clip them inside the circle.
        Text(value, fontSize = cappedSp(26f, maxScale = 1.15f), fontWeight = FontWeight.Bold, color = if (shown == null) DeckColors.Gray else if (over) DeckColors.Red else Color.White)
        Text(unit, fontSize = cappedSp(11f, maxScale = 1.15f), color = DeckColors.Gray)
    }
}

fun formatDistance(meters: Int): String = Units.distance(meters)

fun formatDuration(context: Context, seconds: Int): String {
    val minutes = (seconds + 30) / 60
    val h = context.getString(R.string.unit_hour)
    val m = context.getString(R.string.unit_minute)
    return if (minutes >= 60) "${minutes / 60} $h ${"%02d".format(minutes % 60)} $m" else "${maxOf(minutes, 1)} $m"
}

/** Swaps the position marker image in place when the driver picks another look. */
@Composable
internal fun MarkerRefresh(map: MapLibreMap?, styleReady: Boolean) {
    val look by MarkerStyle.look.collectAsStateWithLifecycle()
    LaunchedEffect(map, styleReady, look) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        style.addImage(ME_ARROW_IMAGE, markerBitmap(look), false)
    }
}
