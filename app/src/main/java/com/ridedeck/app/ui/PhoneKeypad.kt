package com.ridedeck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ridedeck.app.data.Contact
import com.ridedeck.app.data.PhoneLine
import com.ridedeck.app.data.PhoneMath
import com.ridedeck.app.data.RecentCall
import com.ridedeck.app.R

@Composable
internal fun PhoneKeypad(
    locked: Boolean,
    initial: String,
    contacts: List<Contact>,
    recents: List<RecentCall>,
    onDial: (String, String?) -> Unit,
    narrow: Boolean,
    footer: (@Composable () -> Unit)?,
) {
    var number by remember(initial) { mutableStateOf(PhoneMath.dialable(initial)) }
    var picked by remember(initial) { mutableStateOf<Contact?>(null) }
    val palette = LocalDeckPalette.current
    val keyTone = rememberKeypadTone()
    fun edit(value: String) {
        if (locked) return
        number = value
        picked = null
    }
    val display: @Composable () -> Unit = {
        NumberDisplay(number, locked, onDelete = { edit(PhoneMath.backspace(number)) }, onClear = { edit("") })
    }
    val suggestions: @Composable (Modifier) -> Unit = { modifier ->
        KeypadSuggestions(modifier, locked, number, picked, contacts, recents) { contact ->
            if (!locked) {
                picked = contact
                number = PhoneMath.dialable(contact.number)
            }
        }
    }
    val call: @Composable () -> Unit = {
        val enabled = !locked && number.any { it in "0123456789*#" }
        val foreground = phoneCallForeground(enabled, palette.muted)
        Row(
            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(23.dp))
                .background(if (enabled) Color(0xFF57E797) else palette.phoneCard)
                .testTag("phone-call").pressClickable(enabled = enabled, haptic = RideHaptic.Confirm) {
                    if (enabled) onDial(number, picked?.name?.takeIf { it.isNotBlank() })
                },
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Call, null, Modifier.size(30.dp), tint = foreground)
            Text(stringResource(R.string.phone_call), fontSize = cappedSp(24f), fontWeight = FontWeight.Bold, color = foreground)
        }
    }
    val keys: @Composable (Modifier) -> Unit = { modifier ->
        PhoneDigits(modifier, locked) { key ->
            if (!locked) {
                keyTone(if (key == '+') '0' else key)
                edit(PhoneMath.append(number, key))
            }
        }
    }
    if (narrow) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val room = (maxHeight - KEYPAD_3X4_HEIGHT - 160.dp).coerceIn(64.dp, 138.dp)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                display()
                suggestions(Modifier.fillMaxWidth().height(room))
                keys(Modifier.weight(1f).fillMaxWidth())
                call()
            }
        }
    } else {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(0.91f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                display()
                suggestions(Modifier.weight(1f).fillMaxWidth())
                call()
                footer?.invoke()
            }
            keys(Modifier.weight(1.09f).fillMaxHeight())
        }
    }
}

@Composable
private fun NumberDisplay(number: String, locked: Boolean, onDelete: () -> Unit, onClear: () -> Unit) {
    val p = LocalDeckPalette.current
    val shape = RoundedCornerShape(18.dp)
    val canDelete = !locked && number.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().height(68.dp).clip(shape).background(if (p.isDay) p.card else Color(0xFF101B2B))
            .border(1.dp, p.border, shape).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(Modifier.weight(1f).testTag("phone-number-display")) {
            if (locked || number.isEmpty()) {
                Text(stringResource(if (locked) R.string.phone_locked else R.string.phone_enter_number),
                    fontSize = cappedSp(if (maxWidth < 205.dp) 19f else 24f), color = p.muted, maxLines = 2)
            } else {
                val formatted = PhoneMath.format(number)
                val size = (maxWidth.value / (formatted.length * 0.65f)).coerceIn(16f, 34f)
                Text(
                    formatted, fontSize = cappedSp(size, 1.05f), lineHeight = cappedSp(size * 1.12f, 1.05f),
                    fontWeight = FontWeight.SemiBold, color = p.text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            Modifier.size(64.dp).clip(CircleShape).testTag("phone-delete")
                .pressClickable(
                    enabled = canDelete, onLongClickLabel = stringResource(R.string.phone_delete_all),
                    onLongClick = onClear, onClick = onDelete,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.phone_delete), Modifier.size(33.dp),
                tint = if (canDelete) p.text else p.muted.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun KeypadSuggestions(
    modifier: Modifier,
    locked: Boolean,
    number: String,
    picked: Contact?,
    contacts: List<Contact>,
    recents: List<RecentCall>,
    onPick: (Contact) -> Unit,
) {
    val p = LocalDeckPalette.current
    val suggestions = remember(number, picked, contacts, recents, locked) {
        when {
            locked || picked != null -> emptyList()
            number.isEmpty() -> listOfNotNull(PhoneMath.lastOutgoing(recents)?.let { Contact(it.name.orEmpty(), it.number) })
            else -> PhoneMath.matches(number, contacts, recents)
        }
    }
    BoxWithConstraints(modifier) {
        val showHeading = number.isEmpty() && suggestions.isNotEmpty() && maxHeight >= 96.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            when {
                locked -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(22.dp), tint = warningColor(p))
                    Text(stringResource(R.string.phone_keypad_locked), fontSize = cappedSp(15f), color = warningColor(p))
                }
                picked != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(24.dp), tint = p.phoneGreen)
                    Text(picked.name.ifBlank { stringResource(R.string.phone_ready) }, fontSize = cappedSp(19f), color = p.text,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                suggestions.isEmpty() -> Text(
                    stringResource(if (number.length < 3) R.string.phone_t9_hint else R.string.phone_no_match),
                    Modifier.padding(horizontal = 8.dp), color = p.muted, fontSize = cappedSp(16f),
                )
                else -> {
                    if (showHeading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp), tint = p.muted)
                        Text(stringResource(R.string.phone_last_outgoing), color = p.muted, fontSize = cappedSp(15f))
                    }
                    suggestions.forEach { c ->
                        val displayName = c.name.ifBlank { stringResource(R.string.phone_last_outgoing) }
                        val formatted = PhoneMath.format(c.number)
                        val detail = if (c.line == PhoneLine.OTHER) formatted else "${lineLabel(c.line)} · $formatted"
                        val label = stringResource(R.string.phone_fill_number, displayName, formatted)
                        Row(
                            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(p.phoneCard)
                                .testTag("phone-suggestion").semantics { contentDescription = label }
                                .pressClickable { onPick(c) }.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            PhoneAvatar(c.name, 42.dp)
                            Column(Modifier.weight(1f)) {
                                Text(displayName, color = p.text, fontSize = cappedSp(19f), maxLines = 1,
                                    fontWeight = FontWeight.SemiBold, overflow = TextOverflow.Ellipsis)
                                Text(detail, fontSize = cappedSp(14f), color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.SouthWest, null, Modifier.size(22.dp), tint = p.phoneBlue)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneDigits(modifier: Modifier, locked: Boolean, onKey: (Char) -> Unit) {
    val p = LocalDeckPalette.current
    val shape = RoundedCornerShape(18.dp)
    val plus = stringResource(R.string.phone_plus)
    val phoneKey: @Composable (Char) -> Unit = { key ->
        val fill = when {
            locked -> p.track
            p.isDay -> p.card
            key == '*' || key == '#' -> Color(0xFF172238)
            else -> Color(0xFF24334A)
        }
        Box(
            Modifier.fillMaxSize().clip(shape).background(Brush.linearGradient(listOf(fill, p.phoneCard)))
                .border(1.dp, p.border, shape).testTag("phone-key-$key")
                .semantics { role = Role.Button; if (key == '0') contentDescription = plus }
                .pressKey(
                    enabled = !locked, onClick = { onKey(key) },
                    onLongClick = if (key == '0') ({ onKey('+') }) else null,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(key.toString(), fontSize = cappedSp(36f), lineHeight = cappedSp(40f), fontWeight = FontWeight.SemiBold,
                color = if (locked) p.muted else p.text, textAlign = TextAlign.Center)
            if (key == '0') Text("+", Modifier.align(Alignment.BottomCenter), fontSize = cappedSp(14f), lineHeight = cappedSp(15f),
                color = if (locked) p.muted else p.textSecondary)
        }
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        if (maxHeight >= KEYPAD_3X4_HEIGHT && maxWidth >= KEYPAD_3X4_WIDTH) {
            KeypadGrid(KEYPAD_3X4, Modifier.fillMaxWidth().height(minOf(maxHeight, 360.dp)), phoneKey)
        } else {
            val rows = keypadFallbackRows(maxWidth)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                KeypadGrid(rows, Modifier.fillMaxWidth().height(keypadRowsHeight(rows.size)), phoneKey)
            }
        }
    }
}
