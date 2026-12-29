package com.ridedeck.app

import com.ridedeck.app.data.CallKind
import com.ridedeck.app.data.Contact
import com.ridedeck.app.data.PhoneLine
import com.ridedeck.app.data.PhoneMath
import com.ridedeck.app.data.RecentCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRefreshTest {
    @Test fun filterBeforeCollapsingAndKeepDirectionsSeparate() {
        assertEquals(CallKind.REJECTED, PhoneMath.kindOf(5))
        assertEquals(CallKind.BLOCKED, PhoneMath.kindOf(6))
        val kinds = listOf(CallKind.MISSED, CallKind.REJECTED, CallKind.BLOCKED, CallKind.INCOMING, CallKind.OUTGOING, CallKind.MISSED)
        val calls = kinds.mapIndexed { i, kind -> RecentCall("123", null, kind, 6L - i) }
        assertEquals(kinds, PhoneMath.collapse(calls).map { it.kind })
        assertEquals(2, PhoneMath.missedCount(calls))
        val missed = PhoneMath.collapse(calls, missedOnly = true)
        assertEquals(listOf(calls.first().copy(count = 2)), missed)
        assertEquals(2, PhoneMath.missedCount(missed))
        assertEquals(calls[4], PhoneMath.lastOutgoing(calls))
        assertNull(PhoneMath.lastOutgoing(calls.take(4)))
    }

    @Test fun groupOnlyByContactIdAndSearchAllLines() {
        val work = Contact("Çınar", "0212 111 22 33", true, 17L, PhoneLine.WORK)
        val mobile = Contact("Çınar", "+90 532 777 88 99", true, 17L, PhoneLine.MOBILE)
        val other = mobile.copy(contactId = 19L, starred = false)
        val people = PhoneMath.people(PhoneMath.contacts(listOf(work, other, mobile)))
        assertEquals(2, people.size)
        assertEquals(listOf(mobile, work), PhoneMath.search(people, "212 111", null, false).single().lines)
        assertEquals(2, PhoneMath.search(people, "cinar", null, false).size)
        assertEquals(1, PhoneMath.search(people, "0532", null, true).size)
        assertEquals(2, PhoneMath.people(listOf(Contact("Ali", "11"), Contact("Ali", "12"))).size)
        val call = RecentCall("05327778899", null, CallKind.INCOMING, 1L)
        assertEquals("Çınar", PhoneMath.withContactNames(listOf(call), listOf(mobile)).single().name)
        assertNull(PhoneMath.withContactNames(listOf(call), listOf(mobile, other.copy(name = "Ada"))).single().name)
    }

    @Test fun letterPickerRetainsTurkishDistinctionsWhileTypingIgnoresDiacritics() {
        val people = PhoneMath.people(listOf(Contact("ışıl", "11"), Contact("ipek", "12"), Contact("Çağla Şen", "13")))
        assertEquals("ışıl", PhoneMath.search(people, "", 'I', false).single().name)
        assertEquals("ipek", PhoneMath.search(people, "", 'İ', false).single().name)
        assertEquals("Çağla Şen", PhoneMath.search(people, "cagla sen", null, false).single().name)
        assertEquals("İŞ", PhoneMath.initials("ipek Nur şen"))
    }

    @Test fun t9MatchesTheStartOfAnyWordAfterThreeDigitsAndPreservesDigitMatches() {
        val ada = Contact("Ada Kaya", "55511")
        val cinar = Contact("Selin Çınar", "55522")
        val digits = Contact("Ofis", "0232 111 22 33")
        val book = listOf(ada, cinar, digits)
        assertTrue(PhoneMath.matches("23", book, emptyList()).isEmpty())
        assertEquals(listOf(digits, ada), PhoneMath.matches("232", book, emptyList()))
        assertEquals(listOf(cinar), PhoneMath.matches("246", book, emptyList()))
        assertEquals(listOf(ada), PhoneMath.matches("5292", book, emptyList()))
        assertEquals(listOf(digits), PhoneMath.matches("023", book, emptyList()))
        assertTrue(PhoneMath.matches("232#", book, emptyList()).isEmpty())
    }

    @Test fun formatWhileTypingWithoutChangingDialableDigitsOrServiceCodes() {
        assertEquals("0532 12", PhoneMath.format("053212"))
        assertEquals("0532 123 45 67", PhoneMath.format("(0532) 123-4567"))
        assertEquals("+90 532 123 45 67", PhoneMath.format("+905321234567"))
        assertEquals("+1 202 555 0101", PhoneMath.format("+12025550101"))
        assertEquals("*123#", PhoneMath.format("*123#"))
        assertEquals("+", PhoneMath.append("", '+'))
        assertEquals("53", PhoneMath.append("53", '+'))
        val digits = "+905321234567"
        for (n in digits.indices) {
            assertEquals(digits.take(n), PhoneMath.dialable(PhoneMath.format(digits.take(n))))
        }
    }
}
