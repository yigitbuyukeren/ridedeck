package com.ridedeck.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridedeck.app.R
import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.LocationState
import com.ridedeck.app.data.ParkingSpot
import com.ridedeck.app.data.Place
import com.ridedeck.app.util.Prefs
import java.text.DateFormat
import java.util.Date

@Composable
internal fun ParkingCard(
    location: LocationState, routeInProgress: Boolean, isLocked: () -> Boolean, onRoute: (Place) -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalDeckPalette.current
    val title = stringResource(R.string.park_title)
    var saved by remember { mutableStateOf(ParkingSpot.decode(Prefs.parkingSpot(context))) }
    var confirming by remember { mutableStateOf(false) }
    val now = rememberReadinessNowMs()
    val here = ParkingSpot.capture(location, now, SystemClock.elapsedRealtime(), isLocked())
    val spot = saved
    fun update(value: ParkingSpot?) {
        if (isLocked()) return
        Prefs.setParkingSpot(context, value?.encode())
        saved = value
        confirming = false
    }

    Column(Modifier.fillMaxWidth().settingsCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = palette.text)
        if (spot != null) {
            val time = remember(spot) {
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(spot.savedAt))
            }
            Text(stringResource(R.string.park_saved, time), fontSize = 15.sp, color = palette.text)
            if (here != null) {
                val meters = Geo.distance(spot.point, here.point).toInt()
                val distance = if (meters < 10) stringResource(R.string.park_nearby)
                    else stringResource(R.string.park_distance, formatDistance(meters))
                Text(distance, fontSize = 16.sp, color = palette.text, fontWeight = FontWeight.SemiBold)
            }
        }
        val hint = when {
            confirming -> R.string.park_delete_question
            spot != null && routeInProgress -> R.string.park_readonly
            here == null -> R.string.park_need_gps
            spot == null -> R.string.park_help
            else -> R.string.park_local_only
        }
        Text(stringResource(hint), fontSize = 14.sp, lineHeight = 19.sp, color = palette.muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (confirming) {
                PillButton(stringResource(R.string.park_remove), DeckColors.Red, { update(null) },
                    minHeight = 64.dp, fontSize = 16.sp)
                PillButton(stringResource(R.string.cancel), palette.cardHigh, { confirming = false },
                    minHeight = 64.dp, fontSize = 16.sp)
            } else {
                if (spot != null && !routeInProgress && here != null) {
                    PillButton(stringResource(R.string.park_open), DeckColors.RouteBlue,
                        { onRoute(Place(title, "", spot.point)) }, minHeight = 64.dp, fontSize = 16.sp)
                }
                if (here != null) {
                    PillButton(stringResource(if (spot == null) R.string.park_save else R.string.park_update),
                        if (spot == null) DeckColors.RouteBlue else palette.cardHigh, {
                            ParkingSpot.capture(location, System.currentTimeMillis(), SystemClock.elapsedRealtime(), isLocked())
                                ?.let(::update)
                        }, minHeight = 64.dp, fontSize = 16.sp)
                }
                if (spot != null) PillButton(stringResource(R.string.park_remove), palette.cardHigh,
                    { confirming = true }, textColor = dangerColor(palette), minHeight = 64.dp, fontSize = 16.sp)
            }
        }
    }
}
