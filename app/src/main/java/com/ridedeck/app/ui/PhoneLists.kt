package com.ridedeck.app.ui

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ridedeck.app.data.CallKind
import com.ridedeck.app.data.PhoneMath
import com.ridedeck.app.data.PhonePerson
import com.ridedeck.app.data.RecentCall
import com.ridedeck.app.R
import java.util.Date

@Composable
internal fun PhoneRecents(
    recents: List<RecentCall>,
    people: List<PhonePerson>,
    missedOnly: Boolean,
    onDial: (String, String?) -> Unit,
    callPerson: (PhonePerson) -> Unit,
    onOpenKeypad: () -> Unit,
) {
    val calls = remember(recents, missedOnly) { PhoneMath.collapse(recents, missedOnly) }
    val favorites = remember(people) { people.filter { it.starred }.take(3) }
    val palette = LocalDeckPalette.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (favorites.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 500.dp
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    favorites.forEach { person ->
                        val label = phoneActionLabel(person)
                        val shape = RoundedCornerShape(18.dp)
                        Row(
                            Modifier.weight(1f).height(66.dp).clip(shape).background(palette.phoneCard)
                                .border(1.dp, palette.border, shape).testTag("phone-quick-dial")
                                .semantics { contentDescription = label }
                                .pressClickable { callPerson(person) }.padding(horizontal = if (compact) 6.dp else 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 9.dp),
                        ) {
                            Icon(Icons.Rounded.Star, null, Modifier.size(if (compact) 15.dp else 19.dp), tint = palette.phoneStar)
                            Text(person.name, Modifier.weight(1f), color = palette.text, fontWeight = FontWeight.SemiBold,
                                maxLines = if (compact) 2 else 1, fontSize = cappedSp(if (compact) 14f else 19f), overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.Call, null, Modifier.size(if (compact) 19.dp else 24.dp), tint = palette.phoneGreen)
                        }
                    }
                    repeat(3 - favorites.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (calls.isEmpty()) {
            PhoneNotice(
                stringResource(if (missedOnly) R.string.phone_empty_missed else R.string.phone_empty_recents),
                stringResource(R.string.phone_open_keypad), onOpenKeypad,
            )
        } else {
            key(missedOnly) {
                PhonePages(calls, if (favorites.isEmpty()) 4 else 3, showPage = false) { call, height ->
                    val number = PhoneMath.format(call.number)
                    val name = call.name?.takeIf { it.isNotBlank() }
                    val title = name ?: number.ifBlank { stringResource(R.string.phone_unknown) }
                    PhoneRow(
                        height, title, if (name == null) null else number,
                        stringResource(R.string.phone_call_person, title), avatar = name,
                        recent = call, onCall = { onDial(call.number, name) },
                    )
                }
            }
        }
    }
}

/** Page by complete rows. Reserve space for the controls even on the final, shorter page. */
@Composable
internal fun <T> PhonePages(
    items: List<T>,
    wanted: Int,
    showPage: Boolean,
    row: @Composable (T, Dp) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 6.dp
        val rows = ((maxHeight + gap) / (64.dp + gap)).toInt().coerceIn(1, wanted)
        val height = ((maxHeight - gap * (rows - 1)) / rows).coerceIn(64.dp, 84.dp)
        val pageCount = (items.size + rows - 1) / rows
        var page by remember(items, rows) { mutableIntStateOf(0) }
        val palette = LocalDeckPalette.current
        val compact = rows == 1
        val pageVisible = showPage && height * rows + gap * (rows - 1) >= 164.dp
        val buttonHeight = if (compact) 64.dp else ((height * rows - (if (pageVisible) 28.dp else 0.dp)) / 2).coerceIn(64.dp, 84.dp)
        val button: @Composable (Boolean) -> Unit = { up ->
            val enabled = if (up) page > 0 else page + 1 < pageCount
            Box(
                Modifier.size(64.dp, buttonHeight).clip(RoundedCornerShape(17.dp)).background(palette.phoneCard)
                    .testTag(if (up) "phone-page-up" else "phone-page-down")
                    .pressClickable(enabled = enabled) { if (enabled) page += if (up) -1 else 1 },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (up) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    stringResource(if (up) R.string.list_page_up else R.string.list_page_down),
                    Modifier.size(32.dp), tint = if (enabled) palette.text else palette.muted.copy(alpha = 0.45f),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().height(height * rows + gap * (rows - 1)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                for (i in page * rows until minOf(items.size, (page + 1) * rows)) row(items[i], height)
            }
            if (compact) {
                button(true)
                button(false)
            } else {
                Column(
                    Modifier.fillMaxHeight().width(64.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    button(true)
                    if (pageVisible) Text(
                        "${page + 1}/$pageCount", fontSize = cappedSp(15f), color = palette.muted, fontWeight = FontWeight.SemiBold,
                    )
                    button(false)
                }
            }
        }
    }
}

@Composable
internal fun phoneActionLabel(person: PhonePerson) =
    stringResource(if (person.lines.size == 1) R.string.phone_call_person else R.string.phone_pick_number, person.name)

@Composable
internal fun PhoneRow(
    height: Dp,
    title: String,
    subtitle: String?,
    callLabel: String,
    avatar: String?,
    starred: Boolean = false,
    recent: RecentCall? = null,
    onCall: () -> Unit,
) {
    val palette = LocalDeckPalette.current
    val missed = recent?.kind == CallKind.MISSED
    val start = when {
        missed -> if (palette.isDay) Color(0xFFFFEAE9) else Color(0xFF302635)
        palette.isDay -> palette.card
        else -> Color(0xFF1D2A3C)
    }
    val time = recent?.let { whenLabel(it.atMs) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(start, palette.phoneCard))).testTag("phone-row"),
    ) {
        val compact = maxWidth < 420.dp
        val showAvatar = maxWidth >= 245.dp
        val gap = if (compact) 6.dp else 12.dp
        Row(
            Modifier.fillMaxSize().padding(start = gap, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            if (showAvatar) PhoneAvatar(avatar, if (compact) 40.dp else 50.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        title, Modifier.weight(1f, fill = false), color = palette.text, fontSize = cappedSp(if (compact) 18f else 23f),
                        lineHeight = cappedSp(if (compact) 22f else 27f), fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (starred) Icon(Icons.Rounded.Star, stringResource(R.string.phone_favorites), Modifier.size(16.dp), tint = palette.phoneStar)
                    if (recent != null && recent.count > 1) Text("×${recent.count}", fontSize = cappedSp(15f), color = palette.muted)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (recent != null) Direction(recent.kind, compact)
                    val sub = listOfNotNull(subtitle, time.takeIf { compact }).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(
                        (if (recent != null) " · " else "") + sub, color = palette.textSecondary,
                        fontSize = cappedSp(if (compact) 13f else 16f), lineHeight = cappedSp(19f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!compact && time != null) Text(time, fontSize = cappedSp(18f), color = if (missed) palette.phoneRed else palette.textSecondary)
            Box(
                Modifier.size(64.dp).clip(CircleShape).testTag("phone-row-call").pressClickable(haptic = RideHaptic.Confirm, onClick = onCall),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(palette.phoneGreen.copy(alpha = 0.14f)), Alignment.Center) {
                    Icon(Icons.Rounded.Call, callLabel, Modifier.size(28.dp), tint = palette.phoneGreen)
                }
            }
        }
    }
}

@Composable
private fun Direction(kind: CallKind, compact: Boolean) {
    val p = LocalDeckPalette.current
    val (icon, label, tint) = when (kind) {
        CallKind.INCOMING -> Triple(Icons.AutoMirrored.Rounded.CallReceived, R.string.phone_incoming, p.phoneGreen)
        CallKind.OUTGOING -> Triple(Icons.AutoMirrored.Rounded.CallMade, R.string.phone_outgoing, p.phoneBlue)
        CallKind.MISSED -> Triple(Icons.AutoMirrored.Rounded.CallMissed, R.string.phone_missed, p.phoneRed)
        CallKind.REJECTED -> Triple(Icons.Rounded.CallEnd, R.string.phone_rejected, p.phoneRed)
        CallKind.BLOCKED -> Triple(Icons.Rounded.Block, R.string.phone_blocked, p.muted)
    }
    Icon(icon, null, Modifier.size(17.dp), tint)
    Text(stringResource(label), color = tint, fontWeight = FontWeight.Medium, fontSize = cappedSp(if (compact) 13f else 15f), maxLines = 1)
}

private val avatarColors = listOf(
    Color(0xFF304D65) to Color(0xFFC8EAFA), Color(0xFF543748) to Color(0xFFFFD1D6),
    Color(0xFF363C68) to Color(0xFFD4D9FF), Color(0xFF254B48) to Color(0xFFBAF5DC),
    Color(0xFF3B4359) to Color(0xFFDBE6FF), Color(0xFF50415F) to Color(0xFFEBD5FF),
)

@Composable
internal fun PhoneAvatar(name: String?, size: Dp) {
    val (fill, ink) = avatarColors[Math.floorMod(name.hashCode(), avatarColors.size)]
    Box(Modifier.size(size).clip(CircleShape).background(fill), Alignment.Center) {
        if (name.isNullOrBlank()) Icon(Icons.Rounded.PersonOutline, null, Modifier.size(28.dp), ink)
        else Text(PhoneMath.initials(name), fontSize = cappedSp(if (size < 48.dp) 15f else 18f), fontWeight = FontWeight.Bold, color = ink)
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
