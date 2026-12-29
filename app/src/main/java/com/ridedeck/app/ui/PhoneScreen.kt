package com.ridedeck.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ridedeck.app.data.Contact
import com.ridedeck.app.data.PhoneMath
import com.ridedeck.app.data.PhonePerson
import com.ridedeck.app.data.RecentCall
import com.ridedeck.app.R

internal val DeckPalette.phoneCard get() = if (isDay) card else Color(0xFF1A2639)
internal val DeckPalette.phoneGreen get() = if (isDay) successColor(this) else Color(0xFF82F5B4)
internal val DeckPalette.phoneBlue get() = if (isDay) DeckColors.RouteBlue else Color(0xFFA1CBFF)
internal val DeckPalette.phoneRed get() = if (isDay) dangerColor(this) else Color(0xFFFFA69E)
internal val DeckPalette.phoneStar get() = if (isDay) warningColor(this) else Color(0xFFFBD085)

private enum class PhoneTab(val label: Int, val icon: ImageVector, val weight: Float) {
    RECENTS(R.string.phone_recents, Icons.Rounded.Schedule, 1.26f),
    MISSED(R.string.phone_missed, Icons.AutoMirrored.Rounded.CallMissed, 1.18f),
    CONTACTS(R.string.phone_contacts, Icons.Rounded.PersonOutline, 0.99f),
    KEYPAD(R.string.phone_keypad, Icons.Rounded.Dialpad, 1.08f),
}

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
    val people = remember(contacts, hasAccess) { if (hasAccess) PhoneMath.people(contacts) else emptyList() }
    val calls = remember(recents, contacts, hasAccess) {
        if (hasAccess) PhoneMath.withContactNames(recents, contacts) else emptyList()
    }
    var choosing by remember(people, keypadLocked) { mutableStateOf<PhonePerson?>(null) }
    val callPerson: (PhonePerson) -> Unit = { person ->
        if (person.lines.size > 1) choosing = person else onDial(person.lines.single().number, person.name)
    }
    choosing?.let { person ->
        PhoneNumberPicker(person, onDismiss = { choosing = null }) { line ->
            choosing = null
            onDial(line.number, person.name)
        }
    }
    BoxWithConstraints(modifier = modifier.padding(start = 6.dp)) {
        val narrow = maxWidth < 520.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneTabs(tab, if (hasAccess) PhoneMath.missedCount(recents) else 0) { tab = it }
            if (!keypadLocked && dialerHint && (narrow || tab != PhoneTab.KEYPAD)) dialerHintRow()
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    tab == PhoneTab.KEYPAD -> PhoneKeypad(
                        keypadLocked, initialNumber.orEmpty(), if (hasAccess) contacts else emptyList(), calls, onDial, narrow,
                        footer = if (!keypadLocked && dialerHint && !narrow) dialerHintRow else null,
                    )
                    !hasAccess && keypadLocked -> PhoneNotice(stringResource(R.string.panel_park_setup), null) {}
                    !hasAccess -> if (permDeniedForGood) {
                        PhoneNotice(stringResource(R.string.phone_perm_denied_body), stringResource(R.string.action_open_settings)) {
                            onOpenSettings?.invoke() ?: context.openAppSettings()
                        }
                    } else {
                        PhoneNotice(stringResource(R.string.phone_need_perm), stringResource(R.string.phone_allow)) {
                            askedOnce = true
                            askTick = resumeTick
                            onGrantAccess()
                        }
                    }
                    tab == PhoneTab.CONTACTS -> PhoneContacts(people, keypadLocked, callPerson) { tab = PhoneTab.KEYPAD }
                    else -> PhoneRecents(calls, people, tab == PhoneTab.MISSED, onDial, callPerson) {
                        tab = PhoneTab.KEYPAD
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneTabs(tab: PhoneTab, missed: Int, choose: (PhoneTab) -> Unit) {
    val palette = LocalDeckPalette.current
    val shape = RoundedCornerShape(19.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().clip(shape).background(palette.phoneCard).border(1.dp, palette.border, shape)) {
        val compact = maxWidth < 620.dp
        val small = maxWidth < 440.dp
        val labelSize = if (small) 13f else if (maxWidth < 710.dp) 16f else 18f
        Row(Modifier.fillMaxWidth().selectableGroup().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            PhoneTab.entries.forEach { t ->
                val selected = tab == t
                val accent = if (t == PhoneTab.MISSED) palette.phoneRed else palette.phoneGreen
                val ink = if (selected) accent else palette.text
                val pill = RoundedCornerShape(16.dp)
                Row(
                    Modifier.weight(if (small) 1f else t.weight).height(64.dp).clip(pill)
                        .then(if (selected) Modifier.background(accent.copy(alpha = 0.12f))
                            .border(1.dp, accent.copy(alpha = 0.4f), pill) else Modifier)
                        .testTag("phone-tab-${t.name.lowercase()}")
                        .pressClickable(role = Role.Tab, selected = selected, haptic = RideHaptic.Select) { choose(t) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 7.dp, Alignment.CenterHorizontally),
                ) {
                    if (!compact) Icon(t.icon, null, Modifier.size(22.dp), tint = ink)
                    Text(
                        stringResource(t.label), color = ink, fontWeight = FontWeight.SemiBold,
                        fontSize = cappedSp(labelSize),
                        maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (t == PhoneTab.MISSED && missed > 0) {
                        Box(Modifier.clip(CircleShape).background(Color(0xFFF7847B)).defaultMinSize(21.dp, 21.dp), Alignment.Center) {
                            Text(missed.toString(), fontSize = cappedSp(13f), color = Color.Black, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp).testTag("phone-missed-count"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PhoneNotice(text: String, action: String?, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, fontSize = cappedSp(18f), color = LocalDeckPalette.current.textSecondary)
        if (action != null) PillButton(action, DeckColors.Green, onAction, textColor = Color.Black)
    }
}

@Composable
private fun DialerHint(onSetDialer: () -> Unit) {
    val palette = LocalDeckPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.phoneCard)
            .testTag("phone-dialer-hint").padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.dialer_hint), fontSize = cappedSp(16f), color = palette.textSecondary, modifier = Modifier.weight(1f))
        PillButton(stringResource(R.string.action_set), DeckColors.Blue, onSetDialer, horizontalPadding = 16.dp, minHeight = 64.dp, fontSize = cappedSp(18f))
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
