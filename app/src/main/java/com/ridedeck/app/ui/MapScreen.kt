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
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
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

private const val SAVED_SPOT_M = 30.0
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
internal val MapPanelColor = Color(0xF5101114)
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
                MapStatusChips(
                    rerouting = ui.rerouting,
                    degraded = ui.guidanceDegraded,
                    error = ui.error,
                    navigating = ui.navigating,
                    idleError = !searchPanelShowing,
                )
                if (!online && herePoint != null && !com.ridedeck.app.data.OfflinePlan.covered(offlineAreas, herePoint)) {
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
                    next = ui.finalDestination,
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
    val path = Path().apply {
        moveTo(24f, 2f)
        lineTo(44f, 54f)
        lineTo(24f, 44f)
        lineTo(4f, 54f)
        close()
    }
    Canvas(bitmap).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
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
private fun GlassPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MapPanelColor)
            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(22.dp))
            .padding(14.dp)
    ) { content() }
}

@Composable
internal fun SearchPanel(
    ui: NavUi,
    locked: Boolean,
    typing: Boolean,
    onFocus: () -> Unit,
    onSearch: () -> Unit,
    places: List<SavedPlace>,
    onSelect: (Place) -> Unit,
    onSave: (Place) -> Unit,
    onRemovePlace: (SavedPlace) -> Unit,
    recents: List<Place>,
    onClearRecents: () -> Unit,
    onSuggestion: (String) -> Unit,
    /** Where the driver is, for the distance beside each result; null hides the distances. */
    here: GeoPoint? = null,
    onUndoClearRecents: (List<Place>) -> Unit = {},
) {
    // Delete immediately. Only this in-memory copy expires, even if the lazy row scrolls away.
    var undo by remember(locked) { mutableStateOf<List<Place>?>(null) }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(RECENTS_UNDO_MS)
            undo = null
        }
    }
    GlassPanel(Modifier.fillMaxWidth().testTag("map-search-panel")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // The query is typed on the app's own keyboard; this box just shows it and opens the keyboard.
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(DeckColors.PanelHigh)
                    .hapticClickable(enabled = !locked, onClick = onFocus).padding(start = 14.dp, end = if (ui.query.isNotEmpty()) 0.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = MapPanelText, modifier = Modifier.size(26.dp))
                Box(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
                    if (ui.query.isEmpty()) Text(stringResource(R.string.where_to), fontSize = 20.sp, color = MapPanelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    else Text(ui.query + if (typing) "▏" else "", fontSize = 20.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (ui.query.isNotEmpty()) {
                    Box(
                        modifier = Modifier.padding(start = 8.dp).heightIn(min = 64.dp).widthIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (locked) DeckColors.Gray else DeckColors.RouteBlue)
                            .pressClickable(enabled = !locked, onClick = onSearch).padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(R.string.search), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                }
            }
            // The query stays pinned; one lazy list below it keeps large result sets cheap and scrollable.
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).testTag("map-search-results"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (ui.loading) {
                    item { Text(stringResource(R.string.route_computing), fontSize = 15.sp, color = MapPanelText) }
                } else if (ui.searching) {
                    item { Text(stringResource(R.string.searching), fontSize = 15.sp, color = MapPanelText) }
                } else if (ui.error != null) {
                    item { Text(ui.error, fontSize = 15.sp, color = DeckColors.Orange) }
                }
                if (locked) {
                    item { Text(stringResource(R.string.map_edit_parked), fontSize = 14.sp, color = DeckColors.Orange) }
                    return@LazyColumn
                }
                val suggestion = ui.suggestion
                if (suggestion != null && ui.results.isEmpty() && !ui.searching) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(DeckColors.PanelHigh)
                                .pressClickable(enabled = !locked, onClick = { onSuggestion(suggestion) }).padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text(stringResource(R.string.did_you_mean_fmt, suggestion), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                    }
                }
                val resultsFor = ui.resultsFor
                if (resultsFor != null && ui.results.isNotEmpty()) {
                    item {
                        Text(stringResource(R.string.search_results_for_fmt, resultsFor), fontSize = 14.sp, color = MapPanelText)
                    }
                }
                if (ui.results.isEmpty() && !ui.loading) {
                    if (places.isNotEmpty()) item { SavedTiles(places, onGo = onSelect, onRemove = onRemovePlace) }
                    if (undo != null || recents.isNotEmpty()) item {
                        RecentTiles(
                            recents, onGo = onSelect, canUndo = undo != null,
                            here = here,
                            onClear = {
                                undo = recents.toList()
                                onClearRecents()
                            },
                            onUndo = {
                                undo?.let { snapshot ->
                                    undo = null
                                    onUndoClearRecents(snapshot)
                                }
                            },
                        )
                    }
                    if (!ui.searching) {
                        item {
                            Text(
                                stringResource(when {
                                    ui.error != null -> R.string.hint_long_press
                                    ui.query.isNotBlank() -> R.string.map_search_again
                                    places.isEmpty() -> R.string.saved_hint
                                    else -> R.string.hint_long_press
                                }),
                                fontSize = 14.sp, color = MapPanelText,
                            )
                        }
                    }
                }
                items(ui.results) { place ->
                    val saved = places.any { Geo.distance(it.place.point, place.point) < SAVED_SPOT_M }
                    val saveAction = stringResource(if (saved) R.string.save_place_remove_desc else R.string.save_place_add_desc)
                    val saveState = stringResource(if (saved) R.string.map_state_on else R.string.map_state_off)
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(DeckColors.PanelHigh),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).heightIn(min = 64.dp)
                                .hapticClickable(haptic = RideHaptic.Select) { onSelect(place) }
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(place.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (place.detail.isNotBlank()) {
                                    Text(place.detail, fontSize = 14.sp, color = MapPanelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (here != null) {
                                Text(
                                    formatDistance(Geo.distance(here, place.point).toInt()),
                                    fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MapPanelText,
                                    maxLines = 1, textAlign = TextAlign.End,
                                    modifier = Modifier.widthIn(min = 56.dp),
                                )
                            }
                        }
                        Box(
                            Modifier.size(64.dp).hapticClickable(haptic = RideHaptic.Select) { onSave(place) }
                                .semantics {
                                    contentDescription = saveAction
                                    stateDescription = saveState
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder, null,
                                tint = if (saved) DeckColors.Orange else MapPanelText, modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val RECENTS_UNDO_MS = 5_000L

@Composable
private fun RecentTiles(
    recents: List<Place>,
    onGo: (Place) -> Unit,
    canUndo: Boolean,
    onClear: () -> Unit,
    onUndo: () -> Unit,
    here: GeoPoint? = null,
) {
    if (canUndo) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(DeckColors.PanelHigh)
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.recents_cleared_undo), fontSize = 15.sp, color = MapPanelText, modifier = Modifier.weight(1f))
            PillButton(
                stringResource(R.string.recents_undo), DeckColors.RouteBlue, onUndo, Modifier.widthIn(min = 64.dp),
                textColor = Color.White, minHeight = 64.dp, horizontalPadding = 16.dp, fontSize = 15.sp, haptic = RideHaptic.Confirm,
            )
        }
        return
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        recents.forEach { place ->
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(DeckColors.PanelHigh)
                    .pressClickable(onClick = { onGo(place) }).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    place.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (here != null) {
                    Text(
                        formatDistance(Geo.distance(here, place.point).toInt()),
                        fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MapPanelText,
                        maxLines = 1, textAlign = TextAlign.End,
                    )
                }
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(16.dp))
                .pressClickable(haptic = RideHaptic.Reject, onClick = onClear).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.recents_clear), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MapPanelText) }
    }
}

/** Home, work and favorites as big tiles: one tap to route, a visible X opens the remove confirmation. */
@Composable
private fun SavedTiles(places: List<SavedPlace>, onGo: (Place) -> Unit, onRemove: (SavedPlace) -> Unit) {
    var confirm by remember { mutableStateOf<SavedPlace?>(null) }
    val removeLabel = stringResource(R.string.delete_place_action)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(places) { sp ->
            Row(
                modifier = Modifier.heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
                    .background(DeckColors.PanelHigh)
                    .hapticClickable(haptic = RideHaptic.Select) { onGo(sp.place) }
                    .padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when (sp.kind) {
                        PlaceKind.HOME -> Icons.Rounded.Home
                        PlaceKind.WORK -> Icons.Rounded.Work
                        PlaceKind.FAVORITE -> Icons.Rounded.Star
                    },
                    null, tint = Color.White, modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.padding(start = 10.dp).widthIn(max = 130.dp)) {
                    Text(
                        savedLabel(sp),
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    // Home/Work show their address.
                    val sub = when (sp.kind) { PlaceKind.HOME, PlaceKind.WORK -> sp.place.name; PlaceKind.FAVORITE -> "" }
                    if (sub.isNotBlank()) {
                        Text(sub, fontSize = 13.sp, color = MapPanelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // A visible 64 dp delete target instead of the hidden long press; the removal itself
                // still needs the confirmation dialog below.
                Box(
                    modifier = Modifier.size(64.dp).hapticClickable(haptic = RideHaptic.Reject) { confirm = sp },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, removeLabel, tint = MapPanelText, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
    val pending = confirm
    if (pending != null && !LocalSosActive.current) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = LocalDeckPalette.current.card,
            titleContentColor = LocalDeckPalette.current.text,
            textContentColor = LocalDeckPalette.current.textSecondary,
            title = {
                Text(stringResource(R.string.delete_place_confirm_title), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(savedLabel(pending))
            },
            confirmButton = {
                PillButton(
                    text = stringResource(R.string.delete_place_action),
                    color = DeckColors.EndRed,
                    onClick = {
                        onRemove(pending)
                        confirm = null
                    },
                    textColor = Color.White,
                    horizontalPadding = 20.dp,
                    minHeight = 64.dp,
                    singleLine = true,
                )
            },
            dismissButton = {
                PillButton(
                    text = stringResource(R.string.stop_confirm_cancel),
                    color = LocalDeckPalette.current.cardHigh,
                    onClick = { confirm = null },
                    textColor = LocalDeckPalette.current.text,
                    horizontalPadding = 20.dp,
                    minHeight = 64.dp,
                    singleLine = true,
                )
            },
        )
    }
}

@Composable
private fun savedLabel(sp: SavedPlace): String = when (sp.kind) {
    PlaceKind.HOME -> stringResource(R.string.saved_home)
    PlaceKind.WORK -> stringResource(R.string.saved_work)
    PlaceKind.FAVORITE -> sp.place.name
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
                        .background(DeckColors.PanelHigh).pressClickable(onClick = { onPick(kind) })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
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
    val eta = DateFormat.getTimeFormat(context).format(Date(now + route.durationS.toLong() * 1000))
    GlassPanel(Modifier.fillMaxWidth().testTag("map-route-card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          // Everything but Start / Cancel scrolls, so the primary actions stay reachable on a short screen.
          Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ui.destination?.name.orEmpty(), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (ui.loading) {
                    Text(stringResource(R.string.route_updating), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.Bottom) {
                        Text(formatDuration(context, route.durationS.toInt()), fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            "${formatDistance(route.distanceM.toInt())} · ${stringResource(R.string.arrival_fmt, eta)}",
                            fontSize = 17.sp, lineHeight = 26.sp, color = MapPanelText,
                        )
                    }
                }
                if (route.hasToll && !ui.loading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Toll, null, tint = MapPanelText, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.route_has_toll), fontSize = 15.sp, color = MapPanelText)
                }
            }
            if (ui.choices.size > 1 && !ui.cachedPreview && !locked) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.choices.forEachIndexed { i, r ->
                        val delta = (r.durationS - ui.choices.first().durationS).toInt() / 60
                        RouteChoiceChip(
                            duration = formatDuration(context, r.durationS.toInt()),
                            distance = formatDistance(r.distanceM.toInt()) +
                                if (i > 0 && delta != 0) " (${if (delta > 0) "+" else ""}$delta)" else "",
                            selected = r === route,
                            onClick = { onChoose(i) },
                            modifier = Modifier.weight(1f),
                        )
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
                        else -> PillButton(stringResource(R.string.start), DeckColors.Green, onStart, target)
                    }
                }
                if (maxWidth >= 200.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        primary(Modifier.weight(2f))
                        PillButton(stringResource(R.string.cancel), DeckColors.PanelHigh, onCancel, Modifier.weight(1f), horizontalPadding = 8.dp)
                    }
                } else {
                    // Very narrow multi-window widths: keep both primary targets >=64 dp and scroll to them
                    // instead of squeezing the weighted row under the large touch size.
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        primary(Modifier.widthIn(min = 112.dp))
                        PillButton(stringResource(R.string.cancel), DeckColors.PanelHigh, onCancel, Modifier.widthIn(min = 88.dp), horizontalPadding = 8.dp)
                    }
                }
            }
        }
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
            .defaultMinSize(minWidth = 64.dp, minHeight = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(DeckColors.PanelHigh)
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
        modifier = modifier.heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) DeckColors.RouteBlue else DeckColors.PanelHigh)
            .border(1.dp, if (selected) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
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
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Text(
                duration,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            distance,
            fontSize = 12.sp,
            lineHeight = 15.sp,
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
            .background(if (selected) DeckColors.RouteBlue else DeckColors.PanelHigh)
            .border(1.dp, if (selected) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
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
internal fun ArrivedCard(next: Place?, onContinue: () -> Unit, onDone: () -> Unit, locked: Boolean = false) {
    GlassPanel(Modifier.fillMaxWidth().testTag("map-arrived-card")) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(if (next != null) R.string.stop_arrived else R.string.arrived),
                fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White,
            )
            if (next != null) {
                Text(next.name, fontSize = 17.sp, color = MapPanelText, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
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
        .background(if (selected) Color(0xFF182438) else DeckColors.PanelHigh)
        .border(if (selected) 1.5.dp else 0.dp, if (selected) DeckColors.RouteBlue else Color.Transparent, RoundedCornerShape(16.dp))
    val summary: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier.heightIn(min = 64.dp)
                .then(if (onSelect != null) Modifier.semantics { this.selected = selected }
                    .clickable { onSelect(place) } else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatDistance(station.distanceM)} · ${stringResource(R.string.map_station_distance)}", fontSize = 13.sp, color = MapPanelText)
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
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(DeckColors.RouteBlue)
            // Drawn over the bottom padding, so its appearing never moves the text. It stays inside the card: on the
            // edge its white melted into a light map and the card looked cut off.
            .drawWithContent {
                drawContent()
                if (approach > 0f) {
                    val inset = 22.dp.toPx()
                    val y = size.height - 6.dp.toPx()
                    val end = inset + (size.width - 2 * inset) * approach
                    drawLine(Color(0x40FFFFFF), Offset(inset, y), Offset(size.width - inset, y), 4.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, Offset(inset, y), Offset(end, y), 4.dp.toPx(), StrokeCap.Round)
                }
            }
            // A large chosen font can make the full manoeuvre taller than the short panel; keep it readable by scrolling.
            .verticalScroll(rememberScrollState())
            .testTag("map-maneuver-banner"),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TurnArrow(maneuver, 72.dp)
                TurnHeadline(maneuver, ui.distToNextM, distanceSize = cappedSp(38f, 1.5f), textSize = 19.sp, modifier = Modifier.weight(1f), arrivingAt = ui.arrivingAt())
            }
            LaneRow(maneuver.lanes, ui.distToNextM)
        }
        if (following != null) {
            Row(
                Modifier.fillMaxWidth().background(Color(0x40000000)).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.then_label), fontSize = 16.sp, color = Color(0xD9FFFFFF))
                Icon(maneuverIcon(following.type), null, tint = Color.White, modifier = Modifier.size(30.dp))
                val next = turnLabel(following)
                Text(
                    // Heard, not seen, the arrow is missing: a screen reader gets the whole sentence.
                    modifier = Modifier.clearAndSetSemantics { contentDescription = following.instruction.trimEnd('.') },
                    text = next.text ?: next.plates.joinToString(" "), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The arrow of a turn; at a roundabout the exit to take is written inside it. */
@Composable
internal fun TurnArrow(maneuver: Maneuver, size: Dp) {
    Box(contentAlignment = Alignment.Center) {
        Icon(maneuverIcon(maneuver.type), null, tint = Color.White, modifier = Modifier.size(size))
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
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(38.dp)).background(MapPanelColor)
            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(38.dp))
            .padding(start = 24.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).testTag("map-trip-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // Orange when the ride is well off the plan: the time shown is RideDeck's own estimate, not the service's.
            Text(
                stringResource(R.string.arrival_fmt, eta), fontSize = cappedSp(22f), lineHeight = cappedSp(27f), fontWeight = FontWeight.Bold,
                color = if (ui.etaDrift) DeckColors.Orange else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${formatDuration(context, ui.remainingS)} · ${formatDistance(ui.remainingM)}",
                fontSize = cappedSp(17f), lineHeight = cappedSp(21f), color = MapPanelText, maxLines = 2,
            )
        }
        PillButton(
            stringResource(R.string.finish), DeckColors.EndRed, onStop, Modifier.widthIn(min = 104.dp),
            minHeight = 64.dp, horizontalPadding = 14.dp, fontSize = cappedSp(18f),
        )
    }
}

@Composable
internal fun RouteDestination(ui: NavUi) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(DeckColors.RouteBlue)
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
) {
    when {
        rerouting -> Chip(stringResource(R.string.rerouting_chip), DeckColors.Orange)
        degraded -> Chip(stringResource(R.string.reroute_unavailable_chip), DeckColors.Red)
        error != null && (navigating || idleError) -> Chip(error, DeckColors.Orange)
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
