package com.ridedeck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ridedeck.app.data.Contact
import com.ridedeck.app.data.PhoneLine
import com.ridedeck.app.data.PhoneMath
import com.ridedeck.app.data.PhonePerson
import com.ridedeck.app.R

@Composable
internal fun PhoneContacts(
    people: List<PhonePerson>,
    locked: Boolean,
    callPerson: (PhonePerson) -> Unit,
    onOpenKeypad: () -> Unit,
) {
    if (people.isEmpty()) return PhoneNotice(
        stringResource(R.string.phone_empty_contacts), stringResource(R.string.phone_open_keypad), onOpenKeypad,
    )
    var query by remember(locked) { mutableStateOf("") }
    var letter by remember { mutableStateOf<Char?>(null) }
    var favorites by remember { mutableStateOf(false) }
    var picking by remember(locked) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun reset() {
        focus.clearFocus()
        query = ""
        letter = null
        favorites = false
    }
    val results = remember(people, query, letter, favorites) { PhoneMath.search(people, query, letter, favorites) }
    if (picking) {
        PhoneLetterPicker(people, onDismiss = { picking = false }) {
            reset()
            letter = it
            picking = false
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 565.dp
        val sideWidth = (maxWidth * 0.237f).coerceIn(150.dp, 218.dp)
        val search: @Composable (Modifier) -> Unit = { modifier ->
            PhoneSearch(modifier, query, locked) { query = it; letter = null }
        }
        val letters: @Composable () -> Unit = {
            val label = if (letter == null) stringResource(R.string.phone_alphabet)
                else stringResource(R.string.phone_letter_filter, letter.toString())
            PhoneTool(
                "phone-alphabet", label, narrow, letter != null, LocalDeckPalette.current.phoneBlue,
                icon = if (letter == null) Icons.Rounded.SortByAlpha else Icons.Rounded.Close,
                shortLabel = letter?.toString(),
            ) {
                focus.clearFocus()
                if (letter == null) picking = true else letter = null
            }
        }
        val stars: @Composable () -> Unit = {
            PhoneTool(
                "phone-favorites", stringResource(R.string.phone_favorites), narrow, favorites,
                LocalDeckPalette.current.phoneStar, Icons.Rounded.Star,
            ) {
                val next = !favorites
                reset()
                favorites = next
            }
        }
        val list: @Composable () -> Unit = {
            if (results.isEmpty()) PhoneNotice(
                stringResource(R.string.phone_no_match), stringResource(R.string.phone_show_all), ::reset,
            ) else PhonePages(results, 4, showPage = true) { person, height ->
                val lines = person.lines
                val summary = if (lines.size == 1) PhoneMath.format(lines.single().number) else {
                    val types = lines.map { lineLabel(it.line) }.distinct().joinToString(", ")
                    androidx.compose.ui.res.pluralStringResource(R.plurals.phone_many_numbers, lines.size, lines.size, types)
                }
                PhoneRow(
                    height, person.name, summary, phoneActionLabel(person), avatar = person.name, starred = person.starred,
                    onCall = { focus.clearFocus(); callPerson(person) },
                )
            }
        }
        if (narrow) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    search(Modifier.weight(1f))
                    letters()
                    stars()
                }
                Box(Modifier.weight(1f)) { list() }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.width(sideWidth).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    search(Modifier.fillMaxWidth())
                    letters()
                    stars()
                }
                Box(Modifier.weight(1f)) { list() }
            }
        }
    }
}

@Composable
private fun PhoneSearch(modifier: Modifier, query: String, locked: Boolean, onQuery: (String) -> Unit) {
    val palette = LocalDeckPalette.current
    val shape = RoundedCornerShape(18.dp)
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.phone_search_label)
    Row(
        modifier.height(68.dp).clip(shape).background(if (palette.isDay) palette.card else Color(0xFF121D30))
            .border(1.dp, palette.border, shape).padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (locked) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(21.dp), tint = palette.muted)
            Text(stringResource(R.string.phone_search_locked), Modifier.padding(start = 7.dp),
                fontSize = cappedSp(15f), color = palette.muted)
        } else {
            BasicTextField(
                value = query,
                onValueChange = { onQuery(it.take(55)) },
                singleLine = true,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("phone-search").semantics { contentDescription = label },
                textStyle = TextStyle(color = palette.text, fontSize = cappedSp(17f)),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                cursorBrush = SolidColor(palette.phoneBlue),
                decorationBox = { field ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isEmpty()) Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = palette.phoneBlue)
                        Box(Modifier.weight(1f).padding(horizontal = 5.dp), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(stringResource(R.string.phone_search), color = palette.muted,
                                fontSize = cappedSp(16f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            field()
                        }
                    }
                },
            )
            if (query.isNotEmpty()) Box(
                Modifier.size(64.dp).clip(CircleShape).testTag("phone-search-clear").pressClickable { onQuery("") },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, stringResource(R.string.phone_clear_search), tint = palette.text) }
        }
    }
}

@Composable
private fun PhoneTool(
    tag: String,
    label: String,
    compact: Boolean,
    active: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    shortLabel: String? = null,
    onClick: () -> Unit,
) {
    val p = LocalDeckPalette.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        (if (compact) Modifier.width(64.dp) else Modifier.fillMaxWidth()).height(68.dp).clip(shape).background(p.phoneCard)
            .then(if (active) Modifier.background(accent.copy(alpha = 0.12f)).border(1.dp, accent.copy(alpha = 0.5f), shape) else Modifier)
            .testTag(tag).pressClickable(selected = active, onClick = onClick)
            .padding(horizontal = if (compact) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (compact) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        Icon(icon, if (compact) label else null, Modifier.size(23.dp), tint = accent)
        if (!compact || shortLabel != null) Text(if (compact) shortLabel.orEmpty() else label, color = if (active) accent else p.text,
            fontWeight = FontWeight.SemiBold, fontSize = cappedSp(17f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PhonePicker(title: String, onDismiss: () -> Unit, body: @Composable () -> Unit) {
    val palette = LocalDeckPalette.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(12.dp).widthIn(max = 850.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(if (palette.isDay) palette.cardHigh else Color(0xFF101B2B)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontSize = cappedSp(22f), fontWeight = FontWeight.SemiBold,
                    color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.size(64.dp).clip(CircleShape).testTag("phone-dismiss").pressClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.phone_close), Modifier.size(28.dp), tint = palette.text)
                }
            }
            body()
        }
    }
}

@Composable
private fun PhoneLetterPicker(people: List<PhonePerson>, onDismiss: () -> Unit, choose: (Char) -> Unit) {
    val palette = LocalDeckPalette.current
    val available = remember(people) { people.map { it.initial }.toSet() }
    val letters = PhoneMath.ALPHABET.toList() + available.filter { it !in PhoneMath.ALPHABET }
    PhonePicker(stringResource(R.string.phone_pick_letter), onDismiss) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(64.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(letters) { letter ->
                val enabled = letter in available
                Box(
                    Modifier.height(64.dp).clip(RoundedCornerShape(14.dp)).background(palette.phoneCard)
                        .testTag("phone-letter-$letter").pressClickable(enabled = enabled) { choose(letter) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(letter.toString(), fontSize = cappedSp(24f), fontWeight = FontWeight.SemiBold,
                        color = if (enabled) palette.text else palette.muted.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
internal fun PhoneNumberPicker(person: PhonePerson, onDismiss: () -> Unit, choose: (Contact) -> Unit) {
    PhonePicker(person.name, onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            person.lines.forEach { line ->
                val label = lineLabel(line.line)
                val number = PhoneMath.format(line.number)
                PhoneRow(
                    80.dp, label, number, stringResource(R.string.phone_call_person, "${person.name} · $label · $number"),
                    avatar = person.name, onCall = { choose(line) },
                )
            }
        }
    }
}

@Composable
internal fun lineLabel(line: PhoneLine) = stringResource(
    when (line) {
        PhoneLine.MOBILE -> R.string.phone_mobile
        PhoneLine.WORK -> R.string.phone_work
        PhoneLine.HOME -> R.string.phone_home
        PhoneLine.OTHER -> R.string.phone_other
    },
)
