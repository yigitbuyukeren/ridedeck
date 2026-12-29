package com.ridedeck.app.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import com.ridedeck.app.util.hasPermission
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job

enum class CallKind { INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED }
enum class DialOutcome { REQUESTED, DIALER_OPENED, FAILED }

/** One line of the recents list; [count] is how many back-to-back calls with the same number it stands for. */
data class RecentCall(
    val number: String,
    val name: String?,
    val kind: CallKind,
    val atMs: Long,
    val count: Int = 1,
)

enum class PhoneLine { MOBILE, WORK, HOME, OTHER }

data class Contact(
    val name: String,
    val number: String,
    val starred: Boolean = false,
    val contactId: Long? = null,
    val line: PhoneLine = PhoneLine.OTHER,
) {
    internal val searchName by lazy { PhoneMath.fold(name) }
    internal val nameKeys by lazy { PhoneMath.t9Words(name) }
    internal val digits by lazy { number.filter { it in '0'..'9' } }
    internal val numberKey by lazy { PhoneMath.key(number) }
}

/** One aggregated Android contact. Contacts without a provider ID stay separate. */
data class PhonePerson(val lines: List<Contact>) {
    val name = lines.first().name
    val starred = lines.any { it.starred }
    val initial = PhoneMath.initialOf(name)
}

object PhoneMath {
    const val MAX_DIGITS = 20

    /** Android call log type codes: 1 incoming, 2 outgoing, 3 missed, 5 rejected, 6 blocked; voicemail (4) is skipped. */
    fun kindOf(type: Int): CallKind? = when (type) {
        1 -> CallKind.INCOMING
        2 -> CallKind.OUTGOING
        3 -> CallKind.MISSED
        5 -> CallKind.REJECTED
        6 -> CallKind.BLOCKED
        else -> null
    }

    /** Filter the original newest-first log before merging consecutive calls of the same kind. */
    fun collapse(calls: List<RecentCall>, missedOnly: Boolean = false): List<RecentCall> {
        val out = ArrayList<RecentCall>()
        for (call in calls) {
            if (missedOnly && call.kind != CallKind.MISSED) continue
            val last = out.lastOrNull()
            if (last != null && last.kind == call.kind && last.number == call.number) out[out.lastIndex] = last.copy(count = last.count + call.count)
            else out += call
        }
        return out
    }

    fun missedCount(calls: List<RecentCall>) = calls.sumOf { if (it.kind == CallKind.MISSED) it.count else 0 }

    fun lastOutgoing(calls: List<RecentCall>) = calls.firstOrNull {
        it.kind == CallKind.OUTGOING && it.number.any { ch -> ch in '0'..'9' }
    }

    /** What a key press adds to the number being dialed; anything past [MAX_DIGITS] is ignored. */
    fun append(current: String, key: Char): String =
        if ((key in "0123456789*#" || key == '+' && current.isEmpty()) && current.length < MAX_DIGITS) current + key else current

    fun backspace(current: String): String = current.dropLast(1)

    /** Keeps only characters a dial string may carry; empty means there is nothing to call. */
    fun dialable(raw: String): String = raw.filter { it in "0123456789*#+" }

    private val turkish = Locale.forLanguageTag("tr-TR")
    const val ALPHABET = "ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZ"

    /** Keep distinct provider identities, including people who share both a name and a number. */
    fun contacts(rows: List<Contact>): List<Contact> {
        val collator = Collator.getInstance(turkish)
        return rows.filter { dialable(it.number).isNotEmpty() && it.name.isNotBlank() }
            .distinctBy { (it.contactId ?: it.name) to dialable(it.number) }
            .sortedWith(compareByDescending<Contact> { it.starred }.thenComparator { x, y -> collator.compare(x.name, y.name) })
    }

    fun people(contacts: List<Contact>): List<PhonePerson> {
        val groups = linkedMapOf<Long, MutableList<Contact>>()
        val people = mutableListOf<PhonePerson>()
        for (row in contacts) {
            val id = row.contactId
            if (id == null) people += PhonePerson(listOf(row))
            else groups.getOrPut(id) { mutableListOf() }.add(row)
        }
        groups.values.mapTo(people) { lines -> PhonePerson(lines.sortedBy { it.line.ordinal }) }
        val collator = Collator.getInstance(turkish)
        return people.sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    /** The call log may lack a cached name. Never guess between different names sharing a line. */
    fun withContactNames(calls: List<RecentCall>, contacts: List<Contact>): List<RecentCall> {
        if (contacts.isEmpty() || calls.none { it.name.isNullOrBlank() }) return calls
        val names = mutableMapOf<String, String?>()
        for (contact in contacts) {
            val key = contact.numberKey
            if (key.isEmpty()) continue
            if (key !in names) names[key] = contact.name
            else if (names[key] != contact.name) names[key] = null
        }
        return calls.map { call ->
            if (call.name.isNullOrBlank()) call.copy(name = names[key(call.number)]) else call
        }
    }

    /** Keep dotted and dotless I distinct for the alphabet picker, but equivalent for typing. */
    internal fun fold(s: String) = s.lowercase(turkish)
        .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i')
        .replace('ö', 'o').replace('ş', 's').replace('ü', 'u')
        .filter { it.isLetterOrDigit() }

    fun search(people: List<PhonePerson>, typed: String, letter: Char?, favorites: Boolean): List<PhonePerson> {
        val q = fold(typed)
        val national = if (q.all { it.isDigit() }) key(q) else ""
        return people.filter { person ->
            (!favorites || person.starred) && (letter == null || person.initial == letter) &&
                (q.isEmpty() || person.lines.any {
                    it.searchName.contains(q) || it.digits.contains(q) ||
                        (national.isNotEmpty() && it.numberKey.contains(national))
                })
        }
    }

    /** Display only. Never infer a country prefix or change the number used to dial. */
    fun format(raw: String): String {
        val n = dialable(raw)
        if (n.any { it == '*' || it == '#' }) return raw
        val groups = when {
            n.startsWith("+90") && n.length <= 13 -> listOf(3, 3, 3, 2, 2)
            n.startsWith("0090") && n.length <= 14 -> listOf(4, 3, 3, 2, 2)
            n.startsWith("+1") && n.length <= 12 -> listOf(2, 3, 3, 4)
            n.length in 2..11 && n[0] == '0' && n[1] in "23458" -> listOf(4, 3, 2, 2)
            n.length == 10 && n.first() in '2'..'5' -> listOf(3, 3, 2, 2)
            else -> return raw
        }
        return buildString {
            var offset = 0
            for (size in groups) {
                if (offset >= n.length) break
                if (offset > 0) append(' ')
                append(n, offset, minOf(n.length, offset + size))
                offset += size
            }
        }
    }

    /** Digits with the country prefix and the national leading zero dropped, so 0532 and +90 532 compare equal. */
    fun key(number: String): String {
        var d = number.filter { it.isDigit() }
        if (d.startsWith("0090")) d = d.drop(4) else if (d.startsWith("90") && d.length >= 12) d = d.drop(2)
        return d.trimStart('0')
    }

    private val separators = Regex("[^\\p{L}]+")
    internal fun t9Words(name: String) = name.split(separators).map { word ->
        buildString {
            for (c in fold(word)) if (c in 'a'..'z') append("22233344455566677778889999"[c - 'a'])
        }
    }

    /** Rank phone prefixes, then given-name/surname prefixes, then other digit matches. */
    fun matches(typed: String, contacts: List<Contact>, recents: List<RecentCall>, limit: Int = 2): List<Contact> {
        if ('*' in typed || '#' in typed) return emptyList()
        val raw = typed.filter { it in '0'..'9' }
        if (raw.length < 3) return emptyList()
        val q = key(typed)
        val byName = typed.all { it in '2'..'9' }
        val pool = contacts + recents.mapNotNull { r -> r.name?.let { Contact(it, r.number) } }
        return pool.mapNotNull { c ->
            val rank = when {
                c.digits.isEmpty() -> return@mapNotNull null
                c.digits.startsWith(raw) || (q.isNotEmpty() && c.numberKey.startsWith(q)) -> 0
                byName && c.nameKeys.any { it.startsWith(typed) } -> 1
                c.digits.contains(raw) || (q.length >= 3 && c.numberKey.contains(q)) -> 2
                else -> return@mapNotNull null
            }
            rank to c
        }.sortedBy { it.first }.map { it.second }.distinctBy { it.numberKey }.take(limit)
    }

    /** The letter a contact is filed under in the list; anything that is not a letter goes under '#'. */
    fun initialOf(name: String): Char = name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase(turkish)?.first() ?: '#'

    fun initials(name: String): String {
        val words = name.trim().split(Regex("\\s+"))
        return initialOf(words.first()).toString() + if (words.size > 1) initialOf(words.last()) else ""
    }
}

/** Recent calls and starred contacts from the system, plus placing a call; empty until the permissions are granted. */
class PhoneRepository(private val context: Context, private val scope: CoroutineScope) {
    private val _recents = MutableStateFlow<List<RecentCall>>(emptyList())
    val recents: StateFlow<List<RecentCall>> = _recents
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts

    fun canReadLog() = context.hasPermission(Manifest.permission.READ_CALL_LOG)
    fun canReadContacts() = context.hasPermission(Manifest.permission.READ_CONTACTS)
    private var refreshJob: Job? = null

    fun refresh() {
        refreshJob?.cancel()
        if (!canReadLog()) _recents.value = emptyList()
        if (!canReadContacts()) _contacts.value = emptyList()
        refreshJob = scope.launch {
            val (recents, contacts) = withContext(Dispatchers.IO) {
                val recent = if (canReadLog()) safely(emptyList()) { readLog() } else emptyList()
                val contact = if (canReadContacts()) safely(emptyList()) { PhoneMath.contacts(readContacts()) } else emptyList()
                recent to contact
            }
            _recents.value = if (canReadLog()) recents else emptyList()
            _contacts.value = if (canReadContacts()) contacts else emptyList()
        }
    }

    private inline fun <T> safely(fallback: T, block: () -> T): T =
        try { block() } catch (_: SecurityException) { fallback } catch (_: RuntimeException) { fallback }

    private fun readLog(): List<RecentCall> {
        val args = Bundle().apply {
            putInt(ContentResolver.QUERY_ARG_LIMIT, LOG_LIMIT)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(CallLog.Calls.DATE))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        }
        val cols = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE)
        val out = ArrayList<RecentCall>()
        context.contentResolver.query(CallLog.Calls.CONTENT_URI, cols, args, null)?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(0).orEmpty()
                val kind = PhoneMath.kindOf(c.getInt(2))
                if (number.isBlank() || kind == null) continue
                out += RecentCall(number, c.getString(1)?.takeIf { it.isNotBlank() }, kind, c.getLong(3))
            }
        }
        return out
    }

    private fun readContacts(): List<Contact> {
        val cols = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.TYPE,
        )
        val out = ArrayList<Contact>()
        context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val line = when (c.getInt(4)) {
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> PhoneLine.MOBILE
                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK,
                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE -> PhoneLine.WORK
                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> PhoneLine.HOME
                    else -> PhoneLine.OTHER
                }
                out += Contact(
                    c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getInt(2) == 1,
                    if (c.isNull(3)) null else c.getLong(3), line,
                )
            }
        }
        return out
    }

    /** Places the call when allowed; otherwise reports that only the system dialer was opened. */
    fun dial(raw: String): DialOutcome {
        val number = PhoneMath.dialable(raw)
        if (number.isEmpty()) return DialOutcome.FAILED
        val uri = Uri.fromParts("tel", number, null)
        if (context.hasPermission(Manifest.permission.CALL_PHONE)) {
            try {
                context.getSystemService(TelecomManager::class.java).placeCall(uri, Bundle())
                return DialOutcome.REQUESTED
            } catch (_: SecurityException) {
            } catch (_: RuntimeException) {
            }
        }
        return try {
            context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            DialOutcome.DIALER_OPENED
        } catch (_: ActivityNotFoundException) {
            DialOutcome.FAILED
        } catch (_: RuntimeException) {
            DialOutcome.FAILED
        }
    }

    private companion object {
        const val LOG_LIMIT = 60
    }
}
