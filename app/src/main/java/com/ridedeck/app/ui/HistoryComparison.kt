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
