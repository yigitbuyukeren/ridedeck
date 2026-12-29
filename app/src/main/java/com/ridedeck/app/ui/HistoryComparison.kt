package com.ridedeck.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridedeck.app.R
import com.ridedeck.app.data.RouteHistory
import androidx.compose.ui.platform.LocalUriHandler
import com.ridedeck.app.data.IstanbulIndex
import com.ridedeck.app.data.IstanbulTraffic
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException

@Composable
internal fun HistoryComparison(compare: suspend () -> RouteHistory?) {
    var requested by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var result by remember { mutableStateOf<RouteHistory?>(null) }
    if (!requested) {
        PillButton(stringResource(R.string.route_compare_history), MapSurface, { requested = true },
            Modifier.fillMaxWidth().testTag("map-history-compare"), textColor = Color.White, minHeight = 64.dp,
            fontSize = 17.sp)
        return
    }
    LaunchedEffect(Unit) {
        try {
            result = compare()
            message = when {
                result == null -> R.string.route_history_insufficient
                (result?.extraS ?: 0) < 60 -> R.string.route_history_no_slowdown
                else -> null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message = R.string.route_history_failed
        }
    }
    val match = result
    val text = if (match != null && match.extraS >= 60) {
        val start = if (match.startM == 0) stringResource(R.string.route_history_start) else formatDistance(match.startM)
        stringResource(R.string.route_history_slowdown, match.days, start, formatDistance(match.startM + 500),
            formatDuration(LocalContext.current, match.extraS))
    } else stringResource(message ?: R.string.route_history_busy)
    Text(text, Modifier.testTag("map-history-result"), color = MapPanelText, fontSize = 16.sp, lineHeight = 22.sp)
}

/** One explicit request from the parked preview. A stale result never remains on screen. */
@Composable
internal fun IstanbulTrafficPanel(load: suspend () -> IstanbulIndex? = IstanbulTraffic::latest) {
    var requested by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf<IstanbulIndex?>(null) }
    val current = reading
    if (current != null && current.fresh(rememberNowMs(1000).value)) {
        val time = Instant.ofEpochMilli(current.measuredMs).atZone(IstanbulTraffic.zone)
            .format(DateTimeFormatter.ofPattern("HH:mm"))
        val handler = LocalUriHandler.current
        Text(stringResource(R.string.istanbul_index, current.value, time),
            Modifier.testTag("map-istanbul-result"), color = MapPanelText, fontSize = 16.sp, lineHeight = 22.sp)
        PillButton(stringResource(R.string.istanbul_license), MapSurface,
            { runCatching { handler.openUri("https://data.ibb.gov.tr/license") } },
            Modifier.fillMaxWidth(), textColor = Color.White, minHeight = 64.dp, fontSize = 16.sp)
    } else if (requested) {
        Text(stringResource(R.string.istanbul_loading), color = MapPanelText, fontSize = 16.sp)
        LaunchedEffect(Unit) {
            reading = try {
                load()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            failed = reading == null
            requested = false
        }
    } else {
        if (failed) Text(stringResource(R.string.istanbul_missing), color = MapPanelText, fontSize = 16.sp)
        PillButton(stringResource(R.string.istanbul_request), MapSurface, { requested = true },
            Modifier.fillMaxWidth().testTag("map-istanbul-request"), textColor = Color.White, minHeight = 64.dp,
            fontSize = 17.sp)
    }
}
