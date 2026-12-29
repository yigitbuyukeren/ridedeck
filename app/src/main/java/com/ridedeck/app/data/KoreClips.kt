package com.ridedeck.app.data

import android.content.res.AssetManager
import java.io.DataInputStream
import java.io.InputStream
import java.util.zip.CRC32

/** Mono 24 kHz signed 16-bit little-endian audio. Selection never opens the filesystem. */
internal object KoreClips {
    private const val BYTES_PER_MS = 48
    private data class Clip(val bytes: Int, val crc: Long)

    // Payload lengths and CRCs of the reviewed recordings in assets/kore-tr.
    private val clipsById = mapOf(
        "straight" to Clip(49920, 0x49e28e73L),
        "slight_right" to Clip(52080, 0x8ff39d85L),
        "right" to Clip(36528, 0x6561cd3dL),
        "sharp_right" to Clip(82080, 0xe1a568d9L),
        "uturn_right" to Clip(82080, 0x22798da3L),
        "uturn_left" to Clip(82800, 0x14d50b5cL),
        "sharp_left" to Clip(77280, 0xa27da247L),
        "left" to Clip(36192, 0xc3935834L),
        "slight_left" to Clip(51840, 0x5d62bf0cL),
        "ramp" to Clip(57840, 0x405c9e0aL),
        "ramp_right" to Clip(82320, 0xe0698a02L),
        "ramp_left" to Clip(78960, 0x48ebe983L),
        "exit_right" to Clip(67680, 0x3fa60f6aL),
        "exit_left" to Clip(67440, 0x7554b851L),
        "keep_straight" to Clip(86640, 0x5ccf2005L),
        "keep_right" to Clip(41760, 0x77af3133L),
        "keep_left" to Clip(37056, 0xb00a74faL),
        "merge" to Clip(48720, 0x02e8410eL),
        "merge_right" to Clip(76080, 0xcbea2c2aL),
        "merge_left" to Clip(69840, 0xbc2134e9L),
        "ferry_in" to Clip(43440, 0x506965cbL),
        "ferry_out" to Clip(42960, 0x47e2a44aL),
        "circle_1" to Clip(113040, 0x19dc71d2L),
        "circle_2" to Clip(120624, 0x1a92827eL),
        "circle_3" to Clip(112320, 0xc103f3e3L),
        "circle_4" to Clip(122400, 0x5a22e319L),
        "circle_5" to Clip(120240, 0x6321c81eL),
        "circle_6" to Clip(118800, 0x0792298fL),
        "circle_7" to Clip(119520, 0xc8b1c7a3L),
        "circle_8" to Clip(137520, 0x99962394L),
        "circle_9" to Clip(116880, 0x0eb4b52fL),
        "circle_10" to Clip(115200, 0x2010be38L),
        "circle_11" to Clip(126960, 0x74b39b85L),
        "circle_12" to Clip(122880, 0x20ae1597L),
        "circle_in" to Clip(67440, 0x38907565L),
        "circle_out" to Clip(70800, 0x77a98ee1L),
        "then" to Clip(31806, 0x905f9603L),
        "d_150" to Clip(65280, 0x8e95e1fbL),
        "d_160" to Clip(68640, 0x1806f8a5L),
        "d_170" to Clip(66000, 0x265502a6L),
        "d_180" to Clip(72000, 0xd370b60bL),
        "d_190" to Clip(67680, 0x997e538eL),
        "d_200" to Clip(64800, 0x4ce3188aL),
        "d_250" to Clip(70800, 0xbff54d36L),
        "d_300" to Clip(61728, 0x5482eca3L),
        "d_350" to Clip(69120, 0xc69b659aL),
        "d_400" to Clip(64080, 0xb99c8f3fL),
        "d_450" to Clip(68880, 0xd1198d24L),
        "d_500" to Clip(68400, 0x442badc2L),
        "d_550" to Clip(69840, 0xd850149fL),
        "d_600" to Clip(65040, 0xd3eea91eL),
        "d_650" to Clip(77280, 0xd9a9f9bdL),
        "d_700" to Clip(65760, 0x3394ff52L),
        "d_750" to Clip(70560, 0x5bfb1c61L),
        "d_800" to Clip(68400, 0xeeeee36bL),
        "d_850" to Clip(78960, 0xe6e10735L),
        "d_900" to Clip(63120, 0x2cca3b8cL),
        "d_950" to Clip(82560, 0x640322e8L),
        "d_1000" to Clip(62400, 0xbdfb5c51L),
        "d_1100" to Clip(65040, 0xaded997fL),
        "d_1200" to Clip(63600, 0xf8891032L),
        "d_1300" to Clip(68880, 0xe5aa261fL),
        "d_1400" to Clip(70320, 0x77dfc935L),
        "d_1500" to Clip(80400, 0x023eafbcL),
        "d_1600" to Clip(70560, 0xb6b304fbL),
        "d_1700" to Clip(73440, 0x04cb4b07L),
        "d_1800" to Clip(75600, 0xbe950da6L),
        "d_1900" to Clip(76320, 0x8e6e7e37L),
        "d_2000" to Clip(63840, 0x0c375f4aL),
        "ahead" to Clip(75360, 0x0b062351L),
        "ahead_right" to Clip(78960, 0xe862f458L),
        "ahead_left" to Clip(77760, 0x70426e68L),
        "arrived" to Clip(69936, 0xa9d04c1dL),
        "stop_ahead" to Clip(75840, 0x9563ac03L),
        "stop_arrived" to Clip(63600, 0x4ebfdc94L),
        "reroute" to Clip(75120, 0x08a0d876L),
        "updated" to Clip(59520, 0x40866378L),
        "unavailable" to Clip(65040, 0x7c66e823L),
        "nav_stopped" to Clip(55440, 0x65378ee4L),
    )

    private fun gapBefore(id: String) = if (id == "then") 258 * BYTES_PER_MS else 0
    private fun gapAfter(id: String) = if (id.startsWith("d_")) 5 * BYTES_PER_MS else 0
    private fun isAction(id: String) = id != "then" && !id.startsWith("d_")

    private fun size(clips: List<String>): Int {
        require(clips.size in 1..3)
        return clips.sumOf { id -> gapBefore(id) + clipsById.getValue(id).bytes + gapAfter(id) }
    }

    fun durationMs(clips: List<String>): Long = (size(clips) + BYTES_PER_MS - 1L) / BYTES_PER_MS

    fun pcm(assets: AssetManager, clips: List<String>): ByteArray =
        assemble(clips) { id -> assets.open("kore-tr/$id.pcm") }

    fun installed(assets: AssetManager): Boolean = runCatching {
        assets.list("kore-tr").orEmpty().toSet().containsAll(clipsById.keys.map { "$it.pcm" })
    }.getOrDefault(false)

    /** Fail the entire prompt if a clip is missing, truncated or corrupt. Never play a dangling prefix. */
    internal fun assemble(clips: List<String>, open: (String) -> InputStream): ByteArray {
        require(when (clips.size) {
            1 -> isAction(clips[0])
            2 -> clips[0].startsWith("d_") && isAction(clips[1])
            3 -> clips[1] == "then" && isAction(clips.first()) && isAction(clips.last())
            else -> false
        })
        val audio = ByteArray(size(clips))
        var offset = 0
        for (id in clips) {
            val clip = clipsById.getValue(id)
            offset += gapBefore(id)
            DataInputStream(open(id)).use {
                it.readFully(audio, offset, clip.bytes)
                check(it.read() == -1)
            }
            check(CRC32().apply { update(audio, offset, clip.bytes) }.value == clip.crc)
            offset += clip.bytes + gapAfter(id)
        }
        return audio
    }
}
