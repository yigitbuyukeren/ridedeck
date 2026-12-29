package com.ridedeck.app

import com.ridedeck.app.data.IstanbulTraffic
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IstanbulTrafficTest {
    private val now = Instant.parse("2026-12-29T09:31:47Z").toEpochMilli()
    private fun row(time: String, index: Number) =
        """{"TrafficIndex":$index,"TrafficIndexDate":"2026-12-29T$time"}"""

    @Test fun latestValidLocalTimestampWinsEvenOutOfOrder() {
        val rows = listOf(row("12:26:00", 47), row("12:31:00", 54), row("12:28:00", 50),
            row("12:31:20", 100), row("12:31:21", 0), row("12:31:22", 20.3), row("12:32:00", 98))
        val found = IstanbulTraffic.parse(rows.joinToString(",", "[", "]"), now)!!
        assertEquals(54, found.value)
        assertEquals(now - 47_000, found.measuredMs)
    }

    @Test fun noCurrentReadingForOldMissingOrInvalidTimes() {
        val rows = listOf(row("12:21:47", 55), row("bad", 38), "{}", "null")
        assertNull(IstanbulTraffic.parse(rows.joinToString(",", "[", "]"), now))
        assertNull(IstanbulTraffic.parse("[]", now))
    }
}
