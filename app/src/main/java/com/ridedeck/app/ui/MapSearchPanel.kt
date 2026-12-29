package com.ridedeck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridedeck.app.R
import com.ridedeck.app.data.Geo
import com.ridedeck.app.data.GeoPoint
import com.ridedeck.app.data.NavUi
import com.ridedeck.app.data.Place
import com.ridedeck.app.data.PlaceKind
import com.ridedeck.app.data.SavedPlace
import kotlinx.coroutines.delay

/** One-shot request from the parked dashboard. Normal map entry never opens the keyboard. */
internal val LocalPanelSearch = androidx.compose.runtime.compositionLocalOf<(() -> Boolean)?> { null }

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
    val consumeSearch = LocalPanelSearch.current
    LaunchedEffect(consumeSearch != null) {
        if (consumeSearch?.invoke() == true && !locked && !typing) onFocus()
    }
    // Delete immediately. Only this in-memory copy expires, even if the section scrolls away.
    var undo by remember(locked) { mutableStateOf<List<Place>?>(null) }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(RECENTS_UNDO_MS)
            undo = null
        }
    }
    GlassPanel(Modifier.fillMaxWidth().testTag("map-search-panel")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // The query is typed on the app's own keyboard; this box just shows it and opens the keyboard.
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
                    .background(MapSurface).hapticClickable(enabled = !locked, onClick = onFocus)
                    .padding(start = 14.dp, end = if (ui.query.isNotEmpty()) 0.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = MapAccent, modifier = Modifier.size(28.dp))
                Text(
                    text = when {
                        ui.query.isEmpty() -> stringResource(R.string.where_to)
                        typing -> ui.query + "▏"
                        else -> ui.query
                    },
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                    fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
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
            ) {
                if (ui.loading) {
                    item { SearchStatus(stringResource(R.string.route_computing)) }
                } else if (ui.searching) {
                    item { SearchStatus(stringResource(R.string.searching)) }
                } else if (ui.error != null) {
                    item { SearchStatus(ui.error, DeckColors.Orange) }
                }
                if (locked) {
                    item { SearchStatus(stringResource(R.string.map_edit_parked), DeckColors.Orange) }
                    return@LazyColumn
                }
                val suggestion = ui.suggestion
                if (suggestion != null && ui.results.isEmpty() && !ui.searching) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(MapSurface)
                                .pressClickable(enabled = !locked, onClick = { onSuggestion(suggestion) }).padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text(stringResource(R.string.did_you_mean_fmt, suggestion), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                    }
                }
                val resultsFor = ui.resultsFor
                if (resultsFor != null && ui.results.isNotEmpty()) {
                    item {
                        SearchStatus(stringResource(R.string.search_results_for_fmt, resultsFor))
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
                            if (places.isNotEmpty() || recents.isNotEmpty() || undo != null) {
                                HorizontalDivider(color = MapDivider)
                            }
                            Text(
                                stringResource(when {
                                    ui.error != null -> R.string.hint_long_press
                                    ui.query.isNotBlank() -> R.string.map_search_again
                                    places.isEmpty() -> R.string.saved_hint
                                    else -> R.string.hint_long_press
                                }),
                                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp),
                                fontSize = 14.sp, lineHeight = 20.sp, color = MapPanelText,
                            )
                        }
                    }
                }
                itemsIndexed(ui.results) { index, place ->
                    if (index > 0) HorizontalDivider(color = MapDivider)
                    val saved = places.any { Geo.distance(it.place.point, place.point) < SAVED_SPOT_M }
                    val saveAction = stringResource(if (saved) R.string.save_place_remove_desc else R.string.save_place_add_desc)
                    val saveState = stringResource(if (saved) R.string.map_state_on else R.string.map_state_off)
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DestinationLabel(
                            place = place, here = here, detail = place.detail,
                            modifier = Modifier.weight(1f).heightIn(min = 64.dp)
                                .hapticClickable(haptic = RideHaptic.Select) { onSelect(place) }
                                .padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
                        )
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
private fun SearchStatus(text: String, color: Color = MapPanelText) {
    Text(
        text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        fontSize = 15.sp, lineHeight = 20.sp, color = color,
    )
}

@Composable
private fun DestinationLabel(place: Place, here: GeoPoint?, modifier: Modifier = Modifier, detail: String = "") {
    val distance = here?.let { formatDistance(Geo.distance(it, place.point).toInt()) }
    // Keep the destination readable when larger type would let the distance take most of the row.
    val stack = LocalDensity.current.fontScale >= 1.5f
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(
                place.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotBlank() && detail != place.name) {
                Text(detail, fontSize = 14.sp, lineHeight = 20.sp, color = MapPanelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (stack && distance != null) DestinationDistance(distance)
        }
        if (!stack && distance != null) DestinationDistance(distance)
    }
}

@Composable
private fun DestinationDistance(distance: String) {
    Text(distance, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MapAccent, maxLines = 1)
}

@Composable
private fun RecentTiles(
    recents: List<Place>,
    onGo: (Place) -> Unit,
    canUndo: Boolean,
    onClear: () -> Unit,
    onUndo: () -> Unit,
    here: GeoPoint? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val title = Modifier.weight(1f).padding(start = 10.dp)
            if (canUndo) {
                Text(stringResource(R.string.recents_cleared_undo), modifier = title, fontSize = 15.sp, color = MapPanelText)
            } else {
                Text(
                    stringResource(R.string.map_recent_destinations), modifier = title.semantics { heading() },
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MapPanelText,
                )
            }
            // Limit the clear action to half the row, with only its padded label accepting taps.
            val action = if (canUndo) Modifier else Modifier.weight(1f).wrapContentWidth(Alignment.End)
            Box(
                modifier = action.heightIn(min = 64.dp).widthIn(min = 64.dp)
                    .pressClickable(
                        haptic = if (canUndo) RideHaptic.Confirm else RideHaptic.Reject,
                        onClick = if (canUndo) onUndo else onClear,
                    ).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (canUndo) R.string.recents_undo else R.string.recents_clear),
                    fontSize = if (canUndo) 16.sp else 14.sp, fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End, color = MapAccent,
                )
            }
        }
        if (canUndo) return@Column
        recents.forEachIndexed { index, place ->
            HorizontalDivider(modifier = Modifier.padding(start = if (index == 0) 0.dp else 48.dp), color = MapDivider)
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .pressClickable(pressedScale = 0.97f) { onGo(place) }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.History, null, tint = MapAccent, modifier = Modifier.size(26.dp))
                DestinationLabel(place, here, Modifier.weight(1f))
            }
        }
    }
}

/** One tap to route. The separate X opens the remove confirmation. */
@Composable
private fun SavedTiles(places: List<SavedPlace>, onGo: (Place) -> Unit, onRemove: (SavedPlace) -> Unit) {
    var confirm by remember { mutableStateOf<SavedPlace?>(null) }
    val removeLabel = stringResource(R.string.delete_place_action)
    LazyRow(verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(places) { index, sp ->
            if (index > 0) VerticalDivider(Modifier.height(32.dp), color = MapDivider)
            Row(
                modifier = Modifier.heightIn(min = 64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.widthIn(min = 64.dp).heightIn(min = 64.dp)
                        .hapticClickable(haptic = RideHaptic.Select) { onGo(sp.place) }
                        .padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val (icon, tint) = when (sp.kind) {
                        PlaceKind.HOME -> Icons.Rounded.Home to MapAccent
                        PlaceKind.WORK -> Icons.Rounded.Work to DeckColors.Cyan
                        PlaceKind.FAVORITE -> Icons.Rounded.Star to DeckColors.Orange
                    }
                    Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
                    Column(modifier = Modifier.padding(start = 10.dp).widthIn(max = 130.dp)) {
                        val label = savedLabel(sp)
                        Text(
                            label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (sp.place.name.isNotBlank() && sp.place.name != label) {
                            Text(sp.place.name, fontSize = 14.sp, lineHeight = 20.sp, color = MapPanelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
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
