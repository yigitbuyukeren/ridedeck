package com.ridedeck.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridedeck.app.BuildConfig
import com.ridedeck.app.R
import com.ridedeck.app.RideDeckApplication
import com.ridedeck.app.data.*

private val DemoAccent = Color(0xFF84E7D4)
private val DemoInk = Color(0xFF0C1B2B)

@Composable
internal fun SimulationTile(preview: NavUi, isDay: Boolean, lowPower: Boolean) {
    if (!BuildConfig.SIMULATION) return
    val context = LocalContext.current
    var trip by remember { mutableStateOf<Pair<Route, Place>?>(null) }
    val selected = preview.route
    val destination = preview.destination
    val usePreview = selected != null && destination != null && !preview.arrived
    val hint = stringResource(if (usePreview) R.string.sim_preview_hint else R.string.sim_demo_hint)
    Column(
        Modifier.size(68.dp).clip(RoundedCornerShape(18.dp)).background(DemoAccent)
            .testTag("simulation-start").semantics { contentDescription = hint }
            .clickable(role = Role.Button) {
                if (usePreview) {
                    if (selected.isUsable()) trip = selected to destination
                } else trip = sampleDrive(context)
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = DemoInk, modifier = Modifier.size(30.dp))
        Text(stringResource(R.string.sim_demo), color = DemoInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
    val (route, place) = trip ?: return
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { trip = null }
    Dialog(onDismissRequest = { trip = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DemoScreen(route, place, isDay, lowPower) { trip = null }
    }
}

@Composable
private fun DemoScreen(route: Route, place: Place, isDay: Boolean, lowPower: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val app = context.applicationContext as RideDeckApplication
    val shared = app.rideNavigation.voice
    // The demo always auditions the Turkish pack, even on a phone whose app language is English.
    val voice = remember { if (shared.usesKore) shared else Voice(app).apply { applyLanguage("tr-TR") } }
    val drive = remember { SimulatedDrive(route, place, voice, scope, context::getString) }
    val ui by drive.ui.collectAsStateWithLifecycle()
    val fix by drive.location.collectAsStateWithLifecycle()
    DisposableEffect(drive) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        drive.start()
        onDispose {
            drive.stop()
            if (voice !== shared) voice.shutdown()
            view.keepScreenOn = previous
        }
    }
    Row(Modifier.fillMaxSize().background(DemoInk).symmetricSafePadding().testTag("simulation-screen")) {
        Column(
            Modifier.fillMaxWidth(0.4f).widthIn(max = 370.dp).fillMaxHeight().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.sim_label), color = DemoAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(place.name, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                if (ui.arrived) {
                    Text(stringResource(R.string.sim_finish), fontSize = 23.sp, color = Color.White, fontWeight = FontWeight.Bold)
                } else if (ui.navigating) {
                    ManeuverBanner(ui)
                }
            }
            if (!ui.arrived) {
                Text(stringResource(R.string.sim_distance, formatDistance(ui.remainingM)), color = Color.White, fontSize = 16.sp)
            }
            Button(
                onClick = close, modifier = Modifier.fillMaxWidth().height(64.dp).testTag("simulation-stop"),
                colors = ButtonDefaults.buttonColors(containerColor = DemoAccent, contentColor = DemoInk),
            ) {
                Text(stringResource(R.string.sim_end), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (fix.fixAtMs != 0L) {
                MiniMap(route, ui.progressIndex, ui.progressFraction, place, fix, isDay, lowPower)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) {
                SpeedChip(shown = fix.speedKmh, over = false, lowPower = lowPower)
            }
            MapCredit(Modifier.align(Alignment.BottomEnd).padding(8.dp))
        }
    }
}

// Short fixed route through Alsancak, İzmir. Valhalla polyline6, © OpenStreetMap contributors (ODbL).
// It can be replayed without a real location or a routing request.
internal fun sampleDrive(context: Context): Pair<Route, Place> {
    val shape = Geo.decodePolyline(
        """eszhhAmoswr@Nd@~BjHdd@~tAnAxDiCn@qItBwg@pHcEr@Sg@[_@_@Se@Gc@D_@Ly@gAcNmG_OqPoGgDqK}EgFcCyD{AwI{DqIgCgBs@uNuFqK{CwLaDcRaFqWyIgq@eRq@W{LqDyW}H_k@ePjD{|@n@_]\sXvR~@Zoq@iI@""",
    )
    val points = listOf(0 to 2, 4 to 10, 8 to 10, 34 to 10, 37 to 10, 38 to 15, 39 to 15, 40 to 5)
    val steps = points.mapIndexed { n, (index, type) ->
        val next = points.getOrNull(n + 1)?.first ?: index
        val length = (index until next).sumOf { Geo.distance(shape[it], shape[it + 1]) }
        val label = when (type) {
            10 -> R.string.sim_right
            15 -> R.string.sim_left
            else -> R.string.sim_sample
        }
        Maneuver(type, context.getString(label), "", "", length, index)
    }
    val distance = steps.sumOf { it.lengthM }
    val route = Route(shape, steps, distance, distance / 14.0)
    return route to Place(context.getString(R.string.sim_sample), "", shape.last())
}
