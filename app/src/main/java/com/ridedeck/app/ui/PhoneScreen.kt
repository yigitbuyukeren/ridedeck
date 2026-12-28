package com.ridedeck.app.ui

import androidx.compose.material.icons.rounded.Lock

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ridedeck.app.R
import com.ridedeck.app.data.CallKind
import com.ridedeck.app.data.Contact
import com.ridedeck.app.data.PhoneMath
import com.ridedeck.app.data.RecentCall
import java.util.Date

/** Driving: every tap target on this screen is at least this tall. */
private val TAP = 72.dp


private enum class PhoneTab(val label: Int) {
    RECENTS(R.string.phone_recents),
    CONTACTS(R.string.phone_contacts),
    KEYPAD(R.string.phone_keypad),
}

/** In-app phone, CarPlay style: recents, starred contacts and a keypad; the keypad locks while driving. */
@Composable
fun PhoneScreen(
    recents: List<RecentCall>,
    contacts: List<Contact>,
    hasAccess: Boolean,
    keypadLocked: Boolean,
    initialNumber: String?,
    dialerHint: Boolean,
    onSetDialer: () -> Unit,
    onGrantAccess: () -> Unit,
    onDial: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
) {
    var tab by remember(initialNumber) { mutableStateOf(if (initialNumber != null) PhoneTab.KEYPAD else PhoneTab.RECENTS) }
    val palette = LocalDeckPalette.current
    val narrow = isNarrowScreen()
    val context = LocalContext.current
    // Contacts denied permanently: asking again would be a silent no-op, so the only useful action
    // is the app's own system page. Android reports no rationale both before the first ask and after
    // "don't ask again", hence the recorded earlier ask.
    val activity = remember(context) { context.findActivity() }
    // Ask flow: the tap records the ask and freezes the decision for the duration of the dialog;
    // the next resume after it (dialog result, or return from system settings) re-decides.
    var askedOnce by remember { mutableStateOf(false) }
    var askTick by remember { mutableIntStateOf(-1) }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose {}
    }
    val permDeniedForGood = remember(hasAccess, askedOnce, resumeTick, askTick) {
        !hasAccess && askedOnce && resumeTick > askTick && activity != null &&
            phonebookPermissions().none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
    }
    val dialerHintRow: @Composable () -> Unit = {
        DialerHint(onSetDialer = onSetDialer)
    }
    Column(modifier = modifier.padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PhoneTab.entries.forEach { t ->
                val isSelected = t == tab
                Box(
                    modifier = Modifier
                        .weight(1f).height(TAP).clip(RoundedCornerShape(TAP / 2))
                        // Green stays the selected fill; black text keeps it readable instead of white on green.
                        .background(if (isSelected) DeckColors.Green else palette.card)
                        .semantics { this.selected = isSelected }
                        .testTag("phone-tab-${t.name.lowercase()}")
                        .hapticClickable(role = Role.Tab, haptic = RideHaptic.Select) { tab = t },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(t.label),
                        fontSize = cappedSp(if (narrow) 16f else 21f, maxScale = 1.2f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        color = if (isSelected) Color.Black else palette.text,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
        // Upright, the hint sits above; on a short landscape phone it moves into the keypad's
        // left column so it cannot eat the key targets.
        if (!keypadLocked && dialerHint && (narrow || tab != PhoneTab.KEYPAD)) dialerHintRow()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                tab == PhoneTab.KEYPAD -> Keypad(
                    keypadLocked, initialNumber.orEmpty(), contacts, recents, onDial,
                    footer = if (!keypadLocked && dialerHint && !narrow) dialerHintRow else null,
                )
                !hasAccess && keypadLocked -> Notice(stringResource(R.string.panel_park_setup), null) {}
                !hasAccess -> if (permDeniedForGood) {
                    Notice(stringResource(R.string.phone_perm_denied_body), stringResource(R.string.action_open_settings)) {
                        onOpenSettings?.invoke() ?: context.openAppSettings()
                    }
                } else {
                    Notice(stringResource(R.string.phone_need_perm), stringResource(R.string.phone_allow)) {
                        askedOnce = true
                        askTick = resumeTick
                        onGrantAccess()
                    }
                }
                tab == PhoneTab.RECENTS -> RecentsList(recents, onDial) { tab = PhoneTab.KEYPAD }
                else -> ContactsList(contacts, onDial) { tab = PhoneTab.KEYPAD }
            }
        }
    }
}

@Composable
private fun Notice(text: String, action: String?, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, fontSize = 18.sp, color = LocalDeckPalette.current.textSecondary)
        if (action != null) PillButton(action, DeckColors.Green, onAction, textColor = Color.Black)
    }
}

@Composable
private fun DialerHint(onSetDialer: () -> Unit) {
    val palette = LocalDeckPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.card)
            .testTag("phone-dialer-hint").padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.dialer_hint), fontSize = 16.sp, color = palette.textSecondary, modifier = Modifier.weight(1f))
        PillButton(stringResource(R.string.action_set), DeckColors.Blue, onSetDialer, horizontalPadding = 20.dp)
    }
}

@Composable
private fun RecentsList(recents: List<RecentCall>, onDial: (String, String?) -> Unit, onOpenKeypad: () -> Unit) {
    if (recents.isEmpty()) {
        return Notice(stringResource(R.string.phone_empty_recents), stringResource(R.string.phone_open_keypad), onOpenKeypad)
    }
    val unknown = stringResource(R.string.phone_unknown)
    PagedList { state ->
        items(recents, key = { "${it.number}/${it.atMs}" }) { call ->
            val missed = call.kind == CallKind.MISSED
            val title = (call.name ?: call.number.ifBlank { unknown }) + if (call.count > 1) " (${call.count})" else ""
            ContactRow(
                title = title,
                subtitle = if (call.name != null) call.number else null,
                trailing = whenLabel(call.atMs),
                titleColor = if (missed) DeckColors.Red else LocalDeckPalette.current.text,
                leading = {
                    val (icon, tint) = when (call.kind) {
                        CallKind.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived to DeckColors.Green
                        CallKind.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade to DeckColors.Blue
                        CallKind.MISSED -> Icons.AutoMirrored.Rounded.CallMissed to DeckColors.Red
                    }
                    Icon(icon, null, tint = tint, modifier = Modifier.size(32.dp))
                },
                onClick = { onDial(call.number, call.name) },
            )
        }
    }
}

/** The whole address book: starred people first under a star header, then one header per letter. */
@Composable
private fun ContactsList(contacts: List<Contact>, onDial: (String, String?) -> Unit, onOpenKeypad: () -> Unit) {
    if (contacts.isEmpty()) {
        return Notice(stringResource(R.string.phone_empty_contacts), stringResource(R.string.phone_open_keypad), onOpenKeypad)
    }
    val rows = remember(contacts) {
        buildList<Any> {
            var last: Any? = null
            for (c in contacts) {
                val group: Any = if (c.starred) STARRED else PhoneMath.initialOf(c.name)
                if (group != last) { add(group); last = group }
                add(c)
            }
        }
    }
    PagedList { _ ->
        items(rows, key = { if (it is Contact) "c/${it.name}/${it.number}" else "h/$it" }) { row ->
            if (row is Contact) {
                ContactRow(
                    title = row.name, subtitle = row.number, trailing = null,
                    titleColor = LocalDeckPalette.current.text,
                    leading = {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(DeckColors.Blue), contentAlignment = Alignment.Center) {
                            Text(PhoneMath.initialOf(row.name).toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    },
                    onClick = { onDial(row.number, row.name) },
                )
            } else {
                Text(
                    if (row == STARRED) stringResource(R.string.phone_favorites) else row.toString(),
                    fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DeckColors.Blue,
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp),
                )
            }
        }
    }
}

private const val STARRED = "starred"

/** A list row is at most [ROW_HEIGHT] tall (never under [ROW_MIN]) with [ROW_GAP] between rows. */
private val ROW_HEIGHT = 80.dp
private val ROW_MIN = 64.dp
private val ROW_GAP = 8.dp
private const val WANTED_ROWS = 4

/** The row height the paged list chose for the room it has; rows read it to size their contents. */
private val LocalRowHeight = androidx.compose.runtime.compositionLocalOf { ROW_HEIGHT }

/**
 * A list with big page up / page down buttons on the right, because flicking a long list is hard while driving.
 * The viewport is cut to a whole number of rows, so no row is ever sliced in half at the bottom; a page moves
 * by exactly those rows.
 */
@Composable
private fun PagedList(content: androidx.compose.foundation.lazy.LazyListScope.(LazyListState) -> Unit) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val palette = LocalDeckPalette.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Four rows when they fit at a driving-friendly height (64-80 dp each), else as many 80 dp rows as fit.
        val fourFit = (maxHeight - ROW_GAP * (WANTED_ROWS - 1)) / WANTED_ROWS
        val rowHeight = if (fourFit >= ROW_MIN) fourFit.coerceAtMost(ROW_HEIGHT) else ROW_HEIGHT
        val pitch = rowHeight + ROW_GAP
        val rows = ((maxHeight + ROW_GAP) / pitch).toInt().coerceAtLeast(1)
        val viewport = pitch * rows - ROW_GAP
        val pagePx = with(LocalDensity.current) { (pitch * rows).toPx() }
        androidx.compose.runtime.CompositionLocalProvider(LocalRowHeight provides rowHeight) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(viewport)) {
                LazyColumn(
                    state = state, verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    content(state)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(if (isNarrowScreen()) 64.dp else 56.dp)) {
                    listOf(Icons.Rounded.KeyboardArrowUp to -1, Icons.Rounded.KeyboardArrowDown to 1).forEach { (icon, dir) ->
                        val description = stringResource(if (dir < 0) R.string.list_page_up else R.string.list_page_down)
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(palette.card)
                                .pressClickable { scope.launch { state.animateScrollBy(dir * pagePx) } },
                            contentAlignment = Alignment.Center,
                        ) { Icon(icon, description, tint = palette.text, modifier = Modifier.size(34.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactRow(
    title: String,
    subtitle: String?,
    trailing: String?,
    titleColor: Color,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val palette = LocalDeckPalette.current
    val rowHeight = LocalRowHeight.current
    // Upright, the time joins the number underneath so the name gets the whole width.
    val compact = isNarrowScreen()
    val sub = if (compact) listOfNotNull(subtitle, trailing).joinToString(" · ").ifBlank { null } else subtitle
    Row(
        modifier = Modifier
            .fillMaxWidth().height(rowHeight).clip(RoundedCornerShape(20.dp)).background(palette.card)
            .testTag("phone-row")
            .hapticClickable(onClick = onClick).padding(horizontal = if (compact) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { leading() }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title, fontSize = cappedSp(if (compact) 20f else 24f, maxScale = 1.3f),
                lineHeight = cappedSp(if (compact) 24f else 29f, maxScale = 1.3f),
                fontWeight = FontWeight.SemiBold, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (sub != null) Text(
                sub, fontSize = cappedSp(14f, maxScale = 1.3f),
                lineHeight = cappedSp(18f, maxScale = 1.3f),
                color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null && !compact) Text(
            trailing, fontSize = cappedSp(15f, maxScale = 1.3f),
            lineHeight = cappedSp(20f, maxScale = 1.3f),
            color = palette.textSecondary, maxLines = 1,
        )
        Box(Modifier.size(minOf(60.dp, rowHeight - 12.dp)).clip(CircleShape).background(DeckColors.Green), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Call, stringResource(R.string.phone_call), tint = Color.Black, modifier = Modifier.size(28.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Keypad(
    locked: Boolean,
    initial: String,
    contacts: List<Contact>,
    recents: List<RecentCall>,
    onDial: (String, String?) -> Unit,
    footer: (@Composable () -> Unit)? = null,
) {
    var number by remember(initial) { mutableStateOf(PhoneMath.dialable(initial)) }
    var name by remember(initial) { mutableStateOf<String?>(null) }
    val palette = LocalDeckPalette.current
    val haptics = rememberRideHaptics()
    val keyTone = rememberKeypadTone()
    val suggestions = remember(number, contacts, recents) { PhoneMath.matches(number, contacts, recents) }
    val canCall = !locked && PhoneMath.dialable(number).isNotEmpty()
    val portrait = isNarrowScreen()
    val display: @Composable ColumnScope.() -> Unit = {
            // What has been typed; it shrinks for long numbers and says what to do while empty.
            Box(modifier = Modifier.fillMaxWidth().height(64.dp).testTag("phone-number-display"), contentAlignment = Alignment.CenterStart) {
                if (number.isEmpty()) {
                    Text(stringResource(R.string.phone_enter_number), fontSize = cappedSp(28f, maxScale = 1.15f), color = palette.muted)
                } else {
                    Text(
                        number,
                        fontSize = cappedSp(
                            when {
                                number.length <= 10 -> 44f
                                number.length <= 14 -> 36f
                                else -> 28f
                            },
                            maxScale = 1.15f,
                        ),
                        fontWeight = FontWeight.Bold, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (locked) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, null, tint = warningColor(palette), modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.phone_keypad_locked), fontSize = 15.sp, color = warningColor(palette), fontWeight = FontWeight.SemiBold)
                }
            } else {
                // People whose number matches what is typed: a tap fills in the whole number.
                suggestions.forEach { c ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(palette.card)
                            .testTag("phone-suggestion")
                            .pressClickable { number = PhoneMath.dialable(c.number); name = c.name }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            c.name, fontSize = cappedSp(20f, maxScale = 1.2f), fontWeight = FontWeight.SemiBold,
                            color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(c.number, fontSize = cappedSp(14f, maxScale = 1.2f), color = palette.textSecondary, maxLines = 1)
                    }
                }
            }
    }
    val actions: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                // Tap deletes one digit, a long press clears the lot. Always in the same place, so "Call" does not jump.
                val deleteSize = if (portrait) 76.dp else 84.dp
                val canDelete = !locked && number.isNotEmpty()
                val clearAllLabel = stringResource(R.string.phone_delete_all)
                val callForeground = phoneCallForeground(canCall, palette.muted)
                Box(
                    modifier = Modifier
                        .size(deleteSize).clip(CircleShape).background(palette.card)
                        .testTag("phone-delete")
                        .combinedClickable(
                            // No built-in long-press pulse: the RideHaptic calls here already go
                            // through the in-app switch and system haptic settings.
                            hapticFeedbackEnabled = false,
                            enabled = canDelete,
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.phone_delete),
                            onLongClickLabel = clearAllLabel,
                            onClick = {
                                haptics.perform(RideHaptic.Tap)
                                number = PhoneMath.backspace(number); name = null
                            },
                            onLongClick = {
                                haptics.perform(RideHaptic.LongPress)
                                number = ""; name = null
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.phone_delete),
                        tint = if (canDelete) palette.text else palette.muted, modifier = Modifier.size(40.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f).height(72.dp).clip(RoundedCornerShape(36.dp))
                        .background(if (canCall) DeckColors.Green else palette.track)
                        .pressClickable(enabled = canCall, haptic = RideHaptic.Confirm) { onDial(number, name) },
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Call, null, tint = callForeground, modifier = Modifier.size(34.dp))
                    Text(
                        stringResource(R.string.phone_call), fontSize = cappedSp(24f, maxScale = 1.2f),
                        fontWeight = FontWeight.Bold, color = callForeground, maxLines = 1, softWrap = false,
                    )
                }
            }
        
    }
    val phoneKey: @Composable (Char) -> Unit = { key ->
        Box(
            modifier = Modifier
                .fillMaxSize().clip(RoundedCornerShape(20.dp))
                .background(if (locked) palette.track else palette.cardHigh)
                .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                .testTag("phone-key-$key")
                .pressKey(
                    enabled = !locked,
                    // One beep per tap: a long press on 0 replaces the tap, so it beeps once too.
                    onClick = { keyTone(key); number = PhoneMath.append(number, key); name = null },
                    // Hold 0 for +, as on the phone's own keypad.
                    onLongClick = if (key == '0') ({ keyTone(key); number = PhoneMath.append(number, '+'); name = null }) else null,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                key.toString(), fontSize = cappedSp(34f, maxScale = 1.15f),
                fontWeight = FontWeight.SemiBold, color = if (locked) palette.muted else palette.text,
            )
        }
    }
    val keys: @Composable (Modifier) -> Unit = { keyModifier ->
        BoxWithConstraints(keyModifier) {
            if (maxHeight >= KEYPAD_3X4_HEIGHT && maxWidth >= KEYPAD_3X4_WIDTH) {
                KeypadGrid(KEYPAD_3X4, Modifier.fillMaxSize(), phoneKey)
            } else {
                // Too short or too narrow: reflow to fewer columns, keep every key >=64 dp and scroll.
                val rows = keypadFallbackRows(maxWidth)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    KeypadGrid(rows, Modifier.fillMaxWidth().height(keypadRowsHeight(rows.size)), phoneKey)
                }
            }
        }
    }
    if (portrait) {
        // Upright: the number on top, the keys filling the middle, the call button underneath.
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            display()
            keys(Modifier.weight(1f).fillMaxWidth())
            actions()
        }
    } else {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                display()
                Spacer(Modifier.weight(1f))
                actions()
                footer?.invoke()
            }
            keys(Modifier.weight(1.2f).fillMaxHeight())
        }
    }
}

@Composable
private fun whenLabel(atMs: Long): String {
    val context = LocalContext.current
    return when {
        DateUtils.isToday(atMs) -> DateFormat.getTimeFormat(context).format(Date(atMs))
        DateUtils.isToday(atMs + DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.phone_yesterday)
        else -> DateFormat.getDateFormat(context).format(Date(atMs))
    }
}

/** Enabled green call actions use black; a disabled call button keeps the muted foreground. */
internal fun phoneCallForeground(enabled: Boolean, muted: Color): Color =
    if (enabled) Color.Black else muted

/** The host activity behind the Compose context, needed for the permission rationale query. */
private fun Context.findActivity(): Activity? {
    var candidate: Context = this
    while (candidate is ContextWrapper) {
        if (candidate is Activity) return candidate
        candidate = candidate.baseContext
    }
    return null
}

/** The app's own system page: the only place a permanently denied permission can be granted. */
private fun Context.openAppSettings() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
