package com.ridedeck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridedeck.app.R

/** One permission the first-launch screen asks for, with the action that fits its current state. */
data class PermissionRow(
    val title: String,
    val description: String,
    val granted: Boolean,
    val actionLabel: String,
    val onAction: () -> Unit,
)

/**
 * Shown on first launch: only the location permission, which the speedometer cannot do without.
 * Every other permission is asked for where its feature is switched on. "Later" skips.
 */
@Composable
fun PermissionIntro(row: PermissionRow, onClose: () -> Unit, onOpenReadiness: (() -> Unit)? = null) {
    val palette = LocalDeckPalette.current
    Box(modifier = Modifier.fillMaxSize().background(palette.wallpaper), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.fillMaxHeight().symmetricSafePadding().padding(horizontal = 32.dp, vertical = 12.dp).widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The reason and permission card scroll; the 64dp actions stay reachable.
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.perm_intro_title), fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    color = palette.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.perm_intro_sub), fontSize = 15.sp, color = palette.textSecondary, textAlign = TextAlign.Center)
                PermissionCard(row)
                val disclosure = stringResource(R.string.perm_intro_location_why)
                if (row.description != disclosure) {
                    Text(disclosure, fontSize = 13.sp, lineHeight = 17.sp,
                        color = palette.textSecondary, textAlign = TextAlign.Center)
                }
            }
            val done: @Composable (Modifier) -> Unit = { modifier ->
                PillButton(
                    stringResource(if (row.granted) R.string.perm_intro_done else R.string.perm_intro_later),
                    if (row.granted) DeckColors.RouteBlue else palette.cardHigh, onClose, modifier,
                    textColor = if (row.granted) Color.White else palette.text, minHeight = 64.dp,
                    fontSize = cappedSp(18f), horizontalPadding = 10.dp,
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (onOpenReadiness == null) done(Modifier.fillMaxWidth())
                else if (maxWidth >= 400.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton(stringResource(R.string.readiness_title), palette.cardHigh, onOpenReadiness,
                            Modifier.weight(1f), textColor = palette.text, minHeight = 64.dp,
                            fontSize = cappedSp(18f), horizontalPadding = 10.dp)
                        done(Modifier.weight(1f))
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillButton(stringResource(R.string.readiness_title), palette.cardHigh, onOpenReadiness,
                        Modifier.fillMaxWidth(), textColor = palette.text, minHeight = 64.dp,
                        fontSize = cappedSp(16f), horizontalPadding = 8.dp)
                    done(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(row: PermissionRow) {
    val palette = LocalDeckPalette.current
    Row(
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(palette.cardHigh).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(row.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.text)
            Text(row.description, fontSize = 13.sp, lineHeight = 16.sp, color = palette.textSecondary)
        }
        if (row.granted) Text(stringResource(R.string.perm_granted), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = successColor(palette))
        else PillButton(row.actionLabel, DeckColors.RouteBlue, row.onAction, textColor = Color.White, minHeight = 64.dp, fontSize = 16.sp, horizontalPadding = 18.dp, singleLine = true)
    }
}
