package com.ridedeck.app.ui

import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import com.ridedeck.app.util.Units
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.repeatOnLifecycle
import com.ridedeck.app.R
import com.ridedeck.app.data.Trip
import com.ridedeck.app.data.TripOutcome
import com.ridedeck.app.data.TripPoint
import com.ridedeck.app.data.TripRecorder
import com.ridedeck.app.data.TripSummary
import com.ridedeck.app.data.TripSummaryMath
import com.ridedeck.app.data.RideTracking
import com.ridedeck.app.data.RideFailure
import com.ridedeck.app.data.RidePhase
import com.ridedeck.app.data.RideSessionState
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Date

internal data class TripSummaryCalendarState(
    val now: Instant,
    val zone: ZoneId,
    val generation: Int,
    /** False means protected time-change broadcasts could not be registered; resume/midnight still work. */
    val broadcastActive: Boolean,
)

/** Result of the latest explicit delete action, kept until the user selects another trip or deletes again. */
internal data class TripDeleteFeedback(val succeeded: Boolean, val tripDate: String)

/**
 * Lifecycle-aware calendar refresh for the summary header. The clock, zone and signal flow are
 * injectable for tests; production uses the wall clock, system zone and the three protected system
 * broadcasts below. The receiver is registered only while RESUMED and is unregistered on pause or
 * disposal. It reads no intent extras and performs no external writes.
 */
@Composable
internal fun rememberTripSummaryCalendar(
    locale: java.util.Locale,
    clock: () -> Instant = { Instant.now() },
    zone: () -> ZoneId = { ZoneId.systemDefault() },
    externalSignals: Flow<Unit>? = null,
    waitUntil: suspend (Long) -> Unit = { delay(it) },
): TripSummaryCalendarState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentClock by rememberUpdatedState(clock)
    val currentZoneProvider by rememberUpdatedState(zone)
    val currentWaitUntil by rememberUpdatedState(waitUntil)
    val currentZone = currentZoneProvider()
    var generation by remember { mutableIntStateOf(0) }
    var broadcastActive by remember { mutableStateOf(false) }

    LifecycleResumeEffect(context, lifecycle) {
        generation++
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: Intent?) {
                // Only protected system actions are registered; no extras are trusted or used.
                generation++
            }
        }
        val registered = runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    addAction(Intent.ACTION_DATE_CHANGED)
                    addAction(Intent.ACTION_TIME_CHANGED)
                },
                ContextCompat.RECEIVER_EXPORTED,
            )
        }.isSuccess
        broadcastActive = registered
        onPauseOrDispose {
            if (registered) runCatching { context.unregisterReceiver(receiver) }
            broadcastActive = false
        }
    }

    LaunchedEffect(externalSignals) {
        externalSignals?.collect { generation++ }
    }

    LaunchedEffect(lifecycle, locale, currentZone, generation) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = currentClock()
                val waitMs = runCatching {
                    Duration.between(now, TripSummaryMath.nextLocalMidnight(now, currentZone)).toMillis()
                }.getOrNull()
                if (waitMs == null) break // unrepresentable injected clock: do not spin or crash
                currentWaitUntil(waitMs.coerceAtLeast(1_000L))
                generation++
            }
        }
    }

    val now = remember(generation, currentZone) { currentClock() }
    return TripSummaryCalendarState(
        now = now,
        zone = currentZone,
        generation = generation,
        broadcastActive = broadcastActive,
    )
}

@Composable
fun TripsScreen(
    trips: TripRecorder,
    tracking: RideTracking,
    onClose: () -> Unit,
    inputLocked: Boolean = false,
    isLocked: () -> Boolean = { inputLocked },
    onSos: (() -> Unit)? = null,
) {
    val recording by trips.recording.collectAsState()
    val storageError by trips.error.collectAsState()
    val outcome by trips.outcome.collectAsState()
    val ride by tracking.session.state.collectAsState()
    val recordingAllowed by tracking.recordTrips.collectAsState()
    val list = if (inputLocked) emptyList() else {
        val version by trips.version.collectAsState()
        produceState(emptyList<Trip>(), trips, version) { value = trips.trips() }.value
    }
    TripsContent(
        history = TripHistoryState(list, recordingAllowed, recording, storageError, outcome),
        ride = ride,
        inputLocked = inputLocked,
        startRide = rememberRideStart(tracking, isLocked = isLocked),
        stopRide = { tracking.session.stop() },
        onClose = onClose,
        onSos = onSos,
        onDelete = trips::delete,
        onDeleteAll = trips::deleteAllTrips,
        onLoadPoints = trips::points,
    )
}

internal data class TripHistoryState(
    val trips: List<Trip>,
    val recordingAllowed: Boolean,
    val recording: Boolean,
    val storageError: Boolean,
    val outcome: TripOutcome?,
)

@Composable
internal fun TripsContent(
    history: TripHistoryState,
    ride: RideSessionState,
    inputLocked: Boolean,
    startRide: () -> Unit,
    stopRide: () -> Unit,
    onClose: () -> Unit,
    onSos: (() -> Unit)?,
    onDelete: suspend (Long) -> Boolean,
    onDeleteAll: suspend () -> Boolean,
    onLoadPoints: suspend (Long) -> List<TripPoint>,
) {
    val palette = LocalDeckPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = history.trips
    val recording = history.recording
    val storageError = history.storageError || ride.failure == RideFailure.STORAGE
    val outcome = history.outcome.takeIf {
        !inputLocked && history.recordingAllowed && !recording && !storageError && ride.failure == null
    }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var deleteFeedback by remember { mutableStateOf<TripDeleteFeedback?>(null) }
    val canDeleteAll = !inputLocked && list.isNotEmpty() && !recording
    var confirmDeleteAll by remember(canDeleteAll) { mutableStateOf(false) }
    /** Null until a bulk delete runs; never a plain "success" from a cancelled dialog. */
    var deleteAllFeedback by remember { mutableStateOf<Boolean?>(null) }
    var confirmStopRide by remember(ride.running) { mutableStateOf(false) }
    val selected = list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Box(modifier = Modifier.fillMaxSize().background(palette.scrim).clickable(enabled = false) {}) {
        Column(modifier = Modifier.fillMaxSize().symmetricSafePadding().padding(horizontal = if (isNarrowScreen()) 16.dp else 32.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.trips_title),
                    modifier = Modifier.weight(1f),
                    fontSize = cappedSp(if (isNarrowScreen()) 22f else 30f),
                    fontWeight = FontWeight.Bold,
                    color = palette.text,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (inputLocked && onSos != null) SosButton(onSos)
                    // The active recording is not in `list`, but deleteAll would erase its rows too.
                    if (canDeleteAll) {
                        // One tap only opens a confirmation; the actual erase is a second, explicit tap.
                        TextButton(
                            modifier = Modifier.heightIn(min = 64.dp),
                            onClick = {
                                deleteAllFeedback = null
                                confirmDeleteAll = true
                            },
                        ) {
                            Text(
                                stringResource(R.string.data_trips_delete_all),
                                color = dangerColor(palette),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.size(72.dp).clip(CircleShape).background(palette.cardHigh).hapticClickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Close, stringResource(R.string.message_dismiss), tint = palette.text, modifier = Modifier.size(32.dp)) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ride.running || !inputLocked) PillButton(
                    stringResource(when {
                        !history.recordingAllowed && ride.running -> R.string.trips_gps_stop
                        !history.recordingAllowed -> R.string.trips_gps_start
                        ride.running -> R.string.ride_stop
                        else -> R.string.ride_start
                    }),
                    if (ride.running) DeckColors.Red else DeckColors.Green,
                    { if (ride.running) confirmStopRide = true else if (!inputLocked) startRide() },
                    Modifier.weight(1f),
                    horizontalPadding = 12.dp,
                    fontSize = cappedSp(if (isNarrowScreen()) 17f else 20f),
                )
                Column(Modifier.weight(1f)) {
                    Text(stringResource(when (ride.phase) {
                        RidePhase.STARTING -> R.string.ride_starting
                        RidePhase.STOPPING -> R.string.trips_gps_stopping
                        RidePhase.ACTIVE -> R.string.trips_gps_active
                        RidePhase.IDLE -> R.string.trips_gps_idle
                    }), color = palette.textSecondary, fontSize = 15.sp)
                    if (!storageError) {
                        Text(
                            stringResource(when {
                                recording -> R.string.trip_recording
                                history.recordingAllowed -> R.string.trips_history_on
                                else -> R.string.trips_history_off
                            }),
                            color = if (recording) successColor(palette) else palette.text,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (storageError) Text(stringResource(R.string.trip_storage_error), color = dangerColor(palette), fontSize = 16.sp)
            ride.failure?.takeUnless { it == RideFailure.STORAGE }?.let {
                Text(stringResource(it.textId()), color = dangerColor(palette), fontSize = 15.sp)
            }
            if (ride.running && !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                Text(stringResource(R.string.ride_notifications_off), color = palette.muted, fontSize = 14.sp)
            }
            if (inputLocked) {
                Text(
                    stringResource(R.string.trips_history_locked),
                    modifier = Modifier.padding(top = 16.dp),
                    color = palette.textSecondary,
                    fontSize = 18.sp,
                )
                return@Column
            }
            deleteFeedback?.let {
                TripDeleteFeedbackText(it, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            deleteAllFeedback?.let {
                TripDeleteAllFeedbackText(it, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            if (list.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(top = 12.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (outcome != null) TripOutcomeCard(outcome)
                    if (!storageError && outcome !is TripOutcome.Saved) {
                        EmptyTripHistory(history.recordingAllowed, recording, showTitle = outcome == null && !recording)
                    }
                }
            } else {
                val locale = LocalConfiguration.current.locales[0]
                val calendar = rememberTripSummaryCalendar(locale)
                val summaries = remember(list, locale, calendar.zone, calendar.now, calendar.generation) {
                    TripSummaryMath.of(list, calendar.now, calendar.zone, locale)
                }
                val historyScroll = rememberLazyListState()
                LaunchedEffect(outcome) {
                    if (outcome != null) historyScroll.scrollToItem(0)
                }
                SplitPane(
                    modifier = Modifier.fillMaxSize().padding(top = 12.dp),
                    first = { m -> LazyColumn(
                        modifier = m,
                        state = historyScroll,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (outcome != null) item(key = "trip-outcome") { TripOutcomeCard(outcome) }
                        item(key = "trip-summary") {
                            TripSummaryHeader(
                                week = summaries.week,
                                month = summaries.month,
                                modifier = Modifier.padding(bottom = 2.dp),
                                unassignedDateCount = summaries.unassignedDateCount,
                            )
                        }
                        items(list, key = { it.id }) { trip ->
                            val isSelected = trip.id == selected?.id
                            Column(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (isSelected) DeckColors.Blue else DeckColors.Card)
                                    .semantics { this.selected = isSelected }
                                    .hapticClickable(haptic = RideHaptic.Select) {
                                        selectedId = trip.id
                                        deleteFeedback = null
                                        deleteAllFeedback = null
                                    }
                                    .padding(16.dp),
                            ) {
                                val fg = if (isSelected) readableOn(DeckColors.Blue) else palette.text
                                Text(dateFormat.format(Date(trip.startedAt)), fontSize = 18.sp, color = fg, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${formatDistance(trip.stats.distanceM.toInt())} · ${formatDuration(context, (trip.durationMs / 1000).toInt())}",
                                    fontSize = 15.sp,
                                    color = if (isSelected) fg else palette.muted,
                                )
                            }
                        }
                    } },
                    second = { m ->
                        if (selected != null) {
                            TripDetail(
                                trip = selected,
                                modifier = m,
                                onDelete = {
                                    val tripDate = dateFormat.format(Date(selected.startedAt))
                                    deleteFeedback = null
                                    deleteAllFeedback = null
                                    scope.launch {
                                        val deleted = onDelete(selected.id)
                                        deleteFeedback = TripDeleteFeedback(deleted, tripDate)
                                        if (deleted) selectedId = null
                                    }
                                },
                                onLoadPoints = { onLoadPoints(selected.id) },
                            )
                        }
                    },
                )
            }
        }
    }

    if (canDeleteAll && confirmDeleteAll && !LocalSosActive.current) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.data_trips_delete_all_confirm_title)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        pluralStringResource(
                            R.plurals.data_trips_delete_all_confirm_body,
                            list.size,
                            list.size,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.heightIn(min = 64.dp),
                    onClick = {
                        // Re-check the live state so a double tap cannot start two deletes, and a
                        // ride that started while the dialog was open is not erased.
                        if (canDeleteAll && confirmDeleteAll) {
                            confirmDeleteAll = false
                            deleteFeedback = null
                            deleteAllFeedback = null
                            scope.launch {
                                val deleted = onDeleteAll()
                                deleteAllFeedback = deleted
                                if (deleted) selectedId = null
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.data_trips_delete_all_confirm_action), color = dangerColor(palette))
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.heightIn(min = 64.dp),
                    onClick = { confirmDeleteAll = false },
                ) {
                    Text(stringResource(R.string.data_trips_delete_all_cancel))
                }
            },
        )
    }

    if (confirmStopRide && !LocalSosActive.current) {
        RideStopConfirmDialog(
            onConfirm = {
                // Re-check live state as well as the dialog's own guard: two taps stop once.
                if (confirmStopRide) {
                    confirmStopRide = false
                    stopRide()
                }
            },
            onDismiss = { confirmStopRide = false },
            recording = recording && !storageError && history.recordingAllowed,
        )
    }
}

private val MIN_MOVING_SECONDS = (TripRecorder.MIN_MOVING_MS / 1000L).toInt()

@Composable
private fun tripMinimumText() = pluralStringResource(
    R.plurals.trips_history_minimum, MIN_MOVING_SECONDS,
    formatDistance(TripRecorder.MIN_DISTANCE_M.toInt()),
    MIN_MOVING_SECONDS,
)

@Composable
private fun EmptyTripHistory(recordingAllowed: Boolean, recording: Boolean, showTitle: Boolean) {
    val palette = LocalDeckPalette.current
    Column(
        modifier = Modifier.fillMaxWidth().settingsCard().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTitle) {
            Text(stringResource(R.string.trips_empty_title), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = palette.text)
        }
        if (!recordingAllowed) {
            Text(
                stringResource(R.string.trips_history_enable, stringResource(R.string.record_trips_title)),
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
            )
        } else {
            if (!recording) {
                val unit = stringResource(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit)
                val speed = "${Units.speed(TripRecorder.START_KMH)} $unit"
                Text(
                    pluralStringResource(R.plurals.trips_history_start, TripRecorder.START_FIXES, TripRecorder.START_FIXES, speed),
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    fontSize = 17.sp,
                )
            }
            Text(tripMinimumText(), color = palette.text, textAlign = TextAlign.Center, fontSize = 17.sp)
        }
    }
}

@Composable
private fun TripOutcomeCard(outcome: TripOutcome) {
    val palette = LocalDeckPalette.current
    val context = LocalContext.current
    val saved = outcome is TripOutcome.Saved
    val minimum = formatDistance(TripRecorder.MIN_DISTANCE_M.toInt())
    val description = when (outcome) {
        is TripOutcome.Saved -> stringResource(
            R.string.trips_saved_stats,
            summaryDuration(context, outcome.trip.durationMs),
            summaryDuration(context, outcome.trip.stats.movingMs),
            formatDistance(outcome.trip.stats.distanceM.toInt()),
        )
        is TripOutcome.Discarded -> when (outcome) {
            TripOutcome.Discarded.DISTANCE -> stringResource(R.string.trips_short_distance, minimum)
            TripOutcome.Discarded.MOVING_TIME -> pluralStringResource(R.plurals.trips_short_moving, MIN_MOVING_SECONDS, MIN_MOVING_SECONDS)
            TripOutcome.Discarded.BOTH -> pluralStringResource(R.plurals.trips_short_both, MIN_MOVING_SECONDS, minimum, MIN_MOVING_SECONDS)
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().settingsCard().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(if (saved) R.string.trips_last_saved else R.string.trips_not_saved),
            color = if (saved) successColor(palette) else warningColor(palette),
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
        Text(description, color = palette.text, fontSize = 16.sp)
    }
}

/** Confirmation for ending an active ride; [onConfirm] runs at most once per dialog instance. */
@Composable
internal fun RideStopConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit, recording: Boolean = false) {
    val palette = LocalDeckPalette.current
    var submitted by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trips_stop_gps_title)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(R.string.trips_stop_gps_body))
                if (recording) Text(tripMinimumText())
            }
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.heightIn(min = 64.dp).testTag("ride-stop-confirm"),
                onClick = {
                    if (!submitted) {
                        submitted = true
                        onConfirm()
                    }
                },
            ) {
                Text(stringResource(R.string.data_ride_stop_confirm_action), color = dangerColor(palette))
            }
        },
        dismissButton = {
            TextButton(
                modifier = Modifier.heightIn(min = 64.dp).testTag("ride-stop-cancel"),
                onClick = onDismiss,
            ) {
                Text(stringResource(R.string.data_ride_stop_confirm_cancel))
            }
        },
    )
}

/** The trip list and the chosen trip: side by side on a wide screen, one above the other on an upright phone. */
@Composable
private fun SplitPane(modifier: Modifier, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (isNarrowScreen()) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            first(Modifier.fillMaxWidth().weight(0.45f))
            second(Modifier.fillMaxWidth().weight(0.55f))
        }
    } else {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            first(Modifier.width(380.dp).fillMaxHeight())
            second(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** Deeper feedback colors keep success/failure text readable on the day palette's light scrim. */
private val DayFeedbackGreen = Color(0xFF0B6B35)
private val DayFeedbackRed = Color(0xFFB00020)

/** Themed trip feedback color; always-dark map panels keep their fixed [DeckColors]. */
@Composable
private fun tripFeedbackColor(succeeded: Boolean): Color {
    val day = LocalDeckPalette.current.isDay
    return if (succeeded) {
        if (day) DayFeedbackGreen else DeckColors.Green
    } else {
        if (day) DayFeedbackRed else DeckColors.Red
    }
}

/** Explicit per-action result; stays visible even when the deleted trip was the last one. */
@Composable
internal fun TripDeleteFeedbackText(feedback: TripDeleteFeedback, modifier: Modifier = Modifier) {
    Text(
        stringResource(
            if (feedback.succeeded) R.string.trip_delete_success_fmt else R.string.trip_delete_failed_fmt,
            feedback.tripDate,
        ),
        modifier = modifier.testTag("trip-delete-feedback"),
        color = tripFeedbackColor(feedback.succeeded),
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Result of an explicit "delete all"; states the outcome instead of leaving the driver guessing. */
@Composable
internal fun TripDeleteAllFeedbackText(succeeded: Boolean, modifier: Modifier = Modifier) {
    Text(
        stringResource(
            if (succeeded) R.string.data_trips_delete_all_success else R.string.data_trips_delete_all_failed,
        ),
        modifier = modifier.testTag("trip-delete-all-feedback"),
        color = tripFeedbackColor(succeeded),
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Weekly/monthly totals in the list pane; scrolls with history and keeps a 64 dp minimum block. */
@Composable
internal fun TripSummaryHeader(
    week: TripSummary,
    month: TripSummary,
    modifier: Modifier = Modifier,
    unassignedDateCount: Int = 0,
) {
    val palette = LocalDeckPalette.current
    val context = LocalContext.current
    val baseStyle = LocalTextStyle.current
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp)).background(palette.card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SummaryLine(stringResource(R.string.trip_summary_week_label), week, context, baseStyle, palette)
        SummaryLine(stringResource(R.string.trip_summary_month_label), month, context, baseStyle, palette)
        if (unassignedDateCount > 0) {
            Text(
                stringResource(R.string.trip_summary_unassigned_fmt, unassignedDateCount),
                style = baseStyle.statText(12f, FontWeight.Normal, palette.muted),
            )
        }
    }
}

@Composable
private fun SummaryLine(
    label: String,
    summary: TripSummary,
    context: android.content.Context,
    baseStyle: TextStyle,
    palette: DeckPalette,
) {
    val unit = stringResource(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit)
    Text(label, style = baseStyle.statText(14f, FontWeight.SemiBold, palette.text))
    when {
        summary.tripCount <= 0 -> Text(
            stringResource(R.string.trip_summary_none),
            style = baseStyle.statText(13f, FontWeight.Normal, palette.muted),
        )
        summary.capped -> Text(
            stringResource(R.string.trip_summary_capped),
            style = baseStyle.statText(13f, FontWeight.Normal, palette.muted),
        )
        else -> Text(
            stringResource(
                R.string.trip_summary_line_fmt,
                summary.tripCount,
                formatDistance(summary.distanceM.toInt()),
                summaryDuration(context, summary.totalMs),
                summaryDuration(context, summary.movingMs),
                "${Units.speed(summary.averageMovingKmh)} $unit",
            ),
            style = baseStyle.statText(13f, FontWeight.Normal, palette.muted),
        )
    }
    if (summary.omittedCount > 0) {
        Text(
            stringResource(R.string.trip_summary_omitted_fmt, summary.omittedCount),
            style = baseStyle.statText(12f, FontWeight.Normal, palette.muted),
        )
    }
}

private fun summaryDuration(context: android.content.Context, milliseconds: Long): String {
    // formatDuration takes Int seconds; cap corrupt/overflowed totals instead of wrapping negative.
    val seconds = (milliseconds / 1000L).coerceIn(0L, 2_000_000_000L).toInt()
    return formatDuration(context, seconds)
}

@Composable
internal fun TripDetail(
    trip: Trip,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onLoadPoints: (suspend () -> List<TripPoint>)? = null,
) {
    val context = LocalContext.current
    val palette = LocalDeckPalette.current
    val baseStyle = LocalTextStyle.current
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val tripDate = remember(trip.startedAt) { dateFormat.format(Date(trip.startedAt)) }
    var confirmingDelete by remember(trip.id) { mutableStateOf(false) }
    var showMap by remember(trip.id) { mutableStateOf(false) }

    Column(modifier = modifier) {
        if (showMap && onLoadPoints != null) {
            TripMapPanel(
                tripId = trip.id,
                loadPoints = onLoadPoints,
                isDay = palette.isDay,
                onClose = { showMap = false },
                modifier = Modifier.weight(1f),
            )
        } else {
            // The stats get their intrinsic height inside the scroll area, so large fonts can grow the
            // cards instead of being clipped by a fixed pane height.
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tripDate, modifier = Modifier.testTag("trip-detail-date"), style = baseStyle.statText(18f, FontWeight.SemiBold, palette.text))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Stat(R.string.stat_distance, formatDistance(trip.stats.distanceM.toInt()), Modifier.weight(1f))
                    Stat(R.string.stat_total_duration, formatDuration(context, (trip.durationMs / 1000).toInt()), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    // Moving time comes from the GPS fix timestamps; this is not a claim about real stopped time.
                    Stat(R.string.stat_moving, formatDuration(context, (trip.stats.movingMs / 1000).toInt()), Modifier.fillMaxWidth())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    SpeedStat(R.string.stat_avg, Units.speed(trip.stats.avgKmh), Modifier.weight(1f))
                    SpeedStat(R.string.stat_max, Units.speed(trip.stats.maxKmh), Modifier.weight(1f))
                }
                Text(
                    stringResource(R.string.trip_moving_disclaimer),
                    style = baseStyle.statText(13f, FontWeight.Normal, palette.muted),
                )
                if (onLoadPoints != null) {
                    PillButton(
                        stringResource(R.string.trip_map_open),
                        DeckColors.Blue,
                        { showMap = true },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // Fixed at the bottom: never hidden behind the scrollable stats, with the usual 72 dp target.
            PillButton(stringResource(R.string.trip_delete), DeckColors.Red, { confirmingDelete = true }, Modifier.fillMaxWidth())
        }
    }

    if (confirmingDelete && !LocalSosActive.current) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.trip_delete_confirm_title)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                ) {
                    Text(stringResource(R.string.trip_delete_confirm_body, tripDate))
                }
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.heightIn(min = 64.dp),
                    onClick = {
                        // Re-check the live state so a double tap cannot delete twice.
                        if (confirmingDelete) {
                            confirmingDelete = false
                            onDelete()
                        }
                    },
                ) {
                    Text(stringResource(R.string.trip_delete_confirm_action), color = dangerColor(palette))
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.heightIn(min = 64.dp),
                    onClick = { confirmingDelete = false },
                ) {
                    Text(stringResource(R.string.trip_delete_cancel))
                }
            },
        )
    }
}

@Composable
private fun Stat(label: Int, value: String, modifier: Modifier = Modifier) {
    val palette = LocalDeckPalette.current
    val baseStyle = LocalTextStyle.current
    Column(
        modifier = modifier.clip(RoundedCornerShape(20.dp)).background(DeckColors.Card).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(label), style = baseStyle.statText(15f, FontWeight.Normal, palette.muted))
        Text(value, style = baseStyle.statText(34f, FontWeight.Bold, palette.text))
    }
}

/** Speed card: the number and the unit are sized separately so a long value or unit never clips. */
@Composable
internal fun SpeedStat(label: Int, value: Int, modifier: Modifier = Modifier) {
    val palette = LocalDeckPalette.current
    val baseStyle = LocalTextStyle.current
    Column(
        modifier = modifier.clip(RoundedCornerShape(20.dp)).background(DeckColors.Card).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(label), style = baseStyle.statText(15f, FontWeight.Normal, palette.muted))
        SpeedValue(value, stringResource(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit))
    }
}

/**
 * One-line value + unit pair. Both are measured at their nominal sizes, then shrunk together when the
 * card is too narrow (small screen, large font, three-digit value or a long unit). The number stays
 * bigger than the unit; neither is ever ellipsised.
 */
@Composable
internal fun SpeedValue(value: Int, unit: String, modifier: Modifier = Modifier) {
    val palette = LocalDeckPalette.current
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val valueText = value.toString()
    val baseStyle = LocalTextStyle.current
    val valueStyle = baseStyle.statText(VALUE_SP, FontWeight.Bold, palette.text)
    val unitStyle = baseStyle.statText(UNIT_SP, FontWeight.Medium, palette.muted)
    val gap = 4.dp
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val gapPx = with(density) { gap.toPx() }
        // Memoized on everything that can change the real text width. The measurer itself is keyed on
        // density, layout direction and the font resolver, so a nonlinear font converter is included.
        val sizes = remember(
            valueText, unit, valueStyle, unitStyle, textMeasurer, density,
            constraints.maxWidth, gapPx,
        ) {
            StatFit.fitMeasured(
                availableWidth = constraints.maxWidth.toFloat(),
                gap = gapPx,
                baseValueSp = VALUE_SP,
                baseUnitSp = UNIT_SP,
                measure = { valueSp, unitSp ->
                    (textMeasurer.measure(valueText, valueStyle.scaledTo(valueSp)).size.width +
                        textMeasurer.measure(unit, unitStyle.scaledTo(unitSp)).size.width).toFloat()
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Text(
                valueText,
                style = valueStyle.scaledTo(sizes.valueSp),
                maxLines = 1,
                modifier = Modifier.alignByBaseline().width(IntrinsicSize.Max),
            )
            Text(
                unit,
                style = unitStyle.scaledTo(sizes.unitSp),
                maxLines = 1,
                modifier = Modifier.alignByBaseline().width(IntrinsicSize.Max),
            )
        }
    }
}

private const val VALUE_SP = 34f
private const val UNIT_SP = 17f
private const val STAT_LINE_HEIGHT = 1.2f

/** Explicit line height: inheriting a short Material line height clips large stat text vertically. */
private fun TextStyle.statText(fontSize: Float, weight: FontWeight, color: Color): TextStyle =
    copy(
        fontSize = fontSize.sp,
        lineHeight = (fontSize * STAT_LINE_HEIGHT).sp,
        fontWeight = weight,
        color = color,
    )

/** Scales every size-dependent dimension of the already merged style, so measured and drawn widths agree. */
private fun TextStyle.scaledTo(fontSize: Float): TextStyle {
    val factor = fontSize / this.fontSize.value
    return copy(
        fontSize = fontSize.sp,
        lineHeight = (fontSize * STAT_LINE_HEIGHT).sp,
        letterSpacing = if (letterSpacing.isSp) (letterSpacing.value * factor).sp else letterSpacing,
    )
}
