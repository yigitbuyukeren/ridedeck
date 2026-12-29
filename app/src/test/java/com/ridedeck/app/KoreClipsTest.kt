package com.ridedeck.app

import com.ridedeck.app.data.KoreClips
import com.ridedeck.app.data.TripParser
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KoreClipsTest {
    private val folder = File("src/main/assets/kore-tr")
    private fun bytes(id: String) = File(folder, "$id.pcm").readBytes()
    private fun phrase(vararg ids: String) =
        KoreClips.assemble(ids.toList()) { bytes(it).inputStream() }

    @Test fun everyDocumentedClipIsPackagedAndPassesIntegrityChecks() {
        val table = File("../docs/VOICE-TR.md").readText()
            .substringAfter("## Üretim listesi").substringBefore("## Seçim koşulları")
        val names = Regex("""(?m)^\| ([a-z0-9_]+) \|""").findAll(table).map { it.groupValues[1] }.toList()
        assertEquals(79, names.size)
        assertEquals(names.sorted(), folder.listFiles()!!.map { it.nameWithoutExtension }.sorted())
        for (id in names) {
            val ids = when {
                id == "then" -> listOf("right", id, "left")
                id.startsWith("d_") -> listOf(id, "right")
                else -> listOf(id)
            }
            val pcm = phrase(*ids.toTypedArray())
            assertTrue(id, pcm.isNotEmpty() && pcm.size % 2 == 0)
            assertEquals(id, (pcm.size + 47L) / 48, KoreClips.durationMs(ids))
        }
    }

    @Test fun joinsMatchTheReviewedPilotAt24kHz() {
        assertArrayEquals(bytes("d_300") + ByteArray(5 * 48) + bytes("right"), phrase("d_300", "right"))
        assertArrayEquals(bytes("right") + ByteArray(258 * 48) + bytes("then") + bytes("keep_left"),
            phrase("right", "then", "keep_left"))
    }

    @Test fun incompleteOrDamagedPhrasesCannotProducePartialAudio() {
        for (ids in listOf(listOf("d_300"), listOf("then"), listOf("left", "then"), listOf("../wrong"))) {
            assertTrue(runCatching { phrase(*ids.toTypedArray()) }.isFailure)
        }
        val action = bytes("right")
        for (bad in listOf(action.copyOf(12), action + 0.toByte(), ByteArray(action.size))) {
            assertTrue(runCatching {
                KoreClips.assemble(listOf("d_300", "right")) {
                    (if (it == "right") bad else bytes(it)).inputStream()
                }
            }.isFailure)
        }
    }

    @Test fun ambiguousCodesMustNotBecomeTurnOrExitNumbers() {
        for (invalid in listOf(null, false, "2", -1, 2.3, Double.NaN, 4294967298L)) {
            assertEquals(0, TripParser.code(invalid))
        }
        assertEquals(2, TripParser.code(2))
        assertEquals(10, TripParser.code(10.0))
    }
}
