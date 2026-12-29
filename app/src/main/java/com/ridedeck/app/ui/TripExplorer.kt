package com.ridedeck.app.ui

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridedeck.app.R
import com.ridedeck.app.data.*
import com.ridedeck.app.util.Units
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Date

private enum class TripPage { SUMMARY, HISTORY, DETAIL, MAP }

@Composable
internal fun TripExplorer(
    trips: List<Trip>,
    outcome: TripOutcome?,
    onPreview: (suspend (Long) -> TripTrace?)?,
    onLoadPoints: suspend (Long) -> List<TripPoint>,
    onSelect: () -> Unit,
    onDelete: (Trip) -> Unit,
) {
    val palette = LocalDeckPalette.current
    val locale = LocalConfiguration.current.locales[0]
    val calendar = key(trips.first().id, trips.size) { rememberTripSummaryCalendar(locale) }
    var page by remember { mutableStateOf(TripPage.SUMMARY) }
    var lastList by remember { mutableStateOf(TripPage.SUMMARY) }
    var beforeMap by remember { mutableStateOf(TripPage.HISTORY) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val selected = trips.firstOrNull { it.id == selectedId } ?: trips.first()
    val overviewScroll = rememberLazyListState()
    val historyScroll = rememberLazyListState()
    val scroll = if (page == TripPage.HISTORY) historyScroll else overviewScroll
    var days by remember { mutableIntStateOf(7) }
    val compact = isNarrowScreen()
    // Never replace an open detail or confirmation with a different ride.
    if (selectedId != null && selected.id != selectedId) {
        LaunchedEffect(selectedId) {
            selectedId = null
            page = lastList
        }
        return
    }
    LaunchedEffect(outcome) {
        if (outcome != null) {
            page = TripPage.SUMMARY
            overviewScroll.scrollToItem(0)
        }
    }
    fun goBack() {
        page = when (page) {
            TripPage.MAP -> beforeMap
            TripPage.DETAIL -> lastList
            else -> TripPage.SUMMARY
        }
    }
    fun openMap() {
        beforeMap = page
        selectedId = selected.id
        page = TripPage.MAP
    }
    BackHandler(enabled = page != TripPage.SUMMARY) { goBack() }
    val area = Modifier.fillMaxSize().padding(top = 10.dp)
    if (page == TripPage.MAP) {
        TripMapPanel(selected.id, { onLoadPoints(selected.id) }, palette.isDay, ::goBack, area)
        return
    }
    if (page == TripPage.DETAIL) {
        val actions: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier) {
                TextButton(onClick = ::goBack, modifier = Modifier.heightIn(min = 64.dp).widthIn(min = 64.dp)) {
                    Text(stringResource(R.string.travel_back), color = palette.tripAccent, fontSize = cappedSp(17f))
                }
                TripDetail(
                    trip = selected, onDelete = { onDelete(selected) }, modifier = Modifier.weight(1f),
                    onLoadPoints = { onLoadPoints(selected.id) }, onOpenTrace = ::openMap,
                )
            }
        }
        if (compact) actions(area) else Row(area, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TracePanel(selected, onPreview, ::openMap, Modifier.weight(1f).fillMaxHeight())
            actions(Modifier.weight(1f).fillMaxHeight())
        }
        return
    }

    val summary = page == TripPage.SUMMARY
    val summaries = remember(trips, calendar, locale) { TripSummaryMath.of(trips, calendar.now, calendar.zone, locale) }
    val trend = remember(trips, calendar, days) { TripSummaryMath.trend(trips, calendar.now, calendar.zone, days) }
    val summaryPanel: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TrendPanel(trend, days) { days = it }
            TripSummaryHeader(summaries.week, summaries.month, unassignedDateCount = summaries.unassignedDateCount)
        }
    }
    val recent: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (summary) R.string.travel_recent else R.string.trips_title),
                    Modifier.weight(1f), color = palette.text, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, fontSize = cappedSp(20f))
                TextButton(
                    modifier = Modifier.sizeIn(minWidth = 64.dp, minHeight = 64.dp).testTag("trip-switch"),
                    onClick = {
                        if (!summary) selectedId = null
                        page = if (summary) TripPage.HISTORY else TripPage.SUMMARY
                    },
                ) {
                    Text(stringResource(if (summary) R.string.travel_all else R.string.travel_summary),
                        color = palette.tripAccent, fontSize = cappedSp(17f))
                }
            }
            LazyColumn(Modifier.fillMaxSize(), state = scroll, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (outcome != null) item("outcome") { TripOutcomeCard(outcome) }
                if (compact && summary) item("trend") { summaryPanel(Modifier.fillMaxWidth()) }
                items(if (summary) trips.take(3) else trips, key = { it.id }) { trip ->
                    TripEntry(trip, calendar, !summary && selected.id == trip.id, onPreview) {
                        selectedId = trip.id
                        onSelect()
                        if (summary || compact) {
                            lastList = page
                            page = TripPage.DETAIL
                        }
                    }
                }
            }
        }
    }
    if (compact) {
        recent(area)
    } else Row(area, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val panel = Modifier.weight(1f).fillMaxHeight()
        if (summary) summaryPanel(panel.verticalScroll(rememberScrollState()))
        recent(panel)
        if (!summary) {
            Column(panel.clip(RoundedCornerShape(22.dp)).background(palette.tripSurface)) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val traceHeight = (maxHeight - 75.dp).coerceIn(128.dp, 200.dp)
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        TracePanel(selected, onPreview, ::openMap, Modifier.fillMaxWidth().height(traceHeight))
                        TripMetrics(selected.stats.distanceM, selected.durationMs, selected.stats.avgKmh,
                            Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    }
                }
                PillButton(stringResource(R.string.travel_details), palette.cardHigh, {
                    lastList = TripPage.HISTORY
                    page = TripPage.DETAIL
                }, Modifier.fillMaxWidth().testTag("trip-details"), textColor = palette.tripAccent,
                    minHeight = 64.dp, fontSize = cappedSp(17f))
            }
        }
    }
}

@Composable
private fun TripEntry(
    trip: Trip,
    calendar: TripSummaryCalendarState,
    chosen: Boolean,
    preview: (suspend (Long) -> TripTrace?)?,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalDeckPalette.current
    val locale = LocalConfiguration.current.locales[0]
    val date = Instant.ofEpochMilli(trip.startedAt).atZone(calendar.zone).toLocalDate()
    val today = calendar.now.atZone(calendar.zone).toLocalDate()
    val day = when (date) {
        today -> stringResource(R.string.travel_today)
        today.minusDays(1) -> stringResource(R.string.travel_yesterday)
        else -> date.format(DateTimeFormatter.ofPattern(if (today.year == date.year) "d MMM" else "d MMM yy", locale))
    }
    val time = remember(context, trip.startedAt, calendar) {
        DateFormat.getTimeFormat(context).format(Date(trip.startedAt))
    }
    val shape = RoundedCornerShape(17.dp)
    val distance = formatDistance(trip.stats.distanceM.toInt())
    val duration = summaryDuration(context, trip.durationMs)
    val unit = stringResource(if (Units.miles) R.string.speed_unit_mph else R.string.speed_unit)
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).clip(shape)
        .background(if (chosen) palette.tripAccent.copy(alpha = .22f) else palette.tripSurface)
        .border(1.dp, if (chosen) palette.tripAccent else palette.border, shape)
        .semantics { selected = chosen }.testTag("trip-entry-${trip.id}")
        .hapticClickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (preview != null) TraceThumbnail(trip.id, preview, Modifier.size(60.dp, 46.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("$day · $time", color = palette.text, fontWeight = FontWeight.SemiBold, fontSize = cappedSp(17f))
            Text("$duration · ${Units.speed(trip.stats.avgKmh)} $unit", color = palette.textSecondary,
                fontSize = cappedSp(14f))
        }
        Text(distance, Modifier.widthIn(max = 110.dp), color = palette.text,
            fontWeight = FontWeight.Bold, fontSize = cappedSp(18f))
    }
}

@Composable
private fun TrendPanel(trend: TripTrend, days: Int, onDays: (Int) -> Unit) {
    val palette = LocalDeckPalette.current
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val total = trend.total
    val maxDistance = trend.buckets.maxOf { it.distanceM }.coerceAtLeast(1.0)
    val label = remember(locale, days) { DateTimeFormatter.ofPattern(if (days == 7) "EEE" else "d/M", locale) }
    val date = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(palette.tripSurface)
        .testTag("trip-trend").padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(palette.cardHigh)) {
            for (size in listOf(7, 30)) {
                val active = days == size
                Box(Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(17.dp))
                    .background(if (active) palette.tripAccent.copy(alpha = .21f) else Color.Transparent)
                    .testTag("trip-days-$size").semantics { selected = active }
                    .hapticClickable { onDays(size) }, contentAlignment = Alignment.Center) {
                    Text(stringResource(if (size == 7) R.string.travel_days_week else R.string.travel_days_month), fontWeight = FontWeight.SemiBold,
                        fontSize = cappedSp(16f), color = if (active) palette.tripAccent else palette.text)
                }
            }
        }
        if (total.capped || total.tripCount == 0) {
            Text(stringResource(if (total.capped) R.string.trip_summary_capped else R.string.trip_summary_none),
                color = palette.textSecondary, fontSize = cappedSp(17f))
        } else {
            Text(formatDistance(total.distanceM.toInt()), color = palette.text, fontWeight = FontWeight.Bold,
                fontSize = cappedSp(36f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(androidx.compose.ui.res.pluralStringResource(R.plurals.travel_summary_counts, total.tripCount, total.tripCount, summaryDuration(context, total.totalMs)),
                color = palette.textSecondary, fontSize = cappedSp(16f))
            Text(stringResource(if (days == 7) R.string.travel_chart_daily else R.string.travel_chart_grouped),
                color = palette.textSecondary, fontSize = cappedSp(13f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (bucket in trend.buckets) {
                    val desc = stringResource(R.string.travel_bucket, bucket.periodStart.format(date),
                        bucket.periodEndInclusive.format(date), formatDistance(bucket.distanceM.toInt()))
                    Column(Modifier.weight(1f).semantics { contentDescription = desc },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth(.63f).fillMaxHeight((bucket.distanceM / maxDistance).toFloat())
                                .clip(RoundedCornerShape(5.dp)).background(
                                    if (bucket == trend.buckets.last()) successColor(palette) else palette.tripAccent))
                        }
                        Text(bucket.periodStart.format(label), color = palette.textSecondary, fontSize = cappedSp(12f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (total.omittedCount > 0) Text(stringResource(R.string.trip_summary_omitted_fmt, total.omittedCount),
            color = palette.muted, fontSize = cappedSp(14f))
    }
}
