package com.ridedeck.app.ui

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.ridedeck.app.data.CallKind
import com.ridedeck.app.data.Contact
import com.ridedeck.app.data.PhoneLine
import com.ridedeck.app.data.RecentCall
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** In-memory callbacks only. No dialer, system address book or real calls. */
class PhoneRefreshUiTest {
    @get:Rule val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val moving = mutableStateOf(false)
    private val ada = Contact("Ada Kaya", "05321112233", true, 1L, PhoneLine.MOBILE)
    private val cinar = Contact("Çınar", "05421112233", true, 2L, PhoneLine.MOBILE)
    private val ipek = Contact("İpek", "05551112233", true, 3L)
    private val book = listOf(ada, cinar, ipek, Contact("Işıl", "02123334455"))
    private val log = listOf(
        RecentCall("123", "A", CallKind.MISSED, 6L),
        RecentCall("123", "A", CallKind.REJECTED, 5L),
        RecentCall("123", "A", CallKind.BLOCKED, 4L),
        RecentCall("123", "A", CallKind.MISSED, 3L),
        RecentCall("456", "B", CallKind.OUTGOING, 2L),
        RecentCall("789", "C", CallKind.OUTGOING, 1L),
    )

    private fun show(contacts: List<Contact> = book) {
        compose.setContent {
            DeckTheme {
                PhoneScreen(
                    recents = log, contacts = contacts, hasAccess = true, keypadLocked = moving.value,
                    initialNumber = null, dialerHint = false, onSetDialer = {}, onGrantAccess = {},
                    onDial = { number, _ -> calls.add(number) }, modifier = Modifier.requiredSize(740.dp, 375.dp),
                )
            }
        }
    }

    @Test fun favoritesAndTrueMissedCountsUseSeparateCallButtons() {
        show()
        compose.onAllNodesWithTag("phone-quick-dial").assertCountEquals(3)
        compose.onAllNodesWithTag("phone-row").assertCountEquals(3)
        compose.onNodeWithTag("phone-missed-count", useUnmergedTree = true).assertTextEquals("2")
        compose.onNodeWithTag("phone-tab-missed").performClick()
        compose.onNodeWithTag("phone-row").assertHasNoClickAction()
        compose.onNodeWithTag("phone-row-call").performClick()
        compose.runOnIdle { assertEquals(listOf("123"), calls) }
    }

    @Test fun noFavoritesLeavesFourRowsAndTheNextPageReachesOlderCalls() {
        show(emptyList())
        compose.onAllNodesWithTag("phone-quick-dial").assertCountEquals(0)
        compose.onAllNodesWithTag("phone-row").assertCountEquals(4)
        compose.onNodeWithTag("phone-page-down").performClick()
        compose.onAllNodesWithTag("phone-row").assertCountEquals(2)
        compose.onNodeWithTag("phone-page-down").assertIsNotEnabled()
    }

    @Test fun choosingTheWorkLineRequiresItsOwnHandset() {
        val work = cinar.copy(number = "02124445566", line = PhoneLine.WORK)
        show(book + work)
        compose.onNodeWithTag("phone-tab-contacts").performClick()
        compose.onAllNodesWithTag("phone-row").assertCountEquals(4)
        compose.onNodeWithTag("phone-search").performTextInput("cinar")
        compose.onNodeWithTag("phone-row").assertHasNoClickAction()
        compose.onNodeWithTag("phone-row-call").performClick()
        compose.runOnIdle { assertEquals(emptyList<String>(), calls) }
        val buttons = compose.onAllNodes(hasTestTag("phone-row-call") and hasAnyAncestor(isDialog()))
        buttons.assertCountEquals(2)
        buttons[1].performClick()
        compose.runOnIdle { assertEquals(listOf(work.number), calls) }
    }

    @Test fun motionRemovesTextEntryButRetainsAlphabetAndFavorites() {
        show()
        compose.onNodeWithTag("phone-tab-contacts").performClick()
        compose.onNodeWithTag("phone-search").performTextInput("cinar")
        compose.runOnIdle { moving.value = true }
        compose.onNodeWithTag("phone-search").assertDoesNotExist()
        compose.onAllNodesWithTag("phone-row").assertCountEquals(4)
        compose.onNodeWithTag("phone-alphabet").performClick()
        compose.onNodeWithTag("phone-letter-İ").performClick()
        compose.onNodeWithText("İpek").assertExists()
        compose.onNodeWithText("Işıl").assertDoesNotExist()
        compose.onNodeWithTag("phone-favorites").performClick()
        compose.onAllNodesWithTag("phone-row").assertCountEquals(3)
    }

    @Test fun bothRedialAndT9OnlyFillUntilCallIsPressed() {
        show()
        compose.onNodeWithTag("phone-tab-keypad").performClick()
        compose.onNodeWithTag("phone-suggestion").performClick()
        compose.onNodeWithText("456").assertExists()
        compose.onNodeWithTag("phone-delete").performSemanticsAction(SemanticsActions.OnLongClick)
        "232".forEach { compose.onNodeWithTag("phone-key-$it").performClick() }
        compose.onNodeWithTag("phone-suggestion").performClick()
        compose.onNodeWithText("0532 111 22 33").assertExists()
        compose.runOnIdle { assertEquals(emptyList<String>(), calls) }
        compose.onNodeWithTag("phone-call").performClick()
        compose.runOnIdle { assertEquals(listOf(ada.number), calls); moving.value = true }
        compose.onNodeWithTag("phone-suggestion").assertDoesNotExist()
        compose.onNodeWithTag("phone-call").assertIsNotEnabled()
        compose.onNodeWithTag("phone-delete").assertIsNotEnabled()
    }
}
