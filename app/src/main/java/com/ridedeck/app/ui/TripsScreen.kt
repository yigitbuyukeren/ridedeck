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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import com.ridedeck.app.data.LiveTripStats
import com.ridedeck.app.data.Trip
import com.ridedeck.app.data.TripTrace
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
    val liveTrip by trips.liveTrip.collectAsState()
    val storageError by trips.error.collectAsState()
    val outcome by trips.outcome.collectAsState()
    val ride by tracking.session.state.collectAsState()
    val recordingAllowed by tracking.recordTrips.collectAsState()
    val list = if (inputLocked) emptyList() else {
        val version by trips.version.collectAsState()
        produceState(emptyList<Trip>(), trips, version) { value = trips.trips() }.value
    }
    TripsContent(
        history = TripHistoryState(
            list, recordingAllowed, recording, storageError, outcome,
            liveTrip = liveTrip.takeIf { recording && recordingAllowed }, preview = trips::preview,
        ),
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
    val liveTrip: LiveTripStats? = null,
    val preview: (suspend (Long) -> TripTrace?)? = null,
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
    var deleteFeedback by remember { mutableStateOf<TripDeleteFeedback?>(null) }
    val canDeleteAll = !inputLocked && list.isNotEmpty() && !recording
    var confirmDeleteAll by remember(canDeleteAll) { mutableStateOf(false) }
    /** Null until a bulk delete runs; never a plain "success" from a cancelled dialog. */
    var deleteAllFeedback by remember { mutableStateOf<Boolean?>(null) }
    var confirmStopRide by remember(ride.running) { mutableStateOf(false) }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Box(Modifier.fillMaxSize().background(palette.wallpaper).clickable(enabled = false) {}) {
        Column(Modifier.fillMaxSize().symmetricSafePadding().padding(horizontal = if (isNarrowScreen()) 12.dp else 20.dp, vertical = 9.dp)) {
            TripToolbar(
                ride = ride, history = history, inputLocked = inputLocked, storageError = storageError,
                onSos = onSos, onClose = onClose,
                onToggle = { if (ride.running) confirmStopRide = true else if (!inputLocked) startRide() },
                onDeleteAll = if (!canDeleteAll) null else ({
                    deleteAllFeedback = null
                    confirmDeleteAll = true
                }),
            )
            if (storageError) Text(stringResource(R.string.trip_storage_error), color = dangerColor(palette), fontSize = 16.sp)
            ride.failure?.takeUnless { it == RideFailure.STORAGE }?.let {
                Text(stringResource(it.textId()), color = dangerColor(palette), fontSize = 15.sp)
            }
            if (ride.running && !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                Text(stringResource(R.string.ride_notifications_off), color = palette.muted, fontSize = 14.sp)
            }
            if (inputLocked) {
                DrivingTripSummary(history.liveTrip)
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
                TripExplorer(
                    trips = list,
                    outcome = outcome,
                    onPreview = history.preview,
                    onLoadPoints = onLoadPoints,
                    onSelect = {
                        deleteFeedback = null
                        deleteAllFeedback = null
                    },
                    onDelete = { trip ->
                        val tripDate = dateFormat.format(Date(trip.startedAt))
                        deleteFeedback = null
                        deleteAllFeedback = null
                        scope.launch {
                            deleteFeedback = TripDeleteFeedback(onDelete(trip.id), tripDate)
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
    var conditions by remember(recordingAllowed, recording) { mutableStateOf(false) }
    if (showTitle && recordingAllowed) {
        FirstTripCard { conditions = true }
    } else if (!recordingAllowed) {
        Text(
            stringResource(R.string.trips_history_enable, stringResource(R.string.record_trips_title)),
            modifier = Modifier.fillMaxWidth().settingsCard().padding(16.dp),
            color = palette.textSecondary, textAlign = TextAlign.Center, fontSize = 17.sp,
        )
    } else {
        Text(tripMinimumText(), color = palette.text, fontSize = 17.sp)
    }
    if (conditions && !LocalSosActive.current) {
        AlertDialog(
            onDismissRequest = { conditions = false },
            title = { Text(stringResource(R.string.travel_rules)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val unit = stringResource(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit)
                    val speed = "${Units.speed(TripRecorder.START_KMH)} $unit"
                    Text(pluralStringResource(R.plurals.trips_history_start, TripRecorder.START_FIXES, TripRecorder.START_FIXES, speed))
                    Text(tripMinimumText())
                    Text(stringResource(R.string.trips_gps_idle))
                }
            },
            confirmButton = {
                TextButton(modifier = Modifier.size(72.dp), onClick = { conditions = false }) {
                    Text(stringResource(R.string.message_dismiss))
                }
            },
        )
    }
}

@Composable
internal fun TripOutcomeCard(outcome: TripOutcome) {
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

internal fun summaryDuration(context: android.content.Context, milliseconds: Long): String {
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
    onOpenTrace: (() -> Unit)? = null,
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
                        onOpenTrace ?: { showMap = true },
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
