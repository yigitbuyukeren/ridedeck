package com.ridedeck.app.data

import org.json.JSONArray
import org.json.JSONObject

/** One lane before a junction. The values are Valhalla's `TurnLanes` bit masks (see valhalla/baldr/turnlanes.h). */
data class Lane(
    val directions: Int,
    /** The direction this lane offers for the route, when it may be used. */
    val valid: Int = 0,
    /** Like [valid], for the lanes that also suit the manoeuvre after this one. */
    val active: Int = 0,
) {
    val usable: Boolean get() = valid != 0 || active != 0

    /** The one arrow to draw: the route's direction in a usable lane, otherwise the first direction painted on the road. */
    val arrow: Int
        get() {
            val mask = active.takeIf { it != 0 } ?: valid.takeIf { it != 0 } ?: directions
            // "None" (bit 0) means nothing is painted on the lane, which on the road means straight ahead.
            return Integer.lowestOneBit(mask and NONE.inv()).takeIf { it != 0 } ?: THROUGH
        }

    companion object {
        const val NONE = 1
        const val THROUGH = 1 shl 1
        const val SHARP_LEFT = 1 shl 2
        const val LEFT = 1 shl 3
        const val SLIGHT_LEFT = 1 shl 4
        const val SLIGHT_RIGHT = 1 shl 5
        const val RIGHT = 1 shl 6
        const val SHARP_RIGHT = 1 shl 7
        const val REVERSE = 1 shl 8
        const val MERGE_LEFT = 1 shl 9
        const val MERGE_RIGHT = 1 shl 10
    }
}

/** What the road sign at a junction says: exit number and road number as [plates], place names as [toward]. */
data class JunctionSign(val plates: List<String>, val toward: List<String>)

internal object JunctionParser {
    const val MAX_PLATES = 2
    const val MAX_TOWARD = 4
    const val MAX_LANES = 10

    fun sign(o: JSONObject?): JunctionSign? {
        if (o == null) return null
        val plates = (texts(o, "exit_number_elements").take(1) + texts(o, "exit_branch_elements").ifEmpty { texts(o, "guide_branch_elements") })
            .distinct().take(MAX_PLATES)
        val toward = texts(o, "exit_toward_elements").ifEmpty { texts(o, "guide_toward_elements") }.distinct().take(MAX_TOWARD)
        return JunctionSign(plates, toward).takeIf { plates.isNotEmpty() || toward.isNotEmpty() }
    }

    /** Lanes from left to right; empty when the service marks none of them as usable, because then they guide nobody. */
    fun lanes(arr: JSONArray?): List<Lane> {
        if (arr == null || arr.length() !in 2..MAX_LANES) return emptyList()
        val lanes = (0 until arr.length()).map { i ->
            val o = arr.optJSONObject(i) ?: return emptyList()
            Lane(o.optInt("directions", 0), o.optInt("valid", 0), o.optInt("active", 0))
        }
        return if (lanes.any { it.usable }) lanes else emptyList()
    }

    private fun texts(o: JSONObject, key: String): List<String> {
        val arr = o.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("text")?.trim()?.takeIf(String::isNotEmpty) }
    }
}
